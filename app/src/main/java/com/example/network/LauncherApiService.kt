package com.example.network

import com.example.core.LauncherConfig
import com.example.core.SecurityUtils
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

interface LauncherApiService {
    @GET("api/v1/server/status")
    suspend fun getServerStatus(): ServerStatusResponse

    @GET("api/v1/manifest")
    suspend fun getUpdateManifest(): UpdateManifestResponse

    @GET("api/v1/news")
    suspend fun getNews(): List<NewsItemDto>

    @GET("api/v1/branding")
    suspend fun getBranding(): BrandingConfigDto

    @GET("api/v1/versions")
    suspend fun getVersionHistory(): List<VersionHistoryDto>

    @POST("api/v1/telemetry/download")
    suspend fun reportDownloadTelemetry(@Body request: TelemetryEventRequest)
}

object LauncherNetworkClient {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun createOkHttpClient(): OkHttpClient {
        val logger = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .connectTimeout(LauncherConfig.HTTP_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(LauncherConfig.HTTP_READ_TIMEOUT_SEC, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(logger)
            .build()
    }

    fun createService(rawBaseUrl: String, client: OkHttpClient = createOkHttpClient()): LauncherApiService? {
        val safeBase = SecurityUtils.normalizeApiBaseUrl(rawBaseUrl) ?: return null
        return Retrofit.Builder()
            .baseUrl(safeBase)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(LauncherApiService::class.java)
    }
}
