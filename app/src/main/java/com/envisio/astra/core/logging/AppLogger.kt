package com.envisio.astra.core.logging

import android.util.Log
import com.envisio.astra.BuildConfig

object AppLogger {

    private const val PREFIX = "AstraAI_"

    fun d(tag: String, message: String) {
        if (BuildConfig.DEBUG) {
            Log.d(PREFIX + tag, sanitize(message))
        }
    }

    fun i(tag: String, message: String) {
        Log.i(PREFIX + tag, sanitize(message))
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        if (throwable != null) {
            Log.w(PREFIX + tag, sanitize(message), throwable)
        } else {
            Log.w(PREFIX + tag, sanitize(message))
        }
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        if (throwable != null) {
            Log.e(PREFIX + tag, sanitize(message), throwable)
        } else {
            Log.e(PREFIX + tag, sanitize(message))
        }
    }

    private fun sanitize(input: String): String {
        return input
            .replace(Regex("Bearer\\s+[A-Za-z0-9\\-_.]+"), "Bearer [REDACTED_TOKEN]")
            .replace(Regex("nvapi-[A-Za-z0-9\\-_]+"), "[REDACTED_NVAPI_KEY]")
            .replace(Regex("NV_API_KEY_PLACEHOLDER"), "[REDACTED_PLACEHOLDER]")
    }
}
