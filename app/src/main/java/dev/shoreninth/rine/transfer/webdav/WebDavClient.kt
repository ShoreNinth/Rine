package dev.shoreninth.rine.transfer.webdav

import android.util.Xml
import dev.shoreninth.rine.transfer.backup.LocalBackupStore
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

/** 云端备份文件条目。 */
data class WebDavItem(
    val name: String,
    val href: String,
    val size: Long,
    val time: Long,
    val directory: Boolean
)

/**
 * 极简 WebDAV 客户端（Basic Auth）：PUT / GET / PROPFIND / MKCOL / DELETE。
 *
 * **传输安全**：使用 OkHttp 默认配置 —— 标准 TLS 证书链校验 + 主机名校验，
 * 没有任何 TrustManager / HostnameVerifier 覆盖（原版曾用 TrustAll，此处刻意不复刻）。
 * 服务端必须是可信的 HTTPS；`http://` 仅支持局域网自建场景，并在设置页二次确认。
 */
class WebDavClient(private val config: WebDavConfig) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private val authorization: String = Credentials.basic(config.username, config.password)

    // ---------------- 基础请求 ----------------

    private fun newRequest(url: String, method: String, body: RequestBody? = null, depth: String? = null): Request {
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", authorization)
            .header("Accept-Charset", "utf-8")
        if (depth != null) builder.header("Depth", depth)
        builder.method(method, body)
        return builder.build()
    }

    private fun execute(request: Request): Response {
        val response = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            throw IllegalStateException("网络请求失败：" + (e.message ?: "连接异常"), e)
        }
        if (response.isSuccessful) return response
        val code = response.code
        response.close()
        throw IllegalStateException(messageOf(code))
    }

    private fun messageOf(code: Int): String = when (code) {
        401 -> "认证失败：请检查账号与应用密码（坚果云需使用应用密码）"
        403 -> "没有访问权限（403）"
        404 -> "服务器地址或目录不存在（404）"
        405 -> "服务器不支持该操作（405）"
        507 -> "云端空间不足（507）"
        else -> "服务器返回错误：" + code
    }

    // ---------------- 目录 ----------------

    /** 验证连接：对备份目录做 PROPFIND，不存在则尝试 MKCOL 创建。 */
    fun testConnection() {
        val url = config.baseUrl()
        val depthZero = execute(newRequest(url, "PROPFIND", propfindBody(), "0"))
        depthZero.use { }
    }

    /** 逐级创建备份目录（/a/b/c -> MKCOL a, a/b, a/b/c）。 */
    fun ensureDirectory() {
        val root = config.normalizedUrl()
        val segments = config.path.trim('/').split('/').filter { it.isNotEmpty() }
        var current = root + "/"
        segments.forEach { segment ->
            current = current + segment + "/"
            try {
                execute(newRequest(current, "MKCOL")).use { }
            } catch (e: Exception) {
                // 405 = 已存在；403 = 父目录不存在等，交给后续请求判定
            }
        }
    }

    /** 目录下的文件列表（PROPFIND Depth: 1；具体哪些是备份由调用方按扩展名过滤）。 */
    fun list(): List<WebDavItem> {
        val response = execute(newRequest(config.baseUrl(), "PROPFIND", propfindBody(), "1"))
        val items = ArrayList<WebDavItem>()
        response.use { res ->
            val xml = res.body?.string() ?: ""
            parseList(xml, items)
        }
        return items
    }

    // ---------------- 文件 ----------------

    fun put(bytes: ByteArray, name: String) {
        val body = bytes.toRequestBody(contentType(name))
        execute(newRequest(config.fileUrl(name), "PUT", body)).use { }
    }

    fun get(name: String): ByteArray {
        val response = execute(newRequest(config.fileUrl(name), "GET"))
        return response.use { it.body?.bytes() ?: ByteArray(0) }
    }

    fun delete(name: String) {
        execute(newRequest(config.fileUrl(name), "DELETE")).use { }
    }

    private fun contentType(name: String) = when {
        name.endsWith(LocalBackupStore.EXT, ignoreCase = true) -> "application/zip".toMediaType()
        name.endsWith(".json") -> "application/json".toMediaType()
        name.endsWith(".xls") -> "application/vnd.ms-excel".toMediaType()
        else -> "application/octet-stream".toMediaType()
    }

    private fun propfindBody(): RequestBody {
        val xml = "<?xml version=\"1.0\" encoding=\"utf-8\" ?>" +
            "<d:propfind xmlns:d=\"DAV:\"><d:prop>" +
            "<d:resourcetype/><d:getcontentlength/><d:getlastmodified/>" +
            "</d:prop></d:propfind>"
        return xml.toRequestBody("application/xml; charset=utf-8".toMediaType())
    }

    // ---------------- 解析 ----------------

    private fun parseList(xml: String, out: MutableList<WebDavItem>) {
        if (xml.isBlank()) return
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(java.io.StringReader(xml))
        var event = parser.eventType
        var inResponse = false
        var href = ""
        var length = 0L
        var modified = 0L
        var isDirectory = false
        var text = StringBuilder()

        while (event != XmlPullParser.END_DOCUMENT) {
            val name = (parser.name ?: "").substringAfter(':')
            when (event) {
                XmlPullParser.START_TAG -> when (name) {
                    "response" -> {
                        inResponse = true
                        href = ""
                        length = 0L
                        modified = 0L
                        isDirectory = false
                    }
                    "href", "getcontentlength", "getlastmodified", "collection" -> text = StringBuilder()
                }
                XmlPullParser.TEXT -> text.append(parser.text ?: "")
                XmlPullParser.END_TAG -> when (name) {
                    "href" -> href = text.toString().trim()
                    "getcontentlength" -> length = text.toString().trim().toLongOrNull() ?: 0L
                    "getlastmodified" -> modified = parseHttpDate(text.toString().trim())
                    "collection" -> isDirectory = true
                    "response" -> {
                        if (inResponse && href.isNotEmpty()) {
                            val decoded = android.net.Uri.decode(href)
                            val fileName = decoded.trimEnd('/').substringAfterLast('/')
                            val isSelf = decoded.trimEnd('/') == android.net.Uri.decode(config.baseUrl()).trimEnd('/')
                            if (!isSelf && fileName.isNotEmpty()) {
                                out.add(
                                    WebDavItem(
                                        name = fileName,
                                        href = href,
                                        size = length,
                                        time = modified,
                                        directory = isDirectory
                                    )
                                )
                            }
                        }
                        inResponse = false
                    }
                }
            }
            event = parser.next()
        }
    }

    private fun parseHttpDate(value: String): Long {
        if (value.isEmpty()) return 0L
        val patterns = listOf("EEE, dd MMM yyyy HH:mm:ss zzz", "yyyy-MM-dd'T'HH:mm:ss'Z'")
        patterns.forEach { pattern ->
            try {
                val format = SimpleDateFormat(pattern, Locale.US)
                val date = format.parse(value)
                if (date != null) return date.time
            } catch (ignored: Exception) {
                // 下一个格式
            }
        }
        return 0L
    }
}
