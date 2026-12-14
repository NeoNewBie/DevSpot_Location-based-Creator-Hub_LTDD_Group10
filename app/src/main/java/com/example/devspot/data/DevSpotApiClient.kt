package com.example.devspot.data

import android.os.Build
import com.example.devspot.BuildConfig
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

object DevSpotApiClient {
    private const val LOOPBACK_BASE_URL = "http://127.0.0.1:5080/"
    private const val EMULATOR_HOST_FALLBACK = "10.0.2.2"

    @Volatile
    private var authToken: String? = null

    @Volatile
    private var useEmulatorHostFallback: Boolean = false

    fun setAuthToken(token: String?) {
        authToken = token?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun getAuthToken(): String? = authToken

    val resolvedBaseUrl: String by lazy {
        val configured = BuildConfig.API_BASE_URL.trim()
        if (configured.isNotEmpty()) {
            if (configured.endsWith("/")) configured else "$configured/"
        } else {
            LOOPBACK_BASE_URL
        }
    }

    fun resolveMediaUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("content://", ignoreCase = true) ||
            trimmed.startsWith("file://", ignoreCase = true)
        ) {
            return if (useEmulatorHostFallback && trimmed.startsWith("http://127.0.0.1:", ignoreCase = true)) {
                trimmed.replaceFirst("http://127.0.0.1:", "http://$EMULATOR_HOST_FALLBACK:", ignoreCase = true)
            } else {
                trimmed
            }
        }
        val activeBase = if (useEmulatorHostFallback && resolvedBaseUrl.startsWith("http://127.0.0.1:", ignoreCase = true)) {
            resolvedBaseUrl.replaceFirst("http://127.0.0.1:", "http://$EMULATOR_HOST_FALLBACK:", ignoreCase = true)
        } else {
            resolvedBaseUrl
        }
        return activeBase.trimEnd('/') + "/" + trimmed.trimStart('/')
    }

    private val okHttpClient: OkHttpClient by lazy {
        val hasExplicitConfig = BuildConfig.API_BASE_URL.trim().isNotEmpty()
        val runningOnEmulator = !hasExplicitConfig && isRunningOnEmulator()
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val token = authToken
                val authorizedRequest = if (!token.isNullOrBlank() && original.header("Authorization") == null) {
                    original.newBuilder()
                        .header("Authorization", "Bearer $token")
                        .build()
                } else {
                    original
                }

                if (!runningOnEmulator || authorizedRequest.url.host != "127.0.0.1") {
                    return@addInterceptor chain.proceed(authorizedRequest)
                }

                if (useEmulatorHostFallback) {
                    val emulatorRequest = authorizedRequest.newBuilder()
                        .url(authorizedRequest.url.newBuilder().host(EMULATOR_HOST_FALLBACK).build())
                        .build()
                    return@addInterceptor try {
                        chain.proceed(emulatorRequest)
                    } catch (fallbackError: IOException) {
                        // Retry loopback once if reverse tunnel came up later.
                        try {
                            val response = chain.proceed(authorizedRequest)
                            useEmulatorHostFallback = false
                            response
                        } catch (_: IOException) {
                            throw fallbackError
                        }
                    }
                }

                try {
                    chain.proceed(authorizedRequest)
                } catch (primaryError: IOException) {
                    val fallbackUrl = authorizedRequest.url.newBuilder()
                        .host(EMULATOR_HOST_FALLBACK)
                        .build()
                    val fallbackRequest = authorizedRequest.newBuilder()
                        .url(fallbackUrl)
                        .build()
                    try {
                        val response = chain.proceed(fallbackRequest)
                        useEmulatorHostFallback = true
                        response
                    } catch (_: IOException) {
                        throw primaryError
                    }
                }
            }
            .build()
    }

    val service: DevSpotApi by lazy {
        Retrofit.Builder()
            .baseUrl(resolvedBaseUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(DevSpotApi::class.java)
    }

    private fun isRunningOnEmulator(): Boolean {
        val fingerprint = Build.FINGERPRINT.lowercase()
        val model = Build.MODEL.lowercase()
        val manufacturer = Build.MANUFACTURER.lowercase()
        val brand = Build.BRAND.lowercase()
        val device = Build.DEVICE.lowercase()
        val product = Build.PRODUCT.lowercase()
        return fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            fingerprint.contains("emulator") ||
            model.contains("google_sdk") ||
            model.contains("emulator") ||
            model.contains("android sdk built for x86") ||
            manufacturer.contains("genymotion") ||
            (brand.startsWith("generic") && device.startsWith("generic")) ||
            product.contains("sdk_gphone") ||
            product.contains("emulator") ||
            product.contains("simulator")
    }
}
