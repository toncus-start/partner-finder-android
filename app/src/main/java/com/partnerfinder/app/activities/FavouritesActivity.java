package com.partnerfinder.app.activities;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.partnerfinder.app.R;
import com.partnerfinder.app.adapters.PartnerAdapter;
import com.partnerfinder.app.api.ApiClient;
import com.partnerfinder.app.api.ApiService;
import com.partnerfinder.app.models.Partner;
import com.partnerfinder.app.utils.SessionManager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class FavouritesActivity extends AppCompatActivity {

    private SwipeRefreshLayout swipeRefresh;
    private RecyclerView rvFavourites;
    private TextView tvEmpty;
    private PartnerAdapter adapter;
    private SessionManager sessionManager;
    private ApiService apiService;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_favourites);

        sessionManager = new SessionManager(this);
        apiService = ApiClient.getApiService();

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        ActionBar ab = getSupportActionBar();
        if (ab != null) ab.setDisplayHomeAsUpEnabled(true);

        swipeRefresh  = findViewById(R.id.swipeRefresh);
        rvFavourites  = findViewById(R.id.rvFavourites);
        tvEmpty       = findViewById(R.id.tvEmpty);

        adapter = new PartnerAdapter();
        adapter.setRemoveOnUnfavourite(true);
        adapter.setOnFavouriteToggleListener((privateNo, wasFav, nowFav) ->
                onFavouriteRemoved(privateNo));

        rvFavourites.setLayoutManager(new LinearLayoutManager(this));
        rvFavourites.setAdapter(adapter);

        swipeRefresh.setOnChildScrollUpCallback((parent, child) -> rvFavourites.canScrollVertically(-1));
        swipeRefresh.setOnRefreshListener(this::loadFavourites);

        loadFavourites();
    }

    private void loadFavourites() {
        String token = sessionManager.getToken();
        if (token == null) {
            swipeRefresh.setRefreshing(false);
            return;
        }

        swipeRefresh.setRefreshing(true);
        apiService.getFavourites("Bearer " + token).enqueue(new Callback<List<Partner>>() {
            @Override
            public void onResponse(Call<List<Partner>> call, Response<List<Partner>> response) {
                swipeRefresh.setRefreshing(false);
                if (response.isSuccessful() && response.body() != null) {
                    List<Partner> list = response.body();
                    Set<Integer> ids = new HashSet<>();
                    for (Partner p : list) {
                        ids.add(p.getPrivateNo());
                    }
                    adapter.setFavouriteIds(ids);
                    adapter.setPartners(list);
                    tvEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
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
                        getString(R.string.network_error, t.getMessage()),
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void onFavouriteRemoved(int privateNo) {
        String token = sessionManager.getToken();
        if (token == null) return;
        apiService.removeFavourite(privateNo, "Bearer " + token).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                tvEmpty.setVisibility(adapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                Toast.makeText(FavouritesActivity.this,
                        R.string.network_error_short, Toast.LENGTH_SHORT).show();
                loadFavourites();
            }
        });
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