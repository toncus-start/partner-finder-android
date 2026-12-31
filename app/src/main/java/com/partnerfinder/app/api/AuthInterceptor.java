package com.partnerfinder.app.api;

import android.content.Context;

import androidx.annotation.NonNull;

import com.partnerfinder.app.utils.AuthHelper;
import com.partnerfinder.app.utils.SessionManager;

import java.io.IOException;

import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Attaches the persisted bearer token to every outgoing request.
 *
 * <p>The token lives in {@link SessionManager} (SharedPreferences) and is read
 * here on the OkHttp worker thread, so <b>no</b> endpoint can accidentally be
 * called without credentials — including future ones that forget the
 * {@code @Header("Authorization")} parameter, and the otherwise public
 * {@code GET /api/stats/active-users}.
 *
 * <p>The header is always taken from the current session, overwriting whatever
 * a call site passed in: that removes a whole class of bugs where a stale
 * token captured in a callback survived a re-login. When there is no session
 * the request is left untouched, so callers that pass a header explicitly (the
 * logout call, which reads the token just before clearing it) still work.
 */
public final class AuthInterceptor implements Interceptor {

    private final SessionManager session;

    public AuthInterceptor(@NonNull Context context) {
        this.session = new SessionManager(context);
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request request = chain.request();
        String bearer = session.getAuthHeader();
        if (bearer == null) {
            return chain.proceed(request);
        }
        request = request.newBuilder()
                .header("Authorization", bearer)
                .build();

        Response response = chain.proceed(request);
        if (response.isSuccessful() && requiresAuth(request)) {
            // The backend just accepted this exact token on a protected
            // endpoint. AuthHelper uses this as proof that a later 401 on some
            // other endpoint cannot mean "your session expired" (see
            // AuthHelper.handleSessionExpired).
            AuthHelper.noteAuthenticatedSuccess(bearer);
        }
        return response;
    }

    /**
     * Endpoints the backend serves to anyone ({@code permitAll}) answer 200
     * even with an expired token, so a success there is <b>not</b> evidence
     * that the session is alive.
     */
    private static boolean requiresAuth(Request request) {
        String path = request.url().encodedPath();
        return !path.startsWith("/api/stats/") && !path.startsWith("/api/health");
    }
}
