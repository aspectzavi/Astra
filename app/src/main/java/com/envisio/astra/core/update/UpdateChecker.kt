package com.envisio.astra.core.update

import com.envisio.astra.core.network.KtorClientFactory
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.serialization.Serializable

@Serializable
data class AstraUpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String = "",
    val mandatory: Boolean = false
)

class UpdateChecker(private val httpClient: HttpClient) {
    suspend fun check(): AstraUpdateManifest? = runCatching {
        httpClient.get(MANIFEST_URL).body<AstraUpdateManifest>()
    }.getOrNull()

    companion object {
        const val MANIFEST_URL = "https://envisio.co.ke/astra/update.json"
    }
}
