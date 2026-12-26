package com.partnerfinder.app.activities;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputLayout;
import com.partnerfinder.app.R;
import com.partnerfinder.app.adapters.PartnerAdapter;
import com.partnerfinder.app.api.ApiClient;
import com.partnerfinder.app.api.ApiService;
import com.partnerfinder.app.models.PageResponse;
import com.partnerfinder.app.models.Partner;
import com.partnerfinder.app.models.SaveHistoryRequest;
import com.partnerfinder.app.models.SearchHistory;
import com.partnerfinder.app.utils.ActiveUsersHelper;
import com.partnerfinder.app.utils.GenderFilter;
import com.partnerfinder.app.utils.SearchBy;
import com.partnerfinder.app.utils.SearchModes;
import com.partnerfinder.app.utils.SessionManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class SearchActivity extends AppCompatActivity {

    private static final int REQUEST_HISTORY = 101;
    private static final int PAGE_SIZE = 20;
    private static final long DEBOUNCE_MS = 300L;
    private static final int MIN_CHARS = 2;
    private static final long ACTIVE_USERS_REFRESH_MS = 60_000L;

    private MaterialToolbar toolbar;
    private TextInputLayout tilSearch;
    private AutoCompleteTextView etSearch;
    private AutoCompleteTextView etMode, etSearchBy, etCountry, etState;
    private MaterialButton btnSearch, btnHistory, btnFiltersToggle;
    private ChipGroup genderGroup;
    private LinearLayout filtersPanel;
    private RecyclerView rvPartners;
    private TextView tvEmpty;
    private ProgressBar pbSearch;
    private SwipeRefreshLayout swipeRefresh;
    private PartnerAdapter adapter;
    private SessionManager sessionManager;
    private ApiService apiService;

    private int selectedModeIndex = 0;
    private int selectedSearchByIndex = 0;
    private String selectedGender = null;
    private String selectedCountry = null;
    private String selectedState = null;

    private int currentPage = 0;
    private boolean hasNext = false;
    private boolean isLoading = false;
    private int requestSeq = 0;

    private final Handler debounceHandler = new Handler(Looper.getMainLooper());
    private Runnable debounceRunnable;

    private final Handler activeUsersHandler = new Handler(Looper.getMainLooper());
    private final Runnable activeUsersRunnable = new Runnable() {
        @Override
        public void run() {
            fetchActiveUsers();
            activeUsersHandler.postDelayed(this, ACTIVE_USERS_REFRESH_MS);
        }
    };

    private final List<String> countryList = new ArrayList<>();
    private final List<String> stateList = new ArrayList<>();
    private ArrayAdapter<String> countryAdapter;
    private ArrayAdapter<String> stateAdapter;

    private final Set<Integer> favouriteIds = new HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sessionManager = new SessionManager(this);

        if (!sessionManager.isLoggedIn()) {
            backToLogin();
            return;
        }

        setContentView(R.layout.activity_search);
        apiService = ApiClient.getApiService();

        toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        bindViews();
        setupSearchField();
        setupModeDropdown();
        setupSearchByDropdown();
        setupGenderChips();
        setupCountryStateDropdowns();
        setupFiltersToggle();
        setupRecycler();
        setupSwipeRefresh();

        loadCountries();
        loadSuggestions();
        handleIntentExtras();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadFavouriteIds();
        activeUsersHandler.post(activeUsersRunnable);
    }

    @Override
    protected void onPause() {
        super.onPause();
        activeUsersHandler.removeCallbacks(activeUsersRunnable);
    }

    private void bindViews() {
        tilSearch        = findViewById(R.id.tilSearch);
        etSearch         = findViewById(R.id.etSearch);
        etMode           = findViewById(R.id.etMode);
        etSearchBy       = findViewById(R.id.etSearchBy);
        etCountry        = findViewById(R.id.etCountry);
        etState          = findViewById(R.id.etState);
        btnSearch        = findViewById(R.id.btnSearch);
        btnHistory       = findViewById(R.id.btnHistory);
        btnFiltersToggle = findViewById(R.id.btnFiltersToggle);
        genderGroup      = findViewById(R.id.genderGroup);
        filtersPanel     = findViewById(R.id.filtersPanel);
        rvPartners       = findViewById(R.id.rvPartners);
        tvEmpty          = findViewById(R.id.tvEmpty);
        pbSearch         = findViewById(R.id.pbSearch);
        swipeRefresh     = findViewById(R.id.swipeRefresh);
    }

    private void setupSearchField() {
        etSearch.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, new ArrayList<String>()));

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) { triggerDebouncedSearch(false); }
        });

        btnSearch.setOnClickListener(v -> triggerSearchNow());
        btnHistory.setOnClickListener(v ->
                startActivityForResult(new Intent(this, HistoryActivity.class), REQUEST_HISTORY));
    }

    private void setupModeDropdown() {
        ArrayAdapter<String> a = new ArrayAdapter<>(
                this, android.R.layout.simple_list_item_1, SearchModes.LABELS);
        etMode.setAdapter(a);
        etMode.setText(SearchModes.LABELS[0], false);
        etMode.setOnItemClickListener((parent, view, position, id) -> {
            selectedModeIndex = position;
            triggerSearchNow();
        });
    }

    private void setupSearchByDropdown() {
        ArrayAdapter<String> a = new ArrayAdapter<>(
                this, android.R.layout.simple_list_item_1, SearchBy.LABELS);
        etSearchBy.setAdapter(a);
        etSearchBy.setText(SearchBy.LABELS[0], false);
        etSearchBy.setOnItemClickListener((parent, view, position, id) -> {
            selectedSearchByIndex = position;
            applyKeyboardForSearchBy(position);
            triggerSearchNow();
        });
    }

    private void applyKeyboardForSearchBy(int index) {
        etSearch.setInputType(SearchBy.isNumeric(index)
                ? InputType.TYPE_CLASS_NUMBER
                : InputType.TYPE_CLASS_TEXT);
    }

    private void setupGenderChips() {
        genderGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.genderAll) {
                selectedGender = null;
            } else if (id == R.id.genderMale) {
                selectedGender = GenderFilter.MALE;
            } else if (id == R.id.genderFemale) {
                selectedGender = GenderFilter.FEMALE;
            } else if (id == R.id.genderUnknown) {
                selectedGender = GenderFilter.UNKNOWN;
            }
            triggerSearchNow();
        });
    }

    private void setupCountryStateDropdowns() {
        countryAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_list_item_1, countryList);
        etCountry.setAdapter(countryAdapter);
        etCountry.setOnItemClickListener((parent, view, position, id) -> {
            selectedCountry = countryList.get(position);
            selectedState = null;
            etState.setText("", false);
            loadStates(selectedCountry);
            triggerSearchNow();
        });

        stateAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_list_item_1, stateList);
        etState.setAdapter(stateAdapter);
        etState.setOnItemClickListener((parent, view, position, id) -> {
            selectedState = stateList.get(position);
            triggerSearchNow();
        });
    }

    private void setupFiltersToggle() {
        btnFiltersToggle.setOnClickListener(v -> {
            boolean showing = filtersPanel.getVisibility() == View.VISIBLE;
            filtersPanel.setVisibility(showing ? View.GONE : View.VISIBLE);
            btnFiltersToggle.setText(showing ? R.string.filters_show : R.string.filters_hide);
        });
    }

    private void setupRecycler() {
        adapter = new PartnerAdapter();
        adapter.setOnLoadMoreListener(() -> {
            if (hasNext && !isLoading) {
                loadPage(currentPage + 1, false);
            }
        });
        adapter.setOnFavouriteToggleListener(this::onFavouriteToggled);

        LinearLayoutManager lm = new LinearLayoutManager(this);
        rvPartners.setLayoutManager(lm);
        rvPartners.setAdapter(adapter);

        rvPartners.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView view, int dx, int dy) {
                if (dy <= 0) return;
                int total = lm.getItemCount();
                int lastVisible = lm.findLastVisibleItemPosition();
                if (total > 0 && lastVisible >= total - 3 && hasNext && !isLoading) {
                    loadPage(currentPage + 1, false);
                }
            }
        });
    }

    private void setupSwipeRefresh() {
        swipeRefresh.setOnChildScrollUpCallback((parent, child) -> rvPartners.canScrollVertically(-1));
        swipeRefresh.setOnRefreshListener(this::onPullToRefresh);
    }

    private void onPullToRefresh() {
        triggerSearchNow();
        fetchActiveUsers();
    }

    private void handleIntentExtras() {
        Intent intent = getIntent();
        if (intent.hasExtra(HistoryActivity.EXTRA_QUERY)) {
            String query = intent.getStringExtra(HistoryActivity.EXTRA_QUERY);
            String mode = intent.getStringExtra(HistoryActivity.EXTRA_MODE);
            if (query != null) {
                etSearch.setText(query);
            }
            if (mode != null) {
                applyMode(mode);
            }
        }
        triggerSearchNow();
    }

    private void applyMode(String modeValue) {
        int index = SearchModes.indexOf(modeValue);
        selectedModeIndex = index;
        etMode.setText(SearchModes.LABELS[index], false);
    }

    private void triggerDebouncedSearch(boolean immediate) {
        if (debounceRunnable != null) {
            debounceHandler.removeCallbacks(debounceRunnable);
        }
        String q = currentQuery();
        if (!q.isEmpty() && q.length() < MIN_CHARS) {
            return;
        }
        debounceRunnable = () -> loadPage(0, true);
        debounceHandler.postDelayed(debounceRunnable, immediate ? 0L : DEBOUNCE_MS);
    }

    private void triggerSearchNow() {
        if (debounceRunnable != null) {
            debounceHandler.removeCallbacks(debounceRunnable);
        }
        loadPage(0, true);
    }

    private String currentQuery() {
        return etSearch.getText() != null ? etSearch.getText().toString().trim() : "";
    }

    private void loadPage(int page, boolean resetList) {
        String token = sessionManager.getToken();
        if (token == null) {
            logout();
            return;
        }

        String query    = currentQuery();
        String mode     = SearchModes.valueOf(selectedModeIndex);
        String searchBy = SearchBy.valueOf(selectedSearchByIndex);
        String gender   = selectedGender;
        String country  = selectedCountry;
        String state    = selectedState;

        String nameParam = query.isEmpty() ? null : query;
        final int seq = ++requestSeq;

        isLoading = true;
        if (resetList) {
            pbSearch.setVisibility(View.VISIBLE);
        }

        apiService.searchPartners(nameParam, mode, searchBy, gender, country, state,
                        page, PAGE_SIZE, "Bearer " + token)
                .enqueue(new Callback<PageResponse<Partner>>() {
                    @Override
                    public void onResponse(Call<PageResponse<Partner>> call,
                                           Response<PageResponse<Partner>> response) {
                        if (seq != requestSeq) return;
                        isLoading = false;
                        pbSearch.setVisibility(View.GONE);
                        swipeRefresh.setRefreshing(false);

                        if (response.code() == 401) {
                            Toast.makeText(SearchActivity.this,
                                    R.string.session_expired, Toast.LENGTH_SHORT).show();
                            logout();
                            return;
                        }
                        if (!response.isSuccessful() || response.body() == null) {
                            Toast.makeText(SearchActivity.this,
                                    getString(R.string.search_failed, response.code()),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }

                        PageResponse<Partner> body = response.body();
                        currentPage = body.getPage();
                        hasNext = body.isHasNext();

                        if (resetList) {
                            adapter.setHighlight(query, "EMAIL".equals(searchBy));
                            adapter.setPartners(body.getContent());
                        } else {
                            adapter.appendPartners(body.getContent());
                        }
                        tvEmpty.setVisibility(adapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);

                        if (resetList && !query.isEmpty()) {
                            saveHistoryToBackend(query, mode, (int) body.getTotalElements());
                        }
                    }

                    @Override
                    public void onFailure(Call<PageResponse<Partner>> call, Throwable t) {
                        if (seq != requestSeq) return;
                        isLoading = false;
                        pbSearch.setVisibility(View.GONE);
                        swipeRefresh.setRefreshing(false);
                        if (resetList) {
                            tvEmpty.setVisibility(View.VISIBLE);
                        }
                        Toast.makeText(SearchActivity.this,
                                getString(R.string.network_error, t.getMessage()),
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void onFavouriteToggled(int privateNo, boolean wasFavourite, boolean nowFavourite) {
        String token = sessionManager.getToken();
        if (token == null) return;

        if (nowFavourite) {
            favouriteIds.add(privateNo);
            apiService.addFavourite(privateNo, "Bearer " + token).enqueue(new Callback<Void>() {
                @Override
                public void onResponse(Call<Void> call, Response<Void> response) { }

                @Override
                public void onFailure(Call<Void> call, Throwable t) {
                    favouriteIds.remove(privateNo);
                    adapter.revertFavourite(privateNo, false);
                    Toast.makeText(SearchActivity.this,
                            R.string.network_error_short, Toast.LENGTH_SHORT).show();
                }
            });
        } else {
            favouriteIds.remove(privateNo);
            apiService.removeFavourite(privateNo, "Bearer " + token).enqueue(new Callback<Void>() {
                @Override
                public void onResponse(Call<Void> call, Response<Void> response) { }

                @Override
                public void onFailure(Call<Void> call, Throwable t) {
                    favouriteIds.add(privateNo);
                    adapter.revertFavourite(privateNo, true);
                    Toast.makeText(SearchActivity.this,
                            R.string.network_error_short, Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    private void loadFavouriteIds() {
        String token = sessionManager.getToken();
        if (token == null) return;

        apiService.getFavouriteIds("Bearer " + token).enqueue(new Callback<List<Integer>>() {
            @Override
            public void onResponse(Call<List<Integer>> call, Response<List<Integer>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    favouriteIds.clear();
                    favouriteIds.addAll(response.body());
                    adapter.setFavouriteIds(favouriteIds);
                }
            }

            @Override
            public void onFailure(Call<List<Integer>> call, Throwable t) { }
        });
    }

    private void fetchActiveUsers() {
        ActiveUsersHelper.fetch(apiService, this::updateActiveUsersSubtitle);
    }

    private void updateActiveUsersSubtitle(int count) {
        ActionBar ab = getSupportActionBar();
        if (ab == null) return;
        String text = "● " + count + " " + getString(R.string.active_users_suffix);
        SpannableString span = new SpannableString(text);
        span.setSpan(new ForegroundColorSpan(Color.parseColor("#22C55E")),
                0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ab.setSubtitle(span);
    }

    private void loadCountries() {
        String token = sessionManager.getToken();
        if (token == null) return;
        apiService.getCountries("Bearer " + token).enqueue(new Callback<List<String>>() {
            @Override
            public void onResponse(Call<List<String>> call, Response<List<String>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    countryList.clear();
                    countryList.addAll(response.body());
                    countryAdapter.notifyDataSetChanged();
                }
            }

            @Override
            public void onFailure(Call<List<String>> call, Throwable t) { }
        });
    }

    private void loadStates(String country) {
        String token = sessionManager.getToken();
        if (token == null) return;
        apiService.getStates(country, "Bearer " + token).enqueue(new Callback<List<String>>() {
            @Override
            public void onResponse(Call<List<String>> call, Response<List<String>> response) {
                stateList.clear();
                if (response.isSuccessful() && response.body() != null) {
                    stateList.addAll(response.body());
                }
                stateAdapter.notifyDataSetChanged();
            }

            @Override
            public void onFailure(Call<List<String>> call, Throwable t) { }
        });
    }

    private void loadSuggestions() {
        String token = sessionManager.getToken();
        if (token == null) return;
        apiService.getHistory("Bearer " + token).enqueue(new Callback<List<SearchHistory>>() {
            @SuppressWarnings("unchecked")
            @Override
            public void onResponse(Call<List<SearchHistory>> call,
                                   Response<List<SearchHistory>> response) {
                if (!response.isSuccessful() || response.body() == null) return;
                List<String> queries = new ArrayList<>();
                for (SearchHistory h : response.body()) {
                    queries.add(h.getQuery());
                }
                ArrayAdapter<String> a = (ArrayAdapter<String>) etSearch.getAdapter();
                if (a != null) {
                    a.clear();
                    a.addAll(queries);
                    a.notifyDataSetChanged();
                }
            }

            @Override
            public void onFailure(Call<List<SearchHistory>> call, Throwable t) { }
        });
    }

    private void saveHistoryToBackend(String query, String mode, int resultCount) {
        String token = sessionManager.getToken();
        if (token == null) return;
        apiService.saveHistory(new SaveHistoryRequest(query, mode, resultCount), "Bearer " + token)
                .enqueue(new Callback<SearchHistory>() {
                    @Override
                    public void onResponse(Call<SearchHistory> call, Response<SearchHistory> response) {
                        loadSuggestions();
                    }

                    @Override
                    public void onFailure(Call<SearchHistory> call, Throwable t) { }
                });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_HISTORY && resultCode == RESULT_OK && data != null) {
            String query = data.getStringExtra(HistoryActivity.EXTRA_QUERY);
            String mode = data.getStringExtra(HistoryActivity.EXTRA_MODE);
            if (query != null) {
                etSearch.setText(query);
            }
            if (mode != null) {
                applyMode(mode);
            }
            triggerSearchNow();
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_search, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_favourites) {
            startActivity(new Intent(this, FavouritesActivity.class));
            return true;
        }
        if (id == R.id.action_logout) {
            logout();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void logout() {
        sessionManager.logout();
        backToLogin();
    }

    private void backToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}