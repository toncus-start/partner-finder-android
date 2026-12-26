package com.partnerfinder.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.partnerfinder.app.R;
import com.partnerfinder.app.adapters.HistoryAdapter;
import com.partnerfinder.app.api.ApiClient;
import com.partnerfinder.app.api.ApiService;
import com.partnerfinder.app.models.SearchHistory;
import com.partnerfinder.app.utils.SessionManager;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Shows the authenticated user's search history (fetched from the backend).
 * Clicking a row returns to SearchActivity and replays that search.
 */
public class HistoryActivity extends AppCompatActivity {

    public static final String EXTRA_QUERY = "extra_query";
    public static final String EXTRA_MODE  = "extra_mode";

    private SessionManager sessionManager;
    private ApiService apiService;
    private HistoryAdapter adapter;
    private TextView tvEmpty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        sessionManager = new SessionManager(this);
        apiService = ApiClient.getApiService();

        tvEmpty = findViewById(R.id.tvEmpty);
        RecyclerView rvHistory = findViewById(R.id.rvHistory);
        rvHistory.setLayoutManager(new LinearLayoutManager(this));

        adapter = new HistoryAdapter(history -> {
            Intent data = new Intent();
            data.putExtra(EXTRA_QUERY, history.getQuery());
            data.putExtra(EXTRA_MODE, history.getMode());
            setResult(RESULT_OK, data);
            finish();
        });
        rvHistory.setAdapter(adapter);

        loadHistory();
    }

    private void loadHistory() {
        String token = sessionManager.getToken();
        if (token == null) {
            finish();
            return;
        }

        apiService.getHistory("Bearer " + token)
                .enqueue(new Callback<List<SearchHistory>>() {
                    @Override
                    public void onResponse(Call<List<SearchHistory>> call,
                                           Response<List<SearchHistory>> response) {
                        if (response.isSuccessful() && response.body() != null) {
                            adapter.setHistory(response.body());
                            updateEmptyView();
                        } else {
                            Toast.makeText(HistoryActivity.this,
                                    "Failed to load history (" + response.code() + ")",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }

                    @Override
                    public void onFailure(Call<List<SearchHistory>> call, Throwable t) {
                        Toast.makeText(HistoryActivity.this,
                                "Network error: " + t.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void clearHistory() {
        String token = sessionManager.getToken();
        if (token == null) return;

        apiService.clearHistory("Bearer " + token).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                adapter.setHistory(null);
                updateEmptyView();
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                Toast.makeText(HistoryActivity.this,
                        "Failed to clear: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateEmptyView() {
        tvEmpty.setVisibility(adapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_history, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_clear_history) {
            clearHistory();
            return true;
        } else if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}