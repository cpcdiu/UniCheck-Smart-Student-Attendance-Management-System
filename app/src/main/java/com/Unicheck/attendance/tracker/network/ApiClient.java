// ===============================
// FILE: ApiClient.java
// PURPOSE: Singleton Retrofit clients for Supabase — one for data (PostgREST,
//          requires the logged-in user's own access token so RLS can see
//          auth.uid()), one for Auth (GoTrue, used only during login/signup
//          before any user token exists).
//
// KEY HANDLING: SUPABASE_URL / SUPABASE_ANON_KEY come from BuildConfig
// (populated from local.properties at build time — see app/build.gradle),
// not hardcoded in this file. The anon key is STILL present in the compiled
// APK either way — there is no way to fully hide a key that must ship
// inside a client app calling a public REST API directly. That is expected
// and fine: real protection comes from Postgres Row Level Security (see
// supabase/001_schema.sql), which enforces access per-request based on the
// caller's verified identity, not from this key being secret. BuildConfig
// only prevents the key from sitting in version-controlled source, which is
// still worth doing to avoid accidental exposure via git history/public repos.
// ===============================
package com.Unicheck.attendance.tracker.network;

import android.content.Context;

import com.Unicheck.attendance.tracker.BuildConfig;
import com.Unicheck.attendance.tracker.auth.SupabaseAuthApi;
import com.Unicheck.attendance.tracker.utils.SessionManager;

import java.util.concurrent.TimeUnit;

import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class ApiClient {

    // FIX (2026-07-15): these were previously hardcoded to " " and "" —
    // blank placeholder literals that silently shadowed BuildConfig and
    // broke EVERY network call in the app (login, register, forgot
    // password, class/student/attendance sync — all of it), regardless of
    // what was correctly configured in local.properties. Retrofit's
    // .baseUrl(" ") throws IllegalArgumentException the first time any
    // network client is touched. Now correctly pulled from BuildConfig,
    // which app/build.gradle populates from local.properties at build time
    // — see the comment on this class and README.md "Configuration" section.
    public static final String SUPABASE_URL       = (BuildConfig.SUPABASE_URL != null
            && !BuildConfig.SUPABASE_URL.trim().isEmpty()
            && !BuildConfig.SUPABASE_URL.endsWith("/"))
            ? BuildConfig.SUPABASE_URL + "/"
            : BuildConfig.SUPABASE_URL;
    public static final String SUPABASE_ANON_KEY  = BuildConfig.SUPABASE_ANON_KEY;

    private static Retrofit dataRetrofit;
    private static Retrofit authRetrofit;

    /**
     * Fails fast and clearly if local.properties wasn't filled in (fresh
     * clone, empty SUPABASE_URL/SUPABASE_ANON_KEY) instead of letting
     * Retrofit throw an opaque "baseUrl must be a valid URL" the first time
     * any screen touches the network — see README.md "Configuration" for
     * where these values come from.
     */
    private static void checkConfigured() {
        android.util.Log.d("UniCheck", "Connecting to: " + SUPABASE_URL);
        if (SUPABASE_URL == null || SUPABASE_URL.trim().isEmpty()
                || SUPABASE_ANON_KEY == null || SUPABASE_ANON_KEY.trim().isEmpty()) {
            throw new IllegalStateException(
                "UniCheck is not configured: SUPABASE_URL / SUPABASE_ANON_KEY are blank. " +
                "Add them to local.properties (see README.md \u2192 Setup \u2192 Configure Supabase) " +
                "and rebuild — Android Studio does not hot-reload local.properties changes.");
        }
    }

    /**
     * Retrofit client for PostgREST data endpoints (classes/students/
     * attendance/profiles). Every request automatically carries:
     *   - apikey: the anon key (identifies the PROJECT, always required)
     *   - Authorization: Bearer <the current user's access token>
     * The second one is what lets Postgres resolve auth.uid() and therefore
     * what makes Row Level Security actually work per-user. It is attached
     * via an interceptor (not a static string) because the token changes
     * over the session's lifetime (login, silent refresh, logout) and every
     * call site must always use whatever is current — never a stale copy.
     */
    public static Retrofit getDataClient(Context context) {
        if (dataRetrofit == null) {
            checkConfigured();
            SessionManager session = new SessionManager(context.getApplicationContext());

            Interceptor authHeaderInterceptor = chain -> {
                Request original = chain.request();
                Request withHeaders = original.newBuilder()
                        .header("apikey", SUPABASE_ANON_KEY)
                        .header("Authorization", "Bearer " + session.getAccessToken())
                        .build();
                return chain.proceed(withHeaders);
            };

            OkHttpClient.Builder builder = new OkHttpClient.Builder()
                    .addInterceptor(authHeaderInterceptor)
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .writeTimeout(30, TimeUnit.SECONDS);

            attachLoggingIfDebug(builder);

            dataRetrofit = new Retrofit.Builder()
                    .baseUrl(SUPABASE_URL)
                    .client(builder.build())
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();
        }
        return dataRetrofit;
    }

    /**
     * Retrofit client for GoTrue auth endpoints (signup/login/refresh/
     * logout). These are called BEFORE a user session exists, so only the
     * anon apikey header is needed — never a user bearer token, since there
     * isn't one yet. Kept as a fully separate client/interceptor from
     * getDataClient() so there's no risk of accidentally attaching a stale
     * or empty user token to an auth call.
     */
    public static Retrofit getAuthClient() {
        if (authRetrofit == null) {
            checkConfigured();
            Interceptor apiKeyInterceptor = chain -> {
                Request original = chain.request();
                Request withHeaders = original.newBuilder()
                        .header("apikey", SUPABASE_ANON_KEY)
                        .build();
                return chain.proceed(withHeaders);
            };

            OkHttpClient.Builder builder = new OkHttpClient.Builder()
                    .addInterceptor(apiKeyInterceptor)
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .writeTimeout(30, TimeUnit.SECONDS);

            attachLoggingIfDebug(builder);

            authRetrofit = new Retrofit.Builder()
                    .baseUrl(SUPABASE_URL)
                    .client(builder.build())
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();
        }
        return authRetrofit;
    }

    /**
     * SECURITY: full request/response body logging (HttpLoggingInterceptor.
     * Level.BODY) must NEVER be active in a release build. It would print
     * every request/response body — including email addresses and, for
     * auth calls, the password field itself — to Logcat, which is readable
     * via `adb logcat` on a debuggable device and can be captured by other
     * apps or crash-reporting tools. BuildConfig.DEBUG is false in every
     * release build produced by Gradle, so this branch compiles out of
     * shipped builds entirely rather than merely being "usually off."
     */
    private static void attachLoggingIfDebug(OkHttpClient.Builder builder) {
        if (BuildConfig.DEBUG) {
            HttpLoggingInterceptor log = new HttpLoggingInterceptor();
            log.setLevel(HttpLoggingInterceptor.Level.BODY);
            builder.addInterceptor(log);
        }
    }

    public static SupabaseApi getApi(Context context) {
        return getDataClient(context).create(SupabaseApi.class);
    }

    public static SupabaseAuthApi getAuthApi() {
        return getAuthClient().create(SupabaseAuthApi.class);
    }
}
