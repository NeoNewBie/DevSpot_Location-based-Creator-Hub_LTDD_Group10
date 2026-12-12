package com.example.devspot.data

import android.os.Build
import com.example.devspot.BuildConfig
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object DevSpotApiClient {
    private const val EMULATOR_DEFAULT_BASE_URL = "http://10.0.2.2:5080/"
    private const val DEVICE_DEFAULT_BASE_URL = "http://127.0.0.1:5080/"

    val resolvedBaseUrl: String by lazy {
        val configured = BuildConfig.API_BASE_URL.trim()
        if (configured.isNotEmpty()) {
            if (configured.endsWith("/")) configured else "$configured/"
        } else if (isRunningOnEmulator()) {
            EMULATOR_DEFAULT_BASE_URL
        } else {
            DEVICE_DEFAULT_BASE_URL
        }
    }

    val service: DevSpotApi by lazy {
        Retrofit.Builder()
            .baseUrl(resolvedBaseUrl)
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
