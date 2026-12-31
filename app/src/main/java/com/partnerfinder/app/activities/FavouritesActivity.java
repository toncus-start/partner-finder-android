package com.partnerfinder.app.activities;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.partnerfinder.app.R;
import com.partnerfinder.app.adapters.PartnerAdapter;
import com.partnerfinder.app.api.ApiClient;
import com.partnerfinder.app.api.ApiService;
import com.partnerfinder.app.models.Partner;
import com.partnerfinder.app.utils.AuthHelper;
import com.partnerfinder.app.utils.SessionManager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Saved partners (GET /api/favourites). Un-starring a card removes it from the
 * list and from the backend; the star state is shared with the search screen.
 */
public class FavouritesActivity extends AppCompatActivity {

    private SwipeRefreshLayout swipeRefresh;
    private RecyclerView rvFavourites;
    private TextView tvEmpty;
    private View emptyState;
    private PartnerAdapter adapter;
    private SessionManager sessionManager;
    private ApiService apiService;
    private ActionBar actionBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_favourites);

        sessionManager = new SessionManager(this);
        apiService = ApiClient.getApiService(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        actionBar = getSupportActionBar();
        if (actionBar != null) actionBar.setDisplayHomeAsUpEnabled(true);

        swipeRefresh  = findViewById(R.id.swipeRefresh);
        rvFavourites  = findViewById(R.id.rvFavourites);
        tvEmpty       = findViewById(R.id.tvEmpty);
        emptyState    = findViewById(R.id.emptyState);

        adapter = new PartnerAdapter();
        adapter.setRemoveOnUnfavourite(true);
        adapter.setFooterEnabled(false);
        adapter.setOnFavouriteToggleListener((privateNo, wasFav, nowFav) ->
                onFavouriteRemoved(privateNo));

        // Same responsive column count as the search results.
        final int columns = Math.max(1, getResources().getInteger(R.integer.partner_columns));
        GridLayoutManager grid = new GridLayoutManager(this, columns);
        grid.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return adapter.getSpanSize(position, columns);
            }
        });
        rvFavourites.setLayoutManager(grid);
        rvFavourites.setAdapter(adapter);

        swipeRefresh.setOnChildScrollUpCallback((parent, child) -> rvFavourites.canScrollVertically(-1));
        swipeRefresh.setOnRefreshListener(this::loadFavourites);

        loadFavourites();
    }

    private void loadFavourites() {
        String auth = sessionManager.getAuthHeader();
        if (auth == null) {
            swipeRefresh.setRefreshing(false);
            sessionManager.logout();
            AuthHelper.goToLogin(this);
            finish();
            return;
        }

        swipeRefresh.setRefreshing(true);
        apiService.getFavourites(auth).enqueue(new Callback<List<Partner>>() {
            @Override
            public void onResponse(Call<List<Partner>> call, Response<List<Partner>> response) {
                swipeRefresh.setRefreshing(false);
                if (AuthHelper.handleSessionExpired(
                        FavouritesActivity.this, response, sessionManager)) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    List<Partner> list = response.body();
                    Set<Integer> ids = new HashSet<>();
                    for (Partner p : list) {
                        ids.add(p.getPrivateNo());
                    }
                    adapter.setFavouriteIds(ids);
                    adapter.setPartners(list);
                    updateEmptyView();
                } else if (AuthHelper.isTransientServerError(response.code())) {
                    // Backend hiccup: stay signed in, keep whatever is on screen.
                    Toast.makeText(FavouritesActivity.this,
                            R.string.server_error_retry, Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(FavouritesActivity.this,
                            getString(R.string.search_failed, response.code()),
                            Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<List<Partner>> call, Throwable t) {
                swipeRefresh.setRefreshing(false);
                Toast.makeText(FavouritesActivity.this,
                        R.string.network_error_short, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void onFavouriteRemoved(int privateNo) {
        String auth = sessionManager.getAuthHeader();
        if (auth == null) return;
        updateEmptyView();
        apiService.removeFavourite(privateNo, auth).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (response.isSuccessful()) {
                    updateEmptyView();
                    return;
                }
                // The write did not go through, so the row still exists on the
                // backend: re-read instead of showing a list that lies. A 401
                // here is a background-write failure, never a logout.
                if (!AuthHelper.handleBackgroundUnauthorized(response)) {
                    Toast.makeText(FavouritesActivity.this,
                            AuthHelper.isTransientServerError(response.code())
                                    ? R.string.server_error_retry
                                    : R.string.network_error_short,
                            Toast.LENGTH_SHORT).show();
                }
                loadFavourites();
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                Toast.makeText(FavouritesActivity.this,
                        R.string.network_error_short, Toast.LENGTH_SHORT).show();
                loadFavourites();
            }
        });
    }

    private void updateEmptyView() {
        boolean empty = adapter.getItemCount() == 0;
        emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (actionBar != null) {
            actionBar.setSubtitle(empty ? null
                    : getString(R.string.favourites_count, adapter.getItemCount()));
        }
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
