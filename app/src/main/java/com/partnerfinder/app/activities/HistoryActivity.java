package com.partnerfinder.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.partnerfinder.app.R;
import com.partnerfinder.app.adapters.HistoryAdapter;
import com.partnerfinder.app.api.ApiClient;
import com.partnerfinder.app.api.ApiService;
import com.partnerfinder.app.models.SaveHistoryRequest;
import com.partnerfinder.app.models.SearchHistory;
import com.partnerfinder.app.utils.AuthHelper;
import com.partnerfinder.app.utils.SessionManager;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * The authenticated user's search history (backend: GET /api/history).
 * Tapping a row replays the search; rows can be deleted individually with
 * undo, and clearing everything asks for confirmation first.
 */
public class HistoryActivity extends AppCompatActivity {

    public static final String EXTRA_QUERY = "extra_query";
    public static final String EXTRA_MODE  = "extra_mode";

    private SessionManager sessionManager;
    private ApiService apiService;
    private HistoryAdapter adapter;
    private TextView tvEmpty;
    private View emptyState;
    private ActionBar actionBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        sessionManager = new SessionManager(this);
        apiService = ApiClient.getApiService(this);

        tvEmpty = findViewById(R.id.tvEmpty);
        emptyState = findViewById(R.id.emptyState);
        RecyclerView rvHistory = findViewById(R.id.rvHistory);
        rvHistory.setLayoutManager(new LinearLayoutManager(this));
        rvHistory.setItemAnimator(null);

        adapter = new HistoryAdapter(history -> {
            Intent data = new Intent();
            data.putExtra(EXTRA_QUERY, history.getQuery());
            data.putExtra(EXTRA_MODE, history.getMode());
            setResult(RESULT_OK, data);
            finish();
        });
        adapter.setOnDeleteClickListener(this::deleteEntry);
        rvHistory.setAdapter(adapter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadHistory();
    }

    private String auth() {
        return sessionManager.getAuthHeader();
    }

    private void loadHistory() {
        String auth = auth();
        if (auth == null) {
            finish();
            return;
        }

        apiService.getHistory(auth).enqueue(new Callback<List<SearchHistory>>() {
            @Override
            public void onResponse(Call<List<SearchHistory>> call,
                                   Response<List<SearchHistory>> response) {
                if (AuthHelper.handleSessionExpired(HistoryActivity.this, response, sessionManager)) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    adapter.setHistory(response.body());
                    updateEmptyView();
                } else if (AuthHelper.isTransientServerError(response.code())) {
                    // Backend hiccup: stay signed in, keep the current entries.
                    Toast.makeText(HistoryActivity.this,
                            R.string.server_error_retry, Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(HistoryActivity.this,
                            getString(R.string.search_failed, response.code()),
                            Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<List<SearchHistory>> call, Throwable t) {
                Toast.makeText(HistoryActivity.this,
                        R.string.network_error_short, Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** Deletes one row, with an Undo that re-saves the same search. */
    private void deleteEntry(SearchHistory entry, int position) {
        String auth = auth();
        if (auth == null || entry.getId() == null) return;

        adapter.removeAt(position, true);
        updateEmptyView();

        apiService.deleteHistory(entry.getId(), auth).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (AuthHelper.handleSessionExpired(HistoryActivity.this, response, sessionManager)) {
                    return;
                }
                if (!response.isSuccessful() && response.code() != 404) {
                    adapter.restoreAt(position, entry);
                    updateEmptyView();
                    return;
                }
                Snackbar.make(findViewById(android.R.id.content),
                                R.string.history_deleted, Snackbar.LENGTH_LONG)
                        .setAction(R.string.undo, v -> reSave(entry))
                        .show();
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                adapter.restoreAt(position, entry);
                updateEmptyView();
                Toast.makeText(HistoryActivity.this,
                        R.string.network_error_short, Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** Undo path: the backend only appends, so the entry is saved again. */
    private void reSave(SearchHistory entry) {
        String auth = auth();
        if (auth == null) return;
        apiService.saveHistory(new SaveHistoryRequest(
                        entry.getQuery(), entry.getMode(), entry.getResultCount()), auth)
                .enqueue(new Callback<SearchHistory>() {
                    @Override
                    public void onResponse(Call<SearchHistory> call,
                                           Response<SearchHistory> response) {
                        if (AuthHelper.handleSessionExpired(HistoryActivity.this, response, sessionManager)) {
                            return;
                        }
                        loadHistory();
                    }

                    @Override
                    public void onFailure(Call<SearchHistory> call, Throwable t) {
                        loadHistory();
                    }
                });
    }

    private void confirmClearHistory() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.confirm_clear_history_title)
                .setMessage(R.string.confirm_clear_history_msg)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.clear_history, (dialog, which) -> clearHistory())
                .show();
    }

    private void clearHistory() {
        String auth = auth();
        if (auth == null) return;

        apiService.clearHistory(auth).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (AuthHelper.handleSessionExpired(HistoryActivity.this, response, sessionManager)) {
                    return;
                }
                if (!response.isSuccessful() && response.code() != 404) {
                    // Nothing was deleted server-side, so the list must stay.
                    Toast.makeText(HistoryActivity.this,
                            AuthHelper.isTransientServerError(response.code())
                                    ? R.string.server_error_retry
                                    : R.string.network_error_short,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                adapter.setHistory(null);
                updateEmptyView();
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                Toast.makeText(HistoryActivity.this,
                        R.string.network_error_short, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateEmptyView() {
        boolean empty = adapter.getItemCount() == 0;
        emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (actionBar != null) {
            actionBar.setSubtitle(empty
                    ? null
                    : getString(R.string.history_count, adapter.getItemCount()));
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_history, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_clear_history) {
            if (adapter.getItemCount() == 0) {
                Toast.makeText(this, R.string.no_history, Toast.LENGTH_SHORT).show();
            } else {
                confirmClearHistory();
            }
            return true;
        } else if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
