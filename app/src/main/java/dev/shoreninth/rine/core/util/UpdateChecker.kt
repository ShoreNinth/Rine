package dev.shoreninth.rine.core.util

import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.util.concurrent.TimeUnit

internal data class RemoteVersion(
    val versionName: String,
    val isNewer: Boolean,
    val notes: String,
    val url: String
)

internal object UpdateChecker {
    private const val REPO = "Eddyxyc/OenTap"
    private const val RELEASES = "https://github.com/$REPO/releases"
    private val stableVersion = Regex("[0-9]+[.][0-9]+[.][0-9]+")
    private val client by lazy {
        OkHttpClient.Builder().followRedirects(false).callTimeout(10, TimeUnit.SECONDS).build()
    }

    suspend fun fetch(currentVersion: String): RemoteVersion? = withContext(Dispatchers.IO) {
        val api = Request.Builder()
            .url("https://api.github.com/repos/$REPO/releases/latest")
            .header("User-Agent", "OenTap/$currentVersion")
            .header("Accept", "application/vnd.github+json")
            .build()
        val remote = lookup(api) { response ->
            if (response.isSuccessful) response.body?.string()?.let { parseRelease(it, currentVersion) }
            else null
        }
        if (remote != null) return@withContext remote

        // 匿名 API 受共享出口限流时，公开页面仍会跳转到最新正式版的标签。
        ensureActive()
        val page = Request.Builder()
            .url("$RELEASES/latest")
            .header("User-Agent", "OenTap/$currentVersion")
            .head()
            .build()
        lookup(page) { response ->
            if (response.isRedirect) parseLatestRedirect(response.header("Location"), currentVersion)
            else null
        }
    }

    private fun lookup(request: Request, parse: (Response) -> RemoteVersion?): RemoteVersion? {
        return try {
            client.newCall(request).execute().use(parse)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("UpdateChecker", "检查更新失败", e)
            null
        }
    }

    internal fun parseRelease(body: String, currentVersion: String): RemoteVersion? {
        val release = JsonParser.parseString(body).asJsonObject
        val tag = release.get("tag_name")?.asString?.trim() ?: return null
        val remote = versionFromTag(tag, currentVersion) ?: return null
        val apk = "$RELEASES/download/$tag/OenTap-${remote.versionName}.apk"
        val hasApk = release.getAsJsonArray("assets")?.any {
            it.asJsonObject.get("browser_download_url")?.asString == apk
        } == true
        val notes = release.get("body")?.takeUnless { it.isJsonNull }?.asString.orEmpty().trim()
        return remote.copy(notes = notes, url = if (hasApk) apk else remote.url)
    }

    internal fun parseLatestRedirect(location: String?, currentVersion: String): RemoteVersion? {
        val prefix = "$RELEASES/tag/"
        if (location == null || !location.startsWith(prefix)) return null
        return versionFromTag(location.removePrefix(prefix), currentVersion)
    }

    private fun versionFromTag(tag: String, currentVersion: String): RemoteVersion? {
        val version = tag.removePrefix("v")
        if (!stableVersion.matches(version) || !stableVersion.matches(currentVersion)) return null

        // GitHub 标签对应 versionName，Android 的 versionCode 单独递增。
        val remote = version.split('.').map { it.toIntOrNull() ?: return null }
        val local = currentVersion.split('.').map { it.toIntOrNull() ?: return null }
        val different = remote.indices.firstOrNull { remote[it] != local[it] }
        val newer = different != null && remote[different] > local[different]

        return RemoteVersion(version, newer, "", "$RELEASES/tag/$tag")
    }
}
