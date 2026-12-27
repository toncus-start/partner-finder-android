package com.partnerfinder.app.utils;

import com.partnerfinder.app.api.ApiService;
import com.partnerfinder.app.models.ActiveUsersResponse;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * GET /api/stats/active-users — the "● N active users" line.
 *
 * <p>Everything is best-effort: this is decoration, so network errors are
 * ignored. A 401 is surfaced to the caller (when it supplies a handler)
 * because it means the bearer token died, which is what used to leave the app
 * on a screen that silently stopped loading anything.
 */
public final class ActiveUsersHelper {

    public interface Callback1 {
        void onActiveUsers(int count);
    }

    private ActiveUsersHelper() {
    }

    public static void fetch(ApiService api, Callback1 cb) {
        fetch(api, cb, null);
    }

    public static void fetch(ApiService api, Callback1 cb, Runnable onUnauthorized) {
        if (api == null || cb == null) return;

        api.getActiveUsers().enqueue(new Callback<ActiveUsersResponse>() {
            @Override
            public void onResponse(Call<ActiveUsersResponse> call,
                                   Response<ActiveUsersResponse> response) {
                if (response.code() == 401) {
                    if (onUnauthorized != null) onUnauthorized.run();
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    cb.onActiveUsers(response.body().getCount());
                }
            }

            @Override
            public void onFailure(Call<ActiveUsersResponse> call, Throwable t) {
            }
        });
    }
}
