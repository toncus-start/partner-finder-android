package com.partnerfinder.app.utils;

import android.content.Context;
import android.content.SharedPreferences;

/** Stores the login session (bearer token + username) in SharedPreferences. */
public class SessionManager {

    private static final String PREF_NAME = "PartnerFinderSession";
    private static final String KEY_TOKEN = "AUTH_TOKEN";
    private static final String KEY_USERNAME = "USERNAME";

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void saveLogin(String token, String username) {
        prefs.edit()
                .putString(KEY_TOKEN, token)
                .putString(KEY_USERNAME, username)
                .apply();
    }

    public String getToken() {
        return prefs.getString(KEY_TOKEN, null);
    }

    /** Ready-to-send Authorization header value, or null when logged out. */
    public String getAuthHeader() {
        String token = getToken();
        return token == null ? null : "Bearer " + token;
    }

    public String getUsername() {
        return prefs.getString(KEY_USERNAME, null);
    }

    public boolean isLoggedIn() {
        return getToken() != null;
    }

    /** Clears the session = logout. */
    public void logout() {
        prefs.edit().clear().apply();
    }
}
