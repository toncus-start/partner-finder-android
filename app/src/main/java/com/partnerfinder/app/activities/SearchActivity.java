package com.partnerfinder.app.activities;

import android.content.Context;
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
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.RangeSlider;
import com.google.android.material.snackbar.Snackbar;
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
import com.partnerfinder.app.utils.AuthHelper;
import com.partnerfinder.app.utils.GenderFilter;
import com.partnerfinder.app.utils.SearchBy;
import com.partnerfinder.app.utils.SearchModes;
import com.partnerfinder.app.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Main screen: search + filters + results.
 *
 * Aligned with the latest backend:
 *  · {@code minAge}/{@code maxAge} driven by the age RangeSlider, whose bounds
 *    come from GET /api/partners/ages;
 *  · {@code country}/{@code state} picked from GET /api/partners/countries and
 *    GET /api/partners/states?country=… (the backend owns the valid values);
 *  · every filter is optional, so an empty query browses the whole directory.
 *
 * <p>The interests filter was removed from the UI on request. The backend
 * still accepts {@code interests=} (it is optional and non-destructive), the
 * app simply stops sending it.
 */
public class SearchActivity extends AppCompatActivity {

    private static final int REQUEST_HISTORY = 101;
    private static final int PAGE_SIZE = 20;
    private static final long DEBOUNCE_MS = 300L;
    private static final long FILTER_DEBOUNCE_MS = 250L;
    private static final int MIN_CHARS = 2;
    private static final long ACTIVE_USERS_REFRESH_MS = 60_000L;

    private static final String STATE_PANEL_OPEN = "panel_open";
    private static final String STATE_GENDER_ID = "gender_id";
    private static final String STATE_MODE = "mode_index";
    private static final String STATE_SEARCH_BY = "search_by_index";
    private static final String STATE_COUNTRY = "country";
    private static final String STATE_STATE = "state";
    private static final String STATE_MIN_AGE = "min_age";
    private static final String STATE_MAX_AGE = "max_age";

    private MaterialToolbar toolbar;
    private TextInputLayout tilSearch, tilSearchBy, tilMode, tilCountry, tilState;
    private AutoCompleteTextView etSearch, etMode, etSearchBy, etCountry, etState;
    private MaterialButton btnSearch, btnHistory, btnFiltersToggle, btnClearAllFilters,
            btnClearFilters, btnRetry, btnApplyFilters;
    private ChipGroup genderGroup;
    private LinearLayout filtersPanel;
    private View emptyState;
    private RangeSlider sliderAge;
    private TextView tvEmpty, tvEmptyHint, tvResultsHeader, tvAgeRange;
    private RecyclerView rvPartners;
    private ProgressBar pbSearch;
    private SwipeRefreshLayout swipeRefresh;
    private PartnerAdapter adapter;
    private SessionManager sessionManager;
    private ApiService apiService;

    private int selectedModeIndex = 0;
    private int selectedSearchByIndex = 0;
    private Integer selectedGenderId = null;          // chip id, null = all
    private String selectedGender = null;
    private String selectedCountry = null;
    private String selectedState = null;
    private Integer selectedMinAge = null;
    private Integer selectedMaxAge = null;

    private static final int DEFAULT_AGE_MIN = 18;
    private static final int DEFAULT_AGE_MAX = 60;

    private int ageBoundMin = DEFAULT_AGE_MIN;
    private int ageBoundMax = DEFAULT_AGE_MAX;
    private boolean suppressCallbacks = false;

    private int currentPage = 0;
    private boolean hasNext = false;
    private boolean isLoading = false;
    private int requestSeq = 0;
    private int totalElements = 0;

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

    /** Facet loading bookkeeping — the source of the "empty dropdown" bug. */
    private boolean countriesLoading = false;
    private boolean countriesLoaded = false;
    private boolean statesLoading = false;
    private String statesLoadedFor = null;
    private boolean openCountryPickerWhenLoaded = false;
    private boolean openStatePickerWhenLoaded = false;

    /** False until the views are inflated: stops onResume from touching them. */
    private boolean uiReady = false;

    private final Set<Integer> favouriteIds = new java.util.HashSet<>();

    // ═══════════════════════════ LIFECYCLE ═══════════════════════════

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sessionManager = new SessionManager(this);

        if (!sessionManager.isLoggedIn()) {
            backToLogin();
            return;
        }

        setContentView(R.layout.activity_search);
        apiService = ApiClient.getApiService(this);

        toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        bindViews();
        setupSearchField();
        setupModeDropdown();
        setupSearchByDropdown();
        setupGenderChips();
        setupCountryStateDropdowns();
        setupFiltersToggle();
        setupAgeSlider();
        setupRecycler();
        setupSwipeRefresh();
        setupEmptyState();

        suppressCallbacks = true;
        restoreState(savedInstanceState);
        suppressCallbacks = false;

        updateFilterSummary();

        loadCountries();
        loadAges();
        loadSuggestions();

        uiReady = true;

        if (savedInstanceState == null) {
            handleIntentExtras();
        } else {
            triggerSearchNow();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // createContentView/onCreate may have bailed out (no session), in which
        // case none of the views or the API client exist yet. Touching them here
        // used to crash the app right after "session expired" was handled.
        if (!uiReady) return;
        loadFavouriteIds();
        activeUsersHandler.post(activeUsersRunnable);
    }

    @Override
    protected void onPause() {
        super.onPause();
        activeUsersHandler.removeCallbacks(activeUsersRunnable);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (!uiReady || filtersPanel == null) return;
        outState.putBoolean(STATE_PANEL_OPEN, filtersPanel.getVisibility() == View.VISIBLE);
        if (selectedGenderId != null) outState.putInt(STATE_GENDER_ID, selectedGenderId);
        outState.putInt(STATE_MODE, selectedModeIndex);
        outState.putInt(STATE_SEARCH_BY, selectedSearchByIndex);
        outState.putString(STATE_COUNTRY, selectedCountry);
        outState.putString(STATE_STATE, selectedState);
        if (selectedMinAge != null) outState.putInt(STATE_MIN_AGE, selectedMinAge);
        if (selectedMaxAge != null) outState.putInt(STATE_MAX_AGE, selectedMaxAge);
        if (etSearch != null && etSearch.getText() != null) {
            outState.putString("query", etSearch.getText().toString());
        }
    }

    private void bindViews() {
        tilSearch            = findViewById(R.id.tilSearch);
        tilSearchBy          = findViewById(R.id.tilSearchBy);
        tilMode              = findViewById(R.id.tilMode);
        tilCountry           = findViewById(R.id.tilCountry);
        tilState             = findViewById(R.id.tilState);
        etSearch             = findViewById(R.id.etSearch);
        etMode               = findViewById(R.id.etMode);
        etSearchBy           = findViewById(R.id.etSearchBy);
        etCountry            = findViewById(R.id.etCountry);
        etState              = findViewById(R.id.etState);
        btnSearch            = findViewById(R.id.btnSearch);
        btnHistory           = findViewById(R.id.btnHistory);
        btnFiltersToggle     = findViewById(R.id.btnFiltersToggle);
        btnClearAllFilters   = findViewById(R.id.btnClearAllFilters);
        btnClearFilters      = findViewById(R.id.btnClearFilters);
        btnRetry             = findViewById(R.id.btnRetry);
        btnApplyFilters      = findViewById(R.id.btnApplyFilters);
        genderGroup          = findViewById(R.id.genderGroup);
        filtersPanel         = findViewById(R.id.filtersPanel);
        emptyState           = findViewById(R.id.emptyState);
        sliderAge            = findViewById(R.id.sliderAge);
        tvEmpty              = findViewById(R.id.tvEmpty);
        tvEmptyHint          = findViewById(R.id.tvEmptyHint);
        tvResultsHeader      = findViewById(R.id.tvResultsHeader);
        tvAgeRange           = findViewById(R.id.tvAgeRange);
        rvPartners           = findViewById(R.id.rvPartners);
        pbSearch             = findViewById(R.id.pbSearch);
        swipeRefresh         = findViewById(R.id.swipeRefresh);
    }

    /** Restores filters after a configuration change (rotation). */
    private void restoreState(@Nullable Bundle state) {
        if (state == null) return;

        int genderId = state.getInt(STATE_GENDER_ID, View.NO_ID);
        if (genderId != View.NO_ID) {
            genderGroup.check(genderId);
        }

        // Clamp: a stale bundle must never index past the label arrays.
        selectedModeIndex = clampIndex(state.getInt(STATE_MODE, 0), SearchModes.LABELS.length);
        etMode.setText(SearchModes.LABELS[selectedModeIndex], false);

        selectedSearchByIndex = clampIndex(state.getInt(STATE_SEARCH_BY, 0), SearchBy.LABELS.length);
        etSearchBy.setText(SearchBy.LABELS[selectedSearchByIndex], false);
        applyKeyboardForSearchBy(selectedSearchByIndex);

        selectedCountry = state.getString(STATE_COUNTRY);
        if (selectedCountry != null) {
            etCountry.setText(selectedCountry, false);
            loadStates(selectedCountry, false);
        }
        selectedState = state.getString(STATE_STATE);
        if (selectedState != null) {
            etState.setText(selectedState, false);
        }
        updateLocationUi();

        if (state.containsKey(STATE_MIN_AGE) && state.containsKey(STATE_MAX_AGE)) {
            selectedMinAge = state.getInt(STATE_MIN_AGE);
            selectedMaxAge = state.getInt(STATE_MAX_AGE);
            setSliderRange(ageBoundMin, ageBoundMax, selectedMinAge, selectedMaxAge);
        }

        if (state.getBoolean(STATE_PANEL_OPEN, false)) {
            filtersPanel.setVisibility(View.VISIBLE);
        }

        String query = state.getString("query");
        if (query != null) {
            etSearch.setText(query);
            etSearch.setSelection(query.length());
        }
    }

    // ═══════════════════════════ SEARCH FIELD ═══════════════════════════

    private void setupSearchField() {
        etSearch.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, new ArrayList<String>()));

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                if (suppressCallbacks) return;
                triggerDebouncedSearch();
            }
        });

        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                etSearch.dismissDropDown();
                hideKeyboard();
                triggerSearchNow();
                return true;
            }
            return false;
        });

        btnSearch.setOnClickListener(v -> {
            etSearch.dismissDropDown();
            hideKeyboard();
            triggerSearchNow();
        });

        btnHistory.setOnClickListener(v ->
                startActivityForResult(new Intent(this, HistoryActivity.class), REQUEST_HISTORY));
    }

    /** Collapses the keyboard so the results are immediately visible. */
    private void hideKeyboard() {
        View focus = getCurrentFocus() != null ? getCurrentFocus() : etSearch;
        InputMethodManager imm =
                (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && focus != null) {
            imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        }
        if (etSearch != null) etSearch.clearFocus();
    }

    private void setupModeDropdown() {
        ArrayAdapter<String> a = new ArrayAdapter<>(
                this, android.R.layout.simple_list_item_1, SearchModes.LABELS);
        etMode.setAdapter(a);
        etMode.setText(SearchModes.LABELS[0], false);
        etMode.setOnItemClickListener((parent, view, position, id) -> {
            selectedModeIndex = position;
            if (suppressCallbacks) return;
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
            if (suppressCallbacks) return;
            triggerSearchNow();
        });
    }

    /** Keeps the search hint and keyboard type in sync with "Search by". */
    private void applyKeyboardForSearchBy(int index) {
        boolean numeric = SearchBy.isNumeric(index);
        etSearch.setInputType(numeric ? InputType.TYPE_CLASS_NUMBER : InputType.TYPE_CLASS_TEXT);
        int hint = numeric ? R.string.hint_search_private
                : ("EMAIL".equals(SearchBy.valueOf(index))
                        ? R.string.hint_search_email
                        : R.string.hint_search_name);
        tilSearch.setHint(getString(hint));
        tilSearch.setStartIconDrawable(R.drawable.ic_search);
    }

    // ═══════════════════════════ FILTERS ═══════════════════════════

    private void setupGenderChips() {
        genderGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            selectedGenderId = id;
            if (id == R.id.genderAll) {
                selectedGender = null;
            } else if (id == R.id.genderMale) {
                selectedGender = GenderFilter.MALE;
            } else if (id == R.id.genderFemale) {
                selectedGender = GenderFilter.FEMALE;
            } else if (id == R.id.genderUnknown) {
                selectedGender = GenderFilter.UNKNOWN;
            }
            updateFilterSummary();
            if (suppressCallbacks) return;
            triggerSearchNow();
        });
    }

    // ═══════════════════════ LOCATION (country / state) ═══════════════════════
    //
    // The backend owns the only valid values:
    //     GET /api/partners/countries
    //     GET /api/partners/states?country=India
    // so both fields are pickers (the layout makes them non-focusable) and the
    // selection is sent back as country= / state= on /api/partners/search.
    //
    // This is why the location filter used to look "dead": the fields were
    // AutoCompleteTextViews with inputType="none" *and* endIconMode="custom",
    // so neither typing nor tapping the end icon could ever open the list, and
    // the facets were fetched once at launch — a 401 or a cold Render instance
    // left the list permanently empty. A tap on the field (or its chevron) now
    // always opens a single-choice list, and the end icon becomes an X once a
    // value is set so the filter can be cleared in place.

    private void setupCountryStateDropdowns() {
        etCountry.setOnClickListener(v -> showCountryPicker());
        etState.setOnClickListener(v -> showStatePicker());

        tilCountry.setEndIconOnClickListener(v -> {
            if (selectedCountry == null) {
                showCountryPicker();
            } else {
                clearCountry();
            }
        });
        tilState.setEndIconOnClickListener(v -> {
            if (selectedState == null) {
                showStatePicker();
            } else {
                clearState();
            }
        });

        updateLocationUi();
    }

    /** Single-choice list of the countries the backend knows about. */
    private void showCountryPicker() {
        if (countryList.isEmpty()) {
            if (countriesLoading) {
                Toast.makeText(this, R.string.countries_loading, Toast.LENGTH_SHORT).show();
            } else if (countriesLoaded) {
                // A previous attempt finished with nothing: retry for the user.
                Toast.makeText(this, R.string.countries_load_failed, Toast.LENGTH_LONG).show();
                ensureCountriesLoaded(true);
            } else {
                openCountryPickerWhenLoaded = true;
                ensureCountriesLoaded(true);
            }
            return;
        }

        final List<String> options = new ArrayList<>();
        options.add(getString(R.string.location_any_country));
        options.addAll(countryList);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.hint_country)
                .setSingleChoiceItems(options.toArray(new String[0]),
                        Math.max(0, indexOfIgnoreCase(countryList, selectedCountry) + 1),
                        (dialog, which) -> {
                            dialog.dismiss();
                            if (which == 0) {
                                clearCountry();
                            } else {
                                selectCountry(options.get(which));
                            }
                        })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** States of the selected country (the backend needs country= first). */
    private void showStatePicker() {
        if (selectedCountry == null) {
            Toast.makeText(this, R.string.select_country_first, Toast.LENGTH_SHORT).show();
            return;
        }
        if (stateList.isEmpty()) {
            if (statesLoading) {
                Toast.makeText(this, R.string.states_loading, Toast.LENGTH_SHORT).show();
            } else if (selectedCountry.equals(statesLoadedFor)) {
                Toast.makeText(this, getString(R.string.no_states, selectedCountry),
                        Toast.LENGTH_SHORT).show();
            } else {
                openStatePickerWhenLoaded = true;
                loadStates(selectedCountry, true);
            }
            return;
        }

        final List<String> options = new ArrayList<>();
        options.add(getString(R.string.location_any_state));
        options.addAll(stateList);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.hint_state)
                .setSingleChoiceItems(options.toArray(new String[0]),
                        Math.max(0, indexOfIgnoreCase(stateList, selectedState) + 1),
                        (dialog, which) -> {
                            dialog.dismiss();
                            if (which == 0) {
                                clearState();
                            } else {
                                selectState(options.get(which));
                            }
                        })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void selectCountry(String country) {
        selectedCountry = country;
        etCountry.setText(country, false);

        // A state only ever belongs to one country: drop the old one.
        selectedState = null;
        etState.setText("", false);
        stateList.clear();
        statesLoadedFor = null;

        updateLocationUi();
        updateFilterSummary();
        if (suppressCallbacks) return;

        loadStates(country, false);
        triggerSearchNow();
    }

    private void clearCountry() {
        boolean hadSelection = selectedCountry != null || selectedState != null;
        selectedCountry = null;
        selectedState = null;
        etCountry.setText("", false);
        etState.setText("", false);
        stateList.clear();
        statesLoadedFor = null;
        updateLocationUi();
        updateFilterSummary();
        if (hadSelection && !suppressCallbacks) {
            triggerSearchNow();
        }
    }

    private void selectState(String state) {
        selectedState = state;
        etState.setText(state, false);
        updateLocationUi();
        updateFilterSummary();
        if (suppressCallbacks) return;
        triggerSearchNow();
    }

    private void clearState() {
        boolean hadSelection = selectedState != null;
        selectedState = null;
        etState.setText("", false);
        updateLocationUi();
        updateFilterSummary();
        if (hadSelection && !suppressCallbacks) {
            triggerSearchNow();
        }
    }

    /**
     * Keeps both location fields honest: State is only usable once a country is
     * chosen, and each end icon is an X (clear) when a value is set or a
     * chevron (open the list) when it is empty.
     */
    private void updateLocationUi() {
        if (tilCountry == null || tilState == null) return;

        boolean hasCountry = selectedCountry != null;
        boolean hasState = selectedState != null;

        tilCountry.setEndIconVisible(true);
        tilCountry.setEndIconDrawable(hasCountry ? R.drawable.ic_close : R.drawable.ic_expand_more);
        tilCountry.setEndIconContentDescription(getString(
                hasCountry ? R.string.cd_clear_country : R.string.cd_open_country));

        tilState.setEnabled(hasCountry);
        etState.setEnabled(hasCountry);
        tilState.setEndIconVisible(hasCountry);
        if (hasCountry) {
            tilState.setEndIconDrawable(hasState ? R.drawable.ic_close : R.drawable.ic_expand_more);
            tilState.setEndIconContentDescription(getString(
                    hasState ? R.string.cd_clear_state : R.string.cd_open_state));
        }
    }

    /** Case-insensitive index of a value in a facet list, or -1. */
    private static int indexOfIgnoreCase(List<String> list, String value) {
        if (list == null || value == null) return -1;
        for (int i = 0; i < list.size(); i++) {
            String item = list.get(i);
            if (item != null && item.equalsIgnoreCase(value.trim())) return i;
        }
        return -1;
    }

    private static int clampIndex(int index, int length) {
        if (length <= 0) return 0;
        return Math.max(0, Math.min(length - 1, index));
    }

    private void setupFiltersToggle() {
        btnFiltersToggle.setOnClickListener(v -> {
            boolean showing = filtersPanel.getVisibility() == View.VISIBLE;
            filtersPanel.setVisibility(showing ? View.GONE : View.VISIBLE);
            // Opening the panel is the natural moment to (re)load the country
            // list if the launch-time request failed or came back empty.
            if (!showing && countryList.isEmpty()) {
                ensureCountriesLoaded(false);
            }
            updateFilterSummary();
        });
        if (btnClearAllFilters != null) {
            btnClearAllFilters.setOnClickListener(v -> clearAllFilters());
        }
        btnClearFilters.setOnClickListener(v -> clearAllFilters());
        btnApplyFilters.setOnClickListener(v -> {
            filtersPanel.setVisibility(View.GONE);
            updateFilterSummary();
            rvPartners.scrollToPosition(0);
        });
    }

    private void setupAgeSlider() {
        // The slider is configured entirely in code: Material declares
        // valueFrom/valueTo/stepSize in the *android:* namespace, and mixing the
        // namespaces up is a hard AAPT error. Keeping the layout attribute-free
        // avoids that class of breakage completely.
        // Order matters — widen, set thumbs, then narrow, so the slider is never
        // in an invalid (value outside bounds) state when it is laid out.
        if (sliderAge.getStepSize() <= 0f) {
            sliderAge.setStepSize(1f);
        }
        sliderAge.setValueTo(DEFAULT_AGE_MAX);
        sliderAge.setValues((float) DEFAULT_AGE_MIN, (float) DEFAULT_AGE_MAX);
        sliderAge.setValueFrom(DEFAULT_AGE_MIN);

        ageBoundMin = Math.round(sliderAge.getValueFrom());
        ageBoundMax = Math.round(sliderAge.getValueTo());
        updateAgeLabel();

        sliderAge.addOnChangeListener((slider, value, fromUser) -> {
            List<Float> values = sliderAge.getValues();
            if (values.size() < 2) return;
            int min = Math.round(values.get(0));
            int max = Math.round(values.get(1));

            boolean active = !(min <= ageBoundMin && max >= ageBoundMax);
            selectedMinAge = active ? min : null;
            selectedMaxAge = active ? max : null;
            updateAgeLabel();
            updateFilterSummary();

            if (fromUser && !suppressCallbacks) {
                triggerDebounced(FILTER_DEBOUNCE_MS);
            }
        });
    }

    /**
     * Moves the slider to a new [min,max] window and thumb values without ever
     * passing through an invalid (value outside bounds) state, which would make
     * RangeSlider throw during the next layout pass:
     * widen → set values → narrow.
     */
    private void setSliderRange(int min, int max, int valueLow, int valueHigh) {
        if (min >= max) return;
        suppressCallbacks = true;

        float currentFrom = sliderAge.getValueFrom();
        float currentTo = sliderAge.getValueTo();
        sliderAge.setValueFrom(Math.min(currentFrom, min));
        sliderAge.setValueTo(Math.max(currentTo, max));

        float low = Math.max(min, Math.min(max, Math.min(valueLow, valueHigh)));
        float high = Math.max(low, Math.min(max, Math.max(valueLow, valueHigh)));
        sliderAge.setValues(low, high);

        sliderAge.setValueFrom(min);
        sliderAge.setValueTo(max);

        suppressCallbacks = false;
        updateAgeLabel();
        updateFilterSummary();
    }

    private void updateAgeLabel() {
        if (tvAgeRange == null) return;
        if (selectedMinAge == null || selectedMaxAge == null) {
            tvAgeRange.setText(R.string.age_any);
        } else {
            tvAgeRange.setText(getString(R.string.age_range_label, selectedMinAge, selectedMaxAge));
        }
    }

    /** Number of active filters, shown on the Filters button and header. */
    private int activeFilterCount() {
        int count = 0;
        if (selectedGender != null) count++;
        if (selectedCountry != null || selectedState != null) count++;
        if (selectedMinAge != null || selectedMaxAge != null) count++;
        return count;
    }

    /** Refreshes the Filters button label, header action and age label. */
    private void updateFilterSummary() {
        if (btnFiltersToggle == null) return;
        boolean open = filtersPanel.getVisibility() == View.VISIBLE;
        int active = activeFilterCount();

        if (open) {
            btnFiltersToggle.setText(active > 0
                    ? getString(R.string.filters_hide_count, active)
                    : getString(R.string.filters_hide));
        } else if (active > 0) {
            btnFiltersToggle.setText(getString(R.string.filters_count, active));
        } else {
            btnFiltersToggle.setText(R.string.filters_show);
        }
        btnClearFilters.setVisibility(active > 0 ? View.VISIBLE : View.GONE);
    }

    private void clearAllFilters() {
        suppressCallbacks = true;

        selectedGender = null;
        selectedGenderId = R.id.genderAll;
        genderGroup.check(R.id.genderAll);

        selectedCountry = null;
        selectedState = null;
        etCountry.setText("", false);
        etState.setText("", false);
        stateList.clear();
        statesLoadedFor = null;
        updateLocationUi();

        selectedMinAge = null;
        selectedMaxAge = null;
        sliderAge.setValues((float) ageBoundMin, (float) ageBoundMax);
        updateAgeLabel();

        suppressCallbacks = false;
        updateFilterSummary();
        triggerSearchNow();
    }

    // ═══════════════════════════ LIST ═══════════════════════════

    private void setupRecycler() {
        adapter = new PartnerAdapter();
        adapter.setOnLoadMoreListener(() -> {
            if (hasNext && !isLoading) {
                loadPage(currentPage + 1, false);
            }
        });
        adapter.setOnFavouriteToggleListener(this::onFavouriteToggled);

        // Responsive: one column on phones, two on tablets (values-sw600dp).
        final int columns = Math.max(1, getResources().getInteger(R.integer.partner_columns));
        GridLayoutManager lm = new GridLayoutManager(this, columns);
        lm.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return adapter.getSpanSize(position, columns);
            }
        });
        rvPartners.setLayoutManager(lm);
        rvPartners.setAdapter(adapter);
        adapter.setFooterEnabled(true);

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

    private void setupEmptyState() {
        btnRetry.setOnClickListener(v -> triggerSearchNow());
    }

    private void onPullToRefresh() {
        triggerSearchNow();
        // A fresh country list makes location filters recoverable after a
        // network blip without leaving the screen.
        if (countryList.isEmpty()) {
            ensureCountriesLoaded(false);
        }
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

    private void triggerDebouncedSearch() {
        triggerDebounced(DEBOUNCE_MS);
    }

    private void triggerDebounced(long delayMs) {
        if (debounceRunnable != null) {
            debounceHandler.removeCallbacks(debounceRunnable);
        }
        String q = currentQuery();
        if (!q.isEmpty() && q.length() < MIN_CHARS) {
            return;
        }
        debounceRunnable = () -> loadPage(0, true);
        debounceHandler.postDelayed(debounceRunnable, delayMs);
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

    // ═══════════════════════════ DATA ═══════════════════════════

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
        Integer minAge  = selectedMinAge;
        Integer maxAge  = selectedMaxAge;

        // The "name" parameter is only meaningful for name/email/private-no
        // searches; it is simply omitted when the field is empty.
        String nameParam = query.isEmpty() ? null : query;
        final int seq = ++requestSeq;

        isLoading = true;
        if (resetList) {
            pbSearch.setVisibility(View.VISIBLE);
            emptyState.setVisibility(View.GONE);
            tvResultsHeader.setText(R.string.results_loading);
        } else {
            adapter.setFooterState(true, false, totalElements);
        }

        apiService.searchPartners(nameParam, mode, searchBy, gender, country, state,
                        minAge, maxAge, page, PAGE_SIZE, "Bearer " + token)
                .enqueue(new Callback<PageResponse<Partner>>() {
                    @Override
                    public void onResponse(Call<PageResponse<Partner>> call,
                                           Response<PageResponse<Partner>> response) {
                        if (seq != requestSeq) return;
                        isLoading = false;
                        pbSearch.setVisibility(View.GONE);
                        swipeRefresh.setRefreshing(false);

                        if (AuthHelper.handleSessionExpired(
                                SearchActivity.this, response, sessionManager)) {
                            return;
                        }
                        if (!response.isSuccessful() || response.body() == null) {
                            showLoadError(response.code());
                            return;
                        }

                        PageResponse<Partner> body = response.body();
                        currentPage = body.getPage();
                        hasNext = body.isHasNext();
                        totalElements = (int) body.getTotalElements();

                        if (resetList) {
                            adapter.setHighlight(query, "EMAIL".equals(searchBy));
                            adapter.setPartners(body.getContent());
                            // A new filter/query means new results: start at the top.
                            rvPartners.scrollToPosition(0);
                        } else {
                            adapter.appendPartners(body.getContent());
                        }
                        adapter.setFooterState(false, !hasNext, totalElements);

                        updateResultsHeader(query);
                        showContent(adapter.getItemCount() > 0, query);

                        if (resetList && !query.isEmpty()) {
                            saveHistoryToBackend(query, mode, totalElements);
                        }
                    }

                    @Override
                    public void onFailure(Call<PageResponse<Partner>> call, Throwable t) {
                        if (seq != requestSeq) return;
                        isLoading = false;
                        pbSearch.setVisibility(View.GONE);
                        swipeRefresh.setRefreshing(false);
                        adapter.setFooterState(false, false, totalElements);
                        showLoadError(-1);
                    }
                });
    }

    /** Results-count line: "All partners · 48 results" / "3 results for “ani”". */
    private void updateResultsHeader(String query) {
        tvResultsHeader.setText(query.isEmpty()
                ? getString(R.string.results_count, totalElements)
                : getString(R.string.results_count_for, totalElements, query));
    }

    private void showContent(boolean hasItems, String query) {
        if (hasItems) {
            emptyState.setVisibility(View.GONE);
            rvPartners.setVisibility(View.VISIBLE);
            return;
        }

        rvPartners.setVisibility(View.VISIBLE);
        emptyState.setVisibility(View.VISIBLE);
        btnRetry.setVisibility(View.GONE);
        tvEmpty.setText(query.isEmpty() ? R.string.no_partners_yet : R.string.no_partners_found);
        tvEmptyHint.setText(query.isEmpty() ? R.string.browse_hint : R.string.no_matches_hint);
    }

    private void showLoadError(int code) {
        boolean hasItems = adapter != null && adapter.getItemCount() > 0;
        tvResultsHeader.setText(hasItems ? getString(R.string.results_count, totalElements)
                : getString(R.string.load_error_title));
        if (!hasItems) {
            emptyState.setVisibility(View.VISIBLE);
            btnRetry.setVisibility(View.VISIBLE);
            tvEmpty.setText(R.string.load_error_title);
            tvEmptyHint.setText(R.string.check_connection);
        }
        if (AuthHelper.isTransientServerError(code)) {
            // 5xx / 408 / 429: the backend had a bad moment, the user is still
            // signed in. Keep the list and everything else exactly as it is and
            // offer a one-tap retry instead of dumping them back to login.
            Snackbar.make(findViewById(android.R.id.content),
                            R.string.server_error_retry, Snackbar.LENGTH_LONG)
                    .setAction(R.string.retry, v -> triggerSearchNow())
                    .show();
            return;
        }
        if (code > 0) {
            Toast.makeText(this, getString(R.string.search_failed, code), Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, R.string.network_error_short, Toast.LENGTH_SHORT).show();
        }
    }

    // ═══════════════════════════ FACETS ═══════════════════════════

    /** GET /api/partners/ages — bounds for the age range slider. */
    private void loadAges() {
        String auth = sessionManager.getAuthHeader();
        if (auth == null) return;
        apiService.getAges(auth).enqueue(new Callback<List<Integer>>() {
            @Override
            public void onResponse(Call<List<Integer>> call, Response<List<Integer>> response) {
                if (AuthHelper.handleSessionExpired(
                        SearchActivity.this, response, sessionManager)) {
                    return;
                }
                if (!response.isSuccessful() || response.body() == null || response.body().isEmpty()) {
                    return;
                }
                List<Integer> ages = response.body();
                int min = Integer.MAX_VALUE;
                int max = Integer.MIN_VALUE;
                for (Integer age : ages) {
                    if (age == null) continue;
                    min = Math.min(min, age);
                    max = Math.max(max, age);
                }
                if (min == Integer.MAX_VALUE || max == Integer.MIN_VALUE || min >= max) {
                    return;
                }
                ageBoundMin = min;
                ageBoundMax = max;

                if (selectedMinAge != null && selectedMaxAge != null) {
                    setSliderRange(min, max, selectedMinAge, selectedMaxAge);
                } else {
                    setSliderRange(min, max, min, max);
                }
            }

            @Override
            public void onFailure(Call<List<Integer>> call, Throwable t) { }
        });
    }

    // ═══════════════════════════ FAVOURITES & LOADERS ═══════════════════════════

    private void onFavouriteToggled(int privateNo, boolean wasFavourite, boolean nowFavourite) {
        String auth = sessionManager.getAuthHeader();
        if (auth == null) return;

        if (nowFavourite) {
            favouriteIds.add(privateNo);
            apiService.addFavourite(privateNo, auth).enqueue(new Callback<Void>() {
                @Override
                public void onResponse(Call<Void> call, Response<Void> response) {
                    // A favourite toggle is a background write: never a logout.
                    if (response.isSuccessful()) {
                        return;
                    }
                    // Keep the row honest: the star goes back to what it was.
                    favouriteIds.remove(privateNo);
                    adapter.revertFavourite(privateNo, false);
                    if (!AuthHelper.handleBackgroundUnauthorized(response)) {
                        Toast.makeText(SearchActivity.this,
                                R.string.network_error_short, Toast.LENGTH_SHORT).show();
                    }
                }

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
            apiService.removeFavourite(privateNo, auth).enqueue(new Callback<Void>() {
                @Override
                public void onResponse(Call<Void> call, Response<Void> response) {
                    // A favourite toggle is a background write: never a logout.
                    if (response.isSuccessful()) {
                        return;
                    }
                    favouriteIds.add(privateNo);
                    adapter.revertFavourite(privateNo, true);
                    if (!AuthHelper.handleBackgroundUnauthorized(response)) {
                        Toast.makeText(SearchActivity.this,
                                R.string.network_error_short, Toast.LENGTH_SHORT).show();
                    }
                }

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
        String auth = sessionManager.getAuthHeader();
        if (auth == null) return;

        apiService.getFavouriteIds(auth).enqueue(new Callback<List<Integer>>() {
            @Override
            public void onResponse(Call<List<Integer>> call, Response<List<Integer>> response) {
                if (AuthHelper.handleSessionExpired(
                        SearchActivity.this, response, sessionManager)) {
                    return;
                }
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
        if (apiService == null) return;
        ActiveUsersHelper.fetch(apiService, this::updateActiveUsersSubtitle,
                () -> AuthHelper.handleUnauthorized(this, sessionManager,
                        "GET /api/stats/active-users"));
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
        ensureCountriesLoaded(false);
    }

    /**
     * GET /api/partners/countries, retryable. The list used to be requested
     * exactly once at launch: a 401 or a sleeping Render instance left the
     * country dropdown permanently empty, which made the location filter look
     * broken even though the backend was returning the right data.
     */
    private void ensureCountriesLoaded(boolean userInitiated) {
        if (countriesLoading) return;

        String auth = sessionManager.getAuthHeader();
        if (auth == null) {
            onSessionExpired();
            return;
        }

        countriesLoading = true;
        apiService.getCountries(auth).enqueue(new Callback<List<String>>() {
            @Override
            public void onResponse(Call<List<String>> call, Response<List<String>> response) {
                countriesLoading = false;
                if (AuthHelper.handleSessionExpired(
                        SearchActivity.this, response, sessionManager)) {
                    return;
                }

                if (response.isSuccessful() && response.body() != null) {
                    countryList.clear();
                    countryList.addAll(response.body());
                    countriesLoaded = true;
                } else {
                    countriesLoaded = true;      // tried; nothing usable came back
                    if (userInitiated) {
                        Toast.makeText(SearchActivity.this,
                                R.string.countries_load_failed, Toast.LENGTH_LONG).show();
                    }
                }

                if (openCountryPickerWhenLoaded && !countryList.isEmpty()) {
                    openCountryPickerWhenLoaded = false;
                    showCountryPicker();
                }
            }

            @Override
            public void onFailure(Call<List<String>> call, Throwable t) {
                countriesLoading = false;
                countriesLoaded = true;
                openCountryPickerWhenLoaded = false;
                if (userInitiated) {
                    Toast.makeText(SearchActivity.this,
                            R.string.network_error_short, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    /**
     * GET /api/partners/states?country=…, retryable and race-safe: a response
     * for a country the user has already changed away from is dropped.
     */
    private void loadStates(String country, boolean userInitiated) {
        if (country == null) return;

        String auth = sessionManager.getAuthHeader();
        if (auth == null) {
            onSessionExpired();
            return;
        }

        final String requested = country;
        statesLoading = true;
        stateList.clear();
        updateLocationUi();

        apiService.getStates(requested, auth).enqueue(new Callback<List<String>>() {
            @Override
            public void onResponse(Call<List<String>> call, Response<List<String>> response) {
                statesLoading = false;
                if (AuthHelper.handleSessionExpired(
                        SearchActivity.this, response, sessionManager)) {
                    return;
                }
                if (!requested.equals(selectedCountry)) {
                    return;                      // the user moved on; ignore
                }

                stateList.clear();
                if (response.isSuccessful() && response.body() != null) {
                    stateList.addAll(response.body());
                    statesLoadedFor = requested;
                    if (openStatePickerWhenLoaded && !stateList.isEmpty()) {
                        openStatePickerWhenLoaded = false;
                        showStatePicker();
                    }
                } else {
                    statesLoadedFor = null;
                    openStatePickerWhenLoaded = false;
                    if (userInitiated) {
                        Toast.makeText(SearchActivity.this,
                                getString(R.string.states_load_failed, requested),
                                Toast.LENGTH_SHORT).show();
                    }
                }
                updateLocationUi();
            }

            @Override
            public void onFailure(Call<List<String>> call, Throwable t) {
                statesLoading = false;
                openStatePickerWhenLoaded = false;
                if (requested.equals(selectedCountry)) {
                    stateList.clear();
                    statesLoadedFor = null;
                    updateLocationUi();
                }
                if (userInitiated) {
                    Toast.makeText(SearchActivity.this,
                            R.string.network_error_short, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    /** Shared reaction to an expired/invalid token: back to the login screen. */
    private void onSessionExpired() {
        AuthHelper.expireSession(this, sessionManager);
    }

    private void loadSuggestions() {
        String auth = sessionManager.getAuthHeader();
        if (auth == null) return;
        apiService.getHistory(auth).enqueue(new Callback<List<SearchHistory>>() {
            @SuppressWarnings("unchecked")
            @Override
            public void onResponse(Call<List<SearchHistory>> call,
                                   Response<List<SearchHistory>> response) {
                if (AuthHelper.handleSessionExpired(
                        SearchActivity.this, response, sessionManager)) {
                    return;
                }
                if (!response.isSuccessful() || response.body() == null) return;
                List<String> queries = new ArrayList<>();
                for (SearchHistory h : response.body()) {
                    if (h.getQuery() != null && !queries.contains(h.getQuery())) {
                        queries.add(h.getQuery());
                    }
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

    /**
     * POST /api/history — a side effect of a search the user has already run,
     * so it must never disturb the screen.
     *
     * <p>The backend answered this write with {@code 401} while accepting the
     * same token on the search itself; treating that as "session expired" is
     * what threw the user back to the login screen in a loop. A 401 here is
     * now logged and ignored ({@link AuthHelper#handleBackgroundUnauthorized}),
     * the search results stay on screen, and a genuinely dead token is caught
     * by the reads that follow.
     */
    private void saveHistoryToBackend(String query, String mode, int resultCount) {
        String auth = sessionManager.getAuthHeader();
        if (auth == null) return;
        apiService.saveHistory(new SaveHistoryRequest(query, mode, resultCount), auth)
                .enqueue(new Callback<SearchHistory>() {
                    @Override
                    public void onResponse(Call<SearchHistory> call, Response<SearchHistory> response) {
                        if (AuthHelper.handleBackgroundUnauthorized(response)) {
                            return;
                        }
                        if (!response.isSuccessful()) {
                            return;
                        }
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
        AuthHelper.logoutAndGoToLogin(this, sessionManager, apiService);
        finish();
    }

    private void backToLogin() {
        AuthHelper.goToLogin(this);
        finish();
    }
}
