package com.partnerfinder.app.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * The single source of truth for the login session: the bearer token and the
 * username, persisted in {@link SharedPreferences} so the user stays signed in
 * across app restarts, process deaths and device reboots.
 *
 * <p>The backend issues a database-persisted UUID token with a 7-day validity
 * window ({@code APP_AUTH_TOKEN_VALIDITY=P7D}) and it survives Render
 * sleep/wake cycles, so the token is worth keeping: the app attaches it to
 * every request automatically (see {@code AuthInterceptor}) and only throws it
 * away on an explicit logout or a real {@code 401 Unauthorized} — never on a
 * network error or a {@code 5xx}.
 *
 * <p>Writes use {@link SharedPreferences.Editor#commit()} rather than
 * {@code apply()}: the login screen hands over to the search screen
 * immediately, and a commit guarantees the token is on disk before the process
 * can be killed (the values are two short strings, so the cost is negligible).
 */
public class SessionManager {

    private static final String TAG = "SessionManager";
    private static final String PREF_NAME = "PartnerFinderSession";
    private static final String KEY_TOKEN = "AUTH_TOKEN";
    private static final String KEY_USERNAME = "USERNAME";
    private static final String KEY_LOGIN_AT = "LOGIN_AT";
    private static final String BEARER_PREFIX = "Bearer ";

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    /** Stores the session. The token is normalized before it is written. */
    public void saveLogin(String token, String username) {
        String clean = normalizeToken(token);
        if (clean == null) {
            Log.w(TAG, "saveLogin called without a token - session not saved");
            return;
        }
        prefs.edit()
                .putString(KEY_TOKEN, clean)
                .putString(KEY_USERNAME, username)
                .putLong(KEY_LOGIN_AT, System.currentTimeMillis())
                .commit();
    }

    /** Raw token (no "Bearer " prefix), or null when there is no session. */
    public String getToken() {
        String token = normalizeToken(prefs.getString(KEY_TOKEN, null));
        if (token == null && prefs.contains(KEY_TOKEN)) {
            // Never hand out a blank token: an empty string would be sent as
            // "Authorization: Bearer " and the backend would answer 401, which
            // the app would treat as "session expired".
            Log.w(TAG, "stored token is blank - clearing it");
            prefs.edit().remove(KEY_TOKEN).commit();
        }
        return token;
    }

    /** Ready-to-send Authorization header value, or null when logged out. */
    public String getAuthHeader() {
        String token = getToken();
        return token == null ? null : BEARER_PREFIX + token;
    }

    public String getUsername() {
        return prefs.getString(KEY_USERNAME, null);
    }

    /** When the current token was stored (ms since epoch), or 0 if unknown. */
    public long getLoginAt() {
        return prefs.getLong(KEY_LOGIN_AT, 0L);
    }

    /** True when a usable token is persisted — i.e. the user stays signed in. */
    public boolean isLoggedIn() {
        return getToken() != null;
    }

    /** Clears the session = logout. Persisted immediately. */
    public void logout() {
        prefs.edit().clear().commit();
    }

    /**
     * Trims the token and tolerates a stored "Bearer " prefix (e.g. if an
     * older build or a manual edit ever wrote one), so the header can never
     * become "Bearer Bearer …". Returns null for null/blank input.
     */
    private static String normalizeToken(String raw) {
        if (raw == null) {
            return null;
        }
        String token = raw.trim();
        if (token.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            token = token.substring(BEARER_PREFIX.length()).trim();
        }
        return token.isEmpty() ? null : token;
    }
}
