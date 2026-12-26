package com.partnerfinder.app.utils;

import com.partnerfinder.app.api.ApiService;
import com.partnerfinder.app.models.ActiveUsersResponse;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public final class ActiveUsersHelper {

    public interface Callback1 {
        void onActiveUsers(int count);
    }

    private ActiveUsersHelper() {
    }

    public static void fetch(ApiService api, Callback1 cb) {
        api.getActiveUsers().enqueue(new Callback<ActiveUsersResponse>() {
            @Override
            public void onResponse(Call<ActiveUsersResponse> call, Response<ActiveUsersResponse> response) {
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