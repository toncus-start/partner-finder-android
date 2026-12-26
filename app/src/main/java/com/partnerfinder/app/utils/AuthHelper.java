package com.partnerfinder.app.utils;

import android.content.Context;
import android.content.Intent;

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
 */
public final class AuthHelper {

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
}
