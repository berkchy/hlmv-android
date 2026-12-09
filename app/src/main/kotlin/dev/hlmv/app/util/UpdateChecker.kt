package dev.hlmv.app.util

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

data class ReleaseInfo(
    val tagName: String,
    val name: String,
    /** Epoch milliseconds, 0 when GitHub returned no/invalid date. */
    val publishedAtMs: Long,
    val isPrerelease: Boolean,
    val htmlUrl: String,
    val body: String,
    val authorLogin: String,
    val authorAvatarUrl: String,
    val authorHtmlUrl: String,
    val apkName: String?,
    val apkSizeBytes: Long,
    val apkDownloadUrl: String?
)

data class CommitInfo(
    val sha: String,
    val subject: String,
    val authorLogin: String?,
    val authorAvatarUrl: String?,
    val dateMs: Long
)

data class UpdateData(
    val release: ReleaseInfo,
    val releases: List<ReleaseInfo>,
    val commits: List<CommitInfo>
)

/** Fetches release + commit history from the public GitHub API (no auth needed). */
object GitHubUpdates {
    private const val REPO = "berkchy/hlmv-android"
    private const val API_BASE = "https://api.github.com/repos/$REPO"

    /** Blocking call — invoke from a background dispatcher. */
    fun fetch(): UpdateData {
        val releasesJson = JSONArray(getText("$API_BASE/releases?per_page=10"))
        if (releasesJson.length() == 0) throw IllegalStateException("No releases found")
        val releases = (0 until releasesJson.length()).map { parseRelease(releasesJson.getJSONObject(it)) }
        val commitsJson = JSONArray(getText("$API_BASE/commits?per_page=15"))
        val commits = (0 until commitsJson.length()).map { parseCommit(commitsJson.getJSONObject(it)) }
        return UpdateData(releases.first(), releases, commits)
    }

    fun repositoryUrl(): String = "https://github.com/$REPO"
    fun releasesUrl(): String = "${repositoryUrl()}/releases"

    private fun getText(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "HLMV-Android")
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                val code = connection.responseCode
                val hint = if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    " — repository may be private or unavailable"
                } else {
                    ""
                }
                throw IllegalStateException("GitHub API HTTP $code$hint")
            }
            return connection.inputStream.readBytes().toString(Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseRelease(json: JSONObject): ReleaseInfo {
        val author = json.optJSONObject("author")
        var apkName: String? = null
        var apkSize = 0L
        var apkUrl: String? = null
        val assets: JSONArray = json.optJSONArray("assets") ?: JSONArray()
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name")
            if (name.endsWith(".apk", ignoreCase = true)) {
                apkName = name
                apkSize = asset.optLong("size", 0L)
                apkUrl = asset.optString("browser_download_url").ifBlank { null }
                break
            }
        }
        return ReleaseInfo(
            tagName = json.optString("tag_name"),
            name = json.optString("name").ifBlank { json.optString("tag_name") },
            publishedAtMs = parseInstantMs(json.optString("published_at")),
            isPrerelease = json.optBoolean("prerelease", false),
            htmlUrl = json.optString("html_url"),
            body = json.optString("body"),
            authorLogin = author?.optString("login").orEmpty(),
            authorAvatarUrl = author?.optString("avatar_url").orEmpty(),
            authorHtmlUrl = author?.optString("html_url").orEmpty(),
            apkName = apkName,
            apkSizeBytes = apkSize,
            apkDownloadUrl = apkUrl
        )
    }

    private fun parseCommit(json: JSONObject): CommitInfo {
        val commit = json.optJSONObject("commit")
        val commitAuthor = commit?.optJSONObject("author")
        val githubAuthor = json.optJSONObject("author")
        val message = commit?.optString("message").orEmpty()
        return CommitInfo(
            sha = json.optString("sha").take(7),
            subject = message.lineSequence().firstOrNull().orEmpty(),
            authorLogin = githubAuthor?.optString("login")?.ifBlank { null }
                ?: commitAuthor?.optString("name")?.ifBlank { null },
            authorAvatarUrl = githubAuthor?.optString("avatar_url")?.ifBlank { null },
            dateMs = parseInstantMs(commitAuthor?.optString("date").orEmpty())
        )
    }

    private fun parseInstantMs(value: String): Long =
        runCatching { if (value.isBlank()) 0L else Instant.parse(value).toEpochMilli() }
            .getOrDefault(0L)
}
