package com.envisio.astra.core.update

import com.envisio.astra.core.network.KtorClientFactory
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.serialization.Serializable

@Serializable
data class AstraRelease(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String = "",
    val mandatory: Boolean = false,
    val publishedAt: String = "",
    val sha256: String = ""
)

@Serializable
data class AstraUpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String = "",
    val mandatory: Boolean = false,
    val minSupportedVersionCode: Int = 0,
    val releasePageUrl: String = "",
    val releases: List<AstraRelease> = emptyList()
) {
    fun latestRelease(): AstraRelease = releases.firstOrNull { it.versionCode == versionCode }
        ?: AstraRelease(versionCode, versionName, apkUrl, notes, mandatory)
}

class UpdateChecker(private val httpClient: HttpClient) {
    suspend fun check(): AstraUpdateManifest? = runCatching {
        httpClient.get("$MANIFEST_URL?ts=${System.currentTimeMillis()}").body<AstraUpdateManifest>()
    }.getOrNull()

    fun requiresUpdate(manifest: AstraUpdateManifest, currentVersionCode: Int): Boolean =
        manifest.versionCode > currentVersionCode ||
            (manifest.minSupportedVersionCode > 0 && currentVersionCode < manifest.minSupportedVersionCode)

    companion object {
        const val MANIFEST_URL = "https://raw.githubusercontent.com/aspectzavi/Astra/main/website/astra/update.json"
    }
}
