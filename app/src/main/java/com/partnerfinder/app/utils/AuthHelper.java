package com.partnerfinder.app.utils;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import com.partnerfinder.app.R;
import com.partnerfinder.app.activities.LoginActivity;
import com.partnerfinder.app.api.ApiService;
import com.partnerfinder.app.models.LoginResponse;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Central place for leaving the authenticated area: back to the login
 * screen, and (for a real logout) revoking the token on the backend via
 * POST /api/auth/logout before clearing the local session.
 *
 * <p>It also owns the <b>session-expired</b> path. Only a {@code 401
 * Unauthorized} means the bearer token is genuinely invalid (expired, revoked,
 * or replaced when the backend restarted), and every caller reacts the same
 * way: clear the stored token, tell the user, and return to the login screen.
 *
 * <p><b>A 5xx is never a logout.</b> A {@code 500}/{@code 502}/{@code 503}
 * (stale connection, Render waking up, a crashed request) is a transient
 * backend problem: the user is still signed in, so the app keeps the token,
 * keeps the current screen and offers a retry — see
 * {@link #isTransientServerError(int)}. The same goes for offline failures
 * ({@code onFailure}), which only ever show a message.
 */
public final class AuthHelper {

    /** Set once a session-expired redirect is in flight, to avoid duplicates. */
    private static long lastExpiryHandledAt = 0L;
    private static final long EXPIRY_DEBOUNCE_MS = 3_000L;

    private AuthHelper() {
    }

    /** Sends the user to the login screen, clearing the back stack. */
    public static void goToLogin(Context context) {
        Intent intent = new Intent(context, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        context.startActivity(intent);
    }

    /**
     * Revokes the token server-side (best effort), clears the local session
     * and returns to the login screen.
     */
    public static void logoutAndGoToLogin(Context context, SessionManager session, ApiService api) {
        String authHeader = session.getAuthHeader();
        if (authHeader != null && api != null) {
            api.logout(authHeader).enqueue(new Callback<LoginResponse>() {
                @Override
                public void onResponse(Call<LoginResponse> call, Response<LoginResponse> response) {
                }

                @Override
                public void onFailure(Call<LoginResponse> call, Throwable t) {
                }
            });
        }
        session.logout();
        goToLogin(context);
    }

    /**
     * True for failures that are the backend having a bad moment rather than a
     * security event: {@code 5xx}, {@code 408 Request Timeout} and
     * {@code 429 Too Many Requests}. These must never end the session.
     */
    public static boolean isTransientServerError(int code) {
        return code >= 500 || code == 408 || code == 429;
    }

    /**
     * One-line guard for every API callback:
     *
     * <pre>
     * if (AuthHelper.handleSessionExpired(MyActivity.this, response, session)) return;
     * </pre>
     *
     * <p>Note the qualified {@code MyActivity.this}: the call almost always
     * lives inside an anonymous {@code retrofit2.Callback}, where a bare
     * {@code this} would be the callback, not the Activity.
     *
     * @return true when the response was a 401 and the caller must stop
     *         processing it (the session is already cleared and the login
     *         screen is on its way in).
     */
    public static boolean handleSessionExpired(Activity activity, Response<?> response,
                                               SessionManager session) {
        if (response == null || response.code() != 401) {
            return false;
        }
        expireSession(activity, session);
        return true;
    }

    /**
     * Clears the session and shows the login screen. Nothing happens when the
     * user has already logged out (e.g. an explicit logout is in progress and
     * a late 401 lands afterwards), so the user is never told twice and never
     * pushed around after they asked to leave.
     */
    public static void expireSession(Activity activity, SessionManager session) {
        boolean wasLoggedIn = session != null && session.isLoggedIn();
        if (session != null) {
            session.logout();
        }
        if (!wasLoggedIn || activity == null || activity.isFinishing()) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastExpiryHandledAt < EXPIRY_DEBOUNCE_MS) {
            return;
        }
        lastExpiryHandledAt = now;

        Toast.makeText(activity, R.string.session_expired, Toast.LENGTH_LONG).show();
        goToLogin(activity);
        activity.finish();
    }
}
