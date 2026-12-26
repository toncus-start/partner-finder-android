package com.partnerfinder.app.api;

import com.partnerfinder.app.models.ActiveUsersResponse;
import com.partnerfinder.app.models.LoginRequest;
import com.partnerfinder.app.models.LoginResponse;
import com.partnerfinder.app.models.PageResponse;
import com.partnerfinder.app.models.Partner;
import com.partnerfinder.app.models.SaveHistoryRequest;
import com.partnerfinder.app.models.SearchHistory;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface ApiService {

    @POST("api/auth/login")
    Call<LoginResponse> login(@Body LoginRequest request);

    /** Revokes the bearer token server-side (added in the latest backend). */
    @POST("api/auth/logout")
    Call<LoginResponse> logout(@Header("Authorization") String bearerToken);

    /**
     * Advanced search — every parameter is optional on the backend; null
     * values are simply omitted by Retrofit. With no filters at all the
     * backend returns the full directory, paginated.
     *
     * New in the latest backend: {@code minAge}/{@code maxAge} (inclusive
     * age range) and {@code interests} (comma-separated keywords, ANY match).
     */
    @GET("api/partners/search")
    Call<PageResponse<Partner>> searchPartners(
            @Query("name") String name,
            @Query("mode") String mode,
            @Query("searchBy") String searchBy,
            @Query("gender") String gender,
            @Query("country") String country,
            @Query("state") String state,
            @Query("minAge") Integer minAge,
            @Query("maxAge") Integer maxAge,
            @Query("interests") String interests,
            @Query("page") int page,
            @Query("size") int size,
            @Header("Authorization") String bearerToken);

    @GET("api/partners/countries")
    Call<List<String>> getCountries(@Header("Authorization") String bearerToken);

    @GET("api/partners/states")
    Call<List<String>> getStates(@Query("country") String country,
                                 @Header("Authorization") String bearerToken);

    /** Distinct ages present in the table — bounds the age-range slider. */
    @GET("api/partners/ages")
    Call<List<Integer>> getAges(@Header("Authorization") String bearerToken);

    /** Distinct interest tags present in the table — builds the filter chips. */
    @GET("api/partners/interests")
    Call<List<String>> getInterests(@Header("Authorization") String bearerToken);

    @POST("api/history")
    Call<SearchHistory> saveHistory(@Body SaveHistoryRequest request,
                                    @Header("Authorization") String bearerToken);

    @GET("api/history")
    Call<List<SearchHistory>> getHistory(@Header("Authorization") String bearerToken);

    @DELETE("api/history")
    Call<Void> clearHistory(@Header("Authorization") String bearerToken);

    @DELETE("api/history/{id}")
    Call<Void> deleteHistory(@Path("id") long id,
                             @Header("Authorization") String bearerToken);

    @GET("api/favourites")
    Call<List<Partner>> getFavourites(@Header("Authorization") String bearerToken);

    @GET("api/favourites/ids")
    Call<List<Integer>> getFavouriteIds(@Header("Authorization") String bearerToken);

    @POST("api/favourites/{privateNo}")
    Call<Void> addFavourite(@Path("privateNo") int privateNo,
                            @Header("Authorization") String bearerToken);

    @DELETE("api/favourites/{privateNo}")
    Call<Void> removeFavourite(@Path("privateNo") int privateNo,
                               @Header("Authorization") String bearerToken);

    @GET("api/stats/active-users")
    Call<ActiveUsersResponse> getActiveUsers();
}