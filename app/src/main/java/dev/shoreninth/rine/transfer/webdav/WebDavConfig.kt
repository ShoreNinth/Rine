package dev.shoreninth.rine.transfer.webdav

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri

/**
 * WebDAV（坚果云 / 群晖 / Nextcloud …）配置。
 *
 * 安全要求（原版这里是明文 + TrustAll 的旧实现，本工程按规范重写）：
 * 1. **凭据存储**：优先 [androidx.security.crypto.EncryptedSharedPreferences]（AES256_SIV/GCM + Android Keystore）；
 *    若设备/依赖不可用，退回普通 SharedPreferences，但密码用 [CryptoUtils] 的 AES/GCM 加密后再落盘。
 * 2. **传输安全**：见 [WebDavClient] —— 标准 OkHttpClient，不禁用任何证书校验，不覆盖 HostnameVerifier。
 * 3. 默认要求 HTTPS；`http://` 仅用于局域网自建服务，保存时由设置页显式二次确认。
 */
data class WebDavConfig(
    val url: String = "",
    val username: String = "",
    val password: String = "",
    /** 远端目录（相对服务器根），默认 `/一点记备份`（与原生版 g4/j.java:100 一致）。 */
    val path: String = DEFAULT_PATH
) {

    val isConfigured: Boolean
        get() = url.isNotBlank() && username.isNotBlank() && password.isNotBlank()

    val isHttps: Boolean
        get() = normalizedUrl().startsWith("https://", true)

    /** 去掉末尾斜杠与多余空白。 */
    fun normalizedUrl(): String = url.trim().trimEnd('/')

    /** 目录地址（以 / 结尾）。 */
    fun baseUrl(): String {
        val root = normalizedUrl()
        val dir = path.trim().trim('/')
        return if (dir.isEmpty()) {
            if (root.endsWith("/")) root else root + "/"
        } else {
            root + "/" + dir + "/"
        }
    }

    /** 某个远端文件的完整 URL（文件名做 URL 编码）。 */
    fun fileUrl(name: String): String = baseUrl() + Uri.encode(name)

    /** 目录格式校验：只允许相对服务器根目录的路径，不允许查询串/锚点。 */
    fun hasValidPath(): Boolean {
        val value = path.trim()
        return !value.contains('?') && !value.contains('#') && !value.contains("://")
    }

    /** 判断地址是否可用（必须是 http/https）。 */
    fun hasValidScheme(): Boolean {
        val value = normalizedUrl()
        return value.startsWith("http://", true) || value.startsWith("https://", true)
    }

    companion object {
        const val DEFAULT_PATH = "/一点记备份"
        const val DEFAULT_JGY_URL = "https://dav.jianguoyun.com/dav/"

        /** 规范化远端目录：空值使用默认目录，其余保证以 / 开头、不以 / 结尾（根目录为 /）。 */
        fun normalizePath(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return DEFAULT_PATH
            val core = trimmed.trim('/')
            return if (core.isEmpty()) "/" else "/$core"
        }

        fun load(context: Context): WebDavConfig {
            val prefs = SecureStore.prefs(context)
            return WebDavConfig(
                url = prefs.getString(KEY_URL, "") ?: "",
                username = prefs.getString(KEY_USERNAME, "") ?: "",
                password = SecureStore.readSecret(context, KEY_PASSWORD),
                path = prefs.getString(KEY_PATH, DEFAULT_PATH) ?: DEFAULT_PATH
            )
        }

        fun save(context: Context, config: WebDavConfig) {
            val prefs = SecureStore.prefs(context)
            prefs.edit()
                .putString(KEY_URL, config.normalizedUrl())
                .putString(KEY_USERNAME, config.username.trim())
                .putString(KEY_PATH, normalizePath(config.path))
                .apply()
            SecureStore.writeSecret(context, KEY_PASSWORD, config.password)
        }

        fun clear(context: Context) {
            SecureStore.prefs(context).edit().clear().apply()
        }

        private const val KEY_URL = "url"
        private const val KEY_USERNAME = "username"
        private const val KEY_PASSWORD = "password"
        private const val KEY_PATH = "path"
    }
}

/**
 * 凭据存储：EncryptedSharedPreferences 优先，失败时退回普通 SP + AES/GCM 加密的密码。
 */
object SecureStore {

    private const val FILE = "xxjz_webdav"

    @Volatile
    private var cached: SharedPreferences? = null

    @Volatile
    private var encrypted: Boolean = false

    fun prefs(context: Context): SharedPreferences {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val app = context.applicationContext
            val value = try {
                val masterKey = androidx.security.crypto.MasterKey.Builder(app)
                    .setKeyScheme(androidx.security.crypto.MasterKey.KeyScheme.AES256_GCM)
                    .build()
                val shared = androidx.security.crypto.EncryptedSharedPreferences.create(
                    app,
                    FILE,
                    masterKey,
                    androidx.security.crypto.EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    androidx.security.crypto.EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
                encrypted = true
                shared
            } catch (t: Throwable) {
                encrypted = false
                app.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            }
            cached = value
            return value
        }
    }

    fun readSecret(context: Context, key: String): String {
        val raw = prefs(context).getString(key, "") ?: return ""
        if (encrypted) return raw
        return CryptoUtils.decrypt(raw) ?: ""
    }

    fun writeSecret(context: Context, key: String, value: String) {
        val stored = if (encrypted) value else CryptoUtils.encrypt(value)
        prefs(context).edit().putString(key, stored).apply()
    }
}

/** Android Keystore 支撑的 AES/GCM 加解密（仅用于 EncryptedSharedPreferences 不可用时的降级路径）。 */
object CryptoUtils {

    private const val KEY_ALIAS = "xxjz_transfer_secret_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX = "gcm1:"
    private const val IV_LENGTH = 12
    private const val TAG_BITS = 128

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return try {
            val cipher = javax.crypto.Cipher.getInstance(TRANSFORMATION)
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, obtainKey())
            val iv = cipher.iv
            val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + data.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(data, 0, combined, iv.size, data.size)
            PREFIX + android.util.Base64.encodeToString(combined, android.util.Base64.NO_WRAP)
        } catch (t: Throwable) {
            // 加密不可用时退化为空（调用方会把密码视为未配置，而不是明文落盘）
            ""
        }
    }

    fun decrypt(value: String): String? {
        if (value.isEmpty()) return ""
        if (!value.startsWith(PREFIX)) return value
        return try {
            val combined = android.util.Base64.decode(value.substring(PREFIX.length), android.util.Base64.NO_WRAP)
            if (combined.size <= IV_LENGTH) return null
            val iv = combined.copyOfRange(0, IV_LENGTH)
            val data = combined.copyOfRange(IV_LENGTH, combined.size)
            val cipher = javax.crypto.Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                javax.crypto.Cipher.DECRYPT_MODE,
                obtainKey(),
                javax.crypto.spec.GCMParameterSpec(TAG_BITS, iv)
            )
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (t: Throwable) {
            null
        }
    }

    private fun obtainKey(): javax.crypto.SecretKey {
        val keyStore = java.security.KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)
        val existing = keyStore.getEntry(KEY_ALIAS, null)
        if (existing is java.security.KeyStore.SecretKeyEntry) {
            return existing.secretKey
        }
        val generator = javax.crypto.KeyGenerator.getInstance("AES", "AndroidKeyStore")
        val spec = android.security.keystore.KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                android.security.keystore.KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}
