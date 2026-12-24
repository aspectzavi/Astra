package com.envisio.astra.auth

import com.envisio.astra.BuildConfig
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.createSupabaseClient

object SupabaseClientProvider {
    val isConfigured: Boolean
        get() = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_KEY.isNotBlank()

    val client by lazy {
        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_KEY
        ) {
            install(Auth) {
                scheme = "astra"
                host = "auth"
                flowType = FlowType.PKCE
                // Keep the real Supabase session, not only the local cached
                // email, so AI and payment requests still have a token after
                // the app is restarted or resumed.
                autoLoadFromStorage = true
                autoSaveToStorage = true
                alwaysAutoRefresh = true
                enableLifecycleCallbacks = true
            }
        }
    }

    /** Wait for Supabase storage restoration and refresh once when necessary. */
    suspend fun accessTokenOrNull(): String? {
        val auth = client.auth
        auth.awaitInitialization()
        return auth.currentAccessTokenOrNull() ?: runCatching {
            auth.refreshCurrentSession()
            auth.currentAccessTokenOrNull()
        }.getOrNull()
    }
}
