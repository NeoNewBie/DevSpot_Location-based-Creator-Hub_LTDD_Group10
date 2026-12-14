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

    val resolvedBaseUrl: String by lazy {
        val configured = BuildConfig.API_BASE_URL.trim()
        if (configured.isNotEmpty()) {
            if (configured.endsWith("/")) configured else "$configured/"
        } else {
            LOOPBACK_BASE_URL
        }
    }

    private val okHttpClient: OkHttpClient by lazy {
        val hasExplicitConfig = BuildConfig.API_BASE_URL.trim().isNotEmpty()
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .apply {
                if (!hasExplicitConfig && isRunningOnEmulator()) {
                    addInterceptor { chain ->
                        val request = chain.request()
                        try {
                            chain.proceed(request)
                        } catch (primaryError: IOException) {
                            if (request.url.host != "127.0.0.1") {
                                throw primaryError
                            }
                            val fallbackUrl = request.url.newBuilder()
                                .host(EMULATOR_HOST_FALLBACK)
                                .build()
                            val fallbackRequest = request.newBuilder()
                                .url(fallbackUrl)
                                .build()
                            try {
                                chain.proceed(fallbackRequest)
                            } catch (_: IOException) {
                                throw primaryError
                            }
                        }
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
