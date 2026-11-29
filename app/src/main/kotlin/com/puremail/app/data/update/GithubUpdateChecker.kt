package com.puremail.app.data.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * PureMail GitHub 开源仓库绑定常量（用于「关于」页跳转与「检查更新」Releases API）。
 */
object PureMailGithubConfig {
    const val OWNER = "Itpalyer"
    const val REPO = "PureMail"
    const val REPO_URL = "https://github.com/$OWNER/$REPO"
    const val RELEASES_URL = "$REPO_URL/releases"
    const val ISSUES_URL = "$REPO_URL/issues"
    const val LATEST_RELEASE_API = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"
}

sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class UpdateAvailable(
        val latestVersion: String,
        val releaseNotes: String,
        val downloadUrl: String,
        val releasePageUrl: String,
    ) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

@Serializable
private data class GithubReleaseResponse(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GithubReleaseAsset> = emptyList(),
)

@Serializable
private data class GithubReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = "",
)

/**
 * 基于 GitHub Releases REST API 的在线版本更新检查器。
 */
@Singleton
class GithubUpdateChecker @Inject constructor() {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkLatestRelease(currentVersionName: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(PureMailGithubConfig.LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "PureMail-Android/$currentVersionName")
            }
            val code = connection.responseCode
            if (code == 404) {
                return@withContext UpdateCheckResult.UpToDate(currentVersionName)
            }
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }.orEmpty()
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("GitHub API ($code)")
            }
            val release = json.decodeFromString(GithubReleaseResponse.serializer(), body)
            val latestTag = release.tagName.trim().removePrefix("v").removePrefix("V")
            val currentClean = currentVersionName.trim().removePrefix("v").removePrefix("V")
            if (latestTag.isNotEmpty() && isNewerVersion(latestTag, currentClean)) {
                val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                UpdateCheckResult.UpdateAvailable(
                    latestVersion = "v$latestTag",
                    releaseNotes = release.body.trim().ifBlank { release.name.ifBlank { "发现新版本 v$latestTag" } },
                    downloadUrl = apkAsset?.downloadUrl ?: release.htmlUrl.ifBlank { PureMailGithubConfig.RELEASES_URL },
                    releasePageUrl = release.htmlUrl.ifBlank { PureMailGithubConfig.RELEASES_URL },
                )
            } else {
                UpdateCheckResult.UpToDate(currentVersionName)
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error(err.message ?: "网络连接失败")
        }
    }

    companion object {
        internal fun isNewerVersion(remote: String, local: String): Boolean {
            val rParts = remote.split(".", "-", "_").mapNotNull { it.toIntOrNull() }
            val lParts = local.split(".", "-", "_").mapNotNull { it.toIntOrNull() }
            val maxLen = maxOf(rParts.size, lParts.size)
            for (i in 0 until maxLen) {
                val rv = rParts.getOrElse(i) { 0 }
                val lv = lParts.getOrElse(i) { 0 }
                if (rv != lv) return rv > lv
            }
            return false
        }
    }
}
