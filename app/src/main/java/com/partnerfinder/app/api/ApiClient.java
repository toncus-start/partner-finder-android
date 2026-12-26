package com.partnerfinder.app.api;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Single place to configure the backend URL.
 *
 *  PROD      -> your Render deployment (https, works everywhere)
 *  EMULATOR  -> the Android emulator's alias for YOUR computer's localhost,
 *               use it while running the Spring Boot backend locally
 *  DEVICE    -> your PC's LAN IP (phone and PC on the same Wi-Fi),
 *               e.g. "http://192.168.1.20:8080/" - also add that IP to
 *               res/xml/network_security_config.xml
 */
public final class ApiClient {

    //public static final String BASE_URL_PROD = "https://partner-finder-backend.onrender.com/";
    public static final String BASE_URL_PROD = "https://partner-finder-backend-latest.onrender.com/";
    public static final String BASE_URL_EMULATOR = "http://10.0.2.2:8080/";

    /** <-- SWITCH THIS ONE LINE to change where the app points. */
    private static final String BASE_URL = BASE_URL_PROD;

    private static Retrofit retrofit;

    private ApiClient() {
        // no instances
    }

    public static synchronized ApiService getApiService() {
        if (retrofit == null) {
            HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
            logging.setLevel(HttpLoggingInterceptor.Level.BODY);

            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(logging)
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(120, TimeUnit.SECONDS)   // generous: Render free tier cold starts are slow
                    .writeTimeout(60, TimeUnit.SECONDS)
                    .build();

            retrofit = new Retrofit.Builder()
                    .baseUrl(BASE_URL)                    // must end with '/'
                    .client(client)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();
        }
        return retrofit.create(ApiService.class);
    }
}
