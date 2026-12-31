package com.partnerfinder.app.utils;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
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
 * <p>It also owns the <b>session-expired</b> path, and that path is
 * deliberately conservative:
 *
 * <ul>
 *   <li><b>A 5xx is never a logout.</b> {@code 500}/{@code 502}/{@code 503}
 *       (stale connection, Render waking up) and {@code 408}/{@code 429} are
 *       transient: the session survives and the caller shows a retry — see
 *       {@link #isTransientServerError(int)}.</li>
 *   <li><b>A 401 is only a logout when the token is actually dead.</b> The
 *       backend can answer 401 on one endpoint while the very same token is
 *       accepted by every other endpoint (this is exactly what happened with
 *       {@code POST /api/history}: the search, history and favourites reads
 *       returned 200 with the token and the history write was answered {@code
 *       401 WWW-Authenticate: Basic realm="Realm"}). Logging out on that
 *       single response threw the user back to the login screen in the middle
 *       of a search, over and over.</li>
 * </ul>
 *
 * <p>So a 401 is compared with the last proof of life of the token: every
 * successful authenticated response is recorded by {@code AuthInterceptor}
 * through {@link #noteAuthenticatedSuccess(String)}. If the token worked
 * within {@link #AUTH_PROOF_WINDOW_MS}, the 401 is treated as an endpoint
 * problem — the session is kept and only that screen shows an error. When
 * there is no such proof (the token really expired or was revoked), the old
 * behaviour applies: clear the session and go back to login.
 */
public final class AuthHelper {

    private static final String TAG = "PF-AUTH";

    /** Set once a session-expired redirect is in flight, to avoid duplicates. */
    private static long lastExpiryHandledAt = 0L;
    private static final long EXPIRY_DEBOUNCE_MS = 3_000L;

    /**
     * How long a successful authenticated call counts as proof that the token
     * is alive. A 401 inside this window cannot mean "your token expired": the
     * server accepted the same token seconds ago. Short enough that a token
     * that really expires still lands the user on the login screen within the
     * same minute.
     */
    private static final long AUTH_PROOF_WINDOW_MS = 30_000L;

    /** The Authorization header value of the last call the backend accepted. */
    private static String lastAcceptedAuthHeader = null;
    private static long lastAcceptedAuthAt = 0L;

    private AuthHelper() {
    }

    /**
     * Called by {@code AuthInterceptor} for every 2xx response: the backend
     * just accepted this exact bearer token.
     */
    public static synchronized void noteAuthenticatedSuccess(String authHeader) {
        if (authHeader == null) {
            return;
        }
        lastAcceptedAuthHeader = authHeader;
        lastAcceptedAuthAt = System.currentTimeMillis();
    }

    /** Forgets the proof of life (after a logout / session expiry). */
    public static synchronized void clearAuthProof() {
        lastAcceptedAuthHeader = null;
        lastAcceptedAuthAt = 0L;
    }

    /**
     * Age in ms of the last time the backend accepted {@code authHeader}, or
     * a negative value when there is no proof for this exact token (never
     * used, or the session changed since).
     */
    private static synchronized long millisSinceAccepted(String authHeader) {
        if (authHeader == null || lastAcceptedAuthHeader == null
                || !authHeader.equals(lastAcceptedAuthHeader)) {
            return -1L;
        }
        return System.currentTimeMillis() - lastAcceptedAuthAt;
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
        clearAuthProof();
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
     * One-line guard for every authenticated API callback:
     *
     * <pre>
     * if (AuthHelper.handleSessionExpired(MyActivity.this, response, session)) return;
     * </pre>
     *
     * <p>Note the qualified {@code MyActivity.this}: the call almost always
     * lives inside an anonymous {@code retrofit2.Callback}, where a bare
     * {@code this} would be the callback, not the Activity.
     *
     * @return true when the caller must stop processing this response because
     *         the session was ended (login screen is on its way in). A 401
     *         that does <b>not</b> prove a dead token returns false, so the
     *         caller falls through to its normal error handling and the user
     *         stays signed in.
     */
    public static boolean handleSessionExpired(Activity activity, Response<?> response,
                                               SessionManager session) {
        if (response == null || response.code() != 401) {
            return false;
        }
        return handleUnauthorized(activity, session, describe(response));
    }

    /**
     * The same rule, for 401s that do not come from a Retrofit
     * {@link Response} (e.g. the active-users helper).
     */
    public static boolean handleUnauthorized(Activity activity, SessionManager session,
                                             String source) {
        String authHeader = session != null ? session.getAuthHeader() : null;
        long proofAge = millisSinceAccepted(authHeader);
        if (proofAge >= 0 && proofAge <= AUTH_PROOF_WINDOW_MS) {
            Log.w(TAG, "401 from " + source + " but the backend accepted this same token "
                    + proofAge + " ms ago - keeping the session (endpoint-specific rejection"
                    + " of a live token, not an expired session)");
            return false;
        }
        Log.w(TAG, "401 from " + source + " with no recent accepted call for this token -"
                + " session must be re-established");
        expireSession(activity, session);
        return true;
    }

    /**
     * Fire-and-forget writes ({@code POST /api/history}, favourite toggles) are
     * side effects of a screen the user is already using: if the backend
     * refuses one of them the search must keep working. They never end the
     * session — a genuinely dead token is caught by the reads that follow.
     *
     * @return true when the response was a 401 (caller should stop).
     */
    public static boolean handleBackgroundUnauthorized(Response<?> response) {
        if (response == null || response.code() != 401) {
            return false;
        }
        Log.w(TAG, "401 from " + describe(response) + " on a background write - ignored, the"
                + " session is kept and the screen keeps working");
        return true;
    }

    private static String describe(Response<?> response) {
        try {
            return response.raw().request().method() + " "
                    + response.raw().request().url().encodedPath();
        } catch (RuntimeException ex) {
            return "unknown request";
        }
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
        clearAuthProof();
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
