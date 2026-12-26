package com.partnerfinder.app.utils;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

/**
 * Stores a list of recent search queries in SharedPreferences.
 * Most recent first, no duplicates.
 */
public class SearchHistoryManager {

    private static final String PREF_NAME = "SearchHistoryPrefs";
    private static final String KEY_HISTORY = "search_history";
    private static final int MAX_HISTORY = 20;

    private final SharedPreferences prefs;
    private final Gson gson;

    public SearchHistoryManager(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        gson = new Gson();
    }

    /** Adds a query to the history (removes duplicates, keeps most recent first). */
    public void addSearch(String query) {
        if (query == null || query.trim().isEmpty()) return;
        query = query.trim();

        List<String> history = getHistory();
        history.remove(query);                     // remove existing if any
        history.add(0, query);                     // add to front
        if (history.size() > MAX_HISTORY) {
            history = history.subList(0, MAX_HISTORY);
        }
        saveHistory(history);
    }

    /** Returns the search history as a list (most recent first). */
    public List<String> getHistory() {
        String json = prefs.getString(KEY_HISTORY, "[]");
        Type type = new TypeToken<List<String>>() {}.getType();
        List<String> history = gson.fromJson(json, type);
        if (history == null) {
            history = new ArrayList<>();
        }
        return history;
    }

    /** Clears all history. */
    public void clearHistory() {
        prefs.edit().remove(KEY_HISTORY).apply();
    }

    private void saveHistory(List<String> history) {
        String json = gson.toJson(history);
        prefs.edit().putString(KEY_HISTORY, json).apply();
    }
}