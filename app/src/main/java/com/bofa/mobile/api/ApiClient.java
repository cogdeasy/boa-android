package com.bofa.mobile.api;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.bofa.mobile.BuildConfig;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/** Process-wide Retrofit clients for core-banking and the payments hub. */
public final class ApiClient {

    private static ApiClient instance;

    private final OkHttpClient httpClient;
    private final Gson gson;
    private final CoreBankingService coreBanking;
    private final PaymentsService payments;

    private ApiClient(Context context) {
        gson = new GsonBuilder().create();

        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .addInterceptor(new AuthInterceptor());

        BackendInterceptors.install(builder, context);
        httpClient = builder.build();

        coreBanking = new Retrofit.Builder()
                .baseUrl(BuildConfig.CORE_BANKING_BASE_URL)
                .client(httpClient)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()
                .create(CoreBankingService.class);

        payments = new Retrofit.Builder()
                .baseUrl(BuildConfig.PAYMENTS_BASE_URL)
                .client(httpClient)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()
                .create(PaymentsService.class);
    }

    public static synchronized void init(Context context) {
        if (instance == null) {
            instance = new ApiClient(context.getApplicationContext());
        }
    }

    public static ApiClient get() {
        if (instance == null) {
            throw new IllegalStateException("ApiClient.init() has not been called");
        }
        return instance;
    }

    public static CoreBankingService coreBanking() {
        return get().coreBanking;
    }

    public static PaymentsService payments() {
        return get().payments;
    }

    OkHttpClient httpClient() {
        return httpClient;
    }

    public Gson gson() {
        return gson;
    }
}
