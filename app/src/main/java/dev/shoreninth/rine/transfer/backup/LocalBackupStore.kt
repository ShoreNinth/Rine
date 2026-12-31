package dev.shoreninth.rine.transfer.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import dev.shoreninth.rine.transfer.TransferPrefs
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 本地备份文件管理。
 *
 * 两个可选位置（transfer.md #10）：
 * 1. **用户指定的目录**（推荐）：通过 SAF 选一个公共目录（如 `Documents/一点记/数据备份`），
 *    用 `takePersistableUriPermission` 长期持有权限。这个目录不随卸载删除、也能和原版
 *    备份放在同一处（原版默认是 `Documents/一点记/数据备份/{主动备份,自动备份}`）。
 * 2. **默认位置**：`getExternalFilesDir("数据备份")`，不需要任何权限，但卸载即被系统删除。
 *
 * 文件名：`OenTap_应用版本_本机名称_备份时间.oentapbak`，
 * 0.0.38 起容器是 ZIP（数据 JSON + 图片目录），旧 `.json` 仍可恢复，原版 .lch 通过独立的导入页追加。
 */
object LocalBackupStore {

    const val DIR_NAME = "数据备份"

    /** 新备份的扩展名。 */
    const val EXT = ".oentapbak"
    private const val PREVIOUS_EXT = ".xxjzbak"

    /** v3 之前的纯 JSON 备份扩展名（只读兼容）。 */
    private const val LEGACY_EXT = ".json"

    /** 用于导入的旧版备份扩展名。 */
    private const val ORIGINAL_EXT = ".lch"

    /** 是否是本应用能恢复的备份文件（新容器或旧 JSON）。 */
    fun isBackupFile(name: String): Boolean =
        name.endsWith(EXT, ignoreCase = true) || name.endsWith(PREVIOUS_EXT, ignoreCase = true) ||
            name.endsWith(LEGACY_EXT, ignoreCase = true)

    /**
     * 是否在备份列表里展示：除了本应用自己的备份，也列出原版 .lch，
     * 旧版备份只参与导入，自动清理仅处理本应用生成的文件。
     */
    fun isListedFile(name: String): Boolean =
        isBackupFile(name) || name.endsWith(ORIGINAL_EXT, ignoreCase = true)

    // ---------------- SAF 自定义目录 ----------------

    /** 用户选定的安全目录（DocumentFile）；未设置或权限失效时返回 null。 */
    fun safDir(context: Context): DocumentFile? {
        val raw = TransferPrefs.get(context).backupDirUri ?: return null
        val uri = try {
            Uri.parse(raw)
        } catch (e: Exception) {
            return null
        }
        val dir = try {
            DocumentFile.fromTreeUri(context, uri)
        } catch (e: Exception) {
            null
        }
        return if (dir != null && dir.exists() && dir.canWrite()) dir else null
    }

    /** 是否正在使用 SAF 目录（决定列表/写入走哪条路径）。 */
    fun usesSaf(context: Context): Boolean = safDir(context) != null

    /** 保存用户选定的目录并持久化读权限（主线程调用，失败返回 false）。 */
    fun setSafDir(context: Context, uri: Uri): Boolean {
        return try {
            val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
            TransferPrefs.get(context).backupDirUri = uri.toString()
            true
        } catch (e: Exception) {
            false
        }
    }

    /** 清除自定义目录，回到默认位置。 */
    fun clearSafDir(context: Context) {
        val raw = TransferPrefs.get(context).backupDirUri
        if (!raw.isNullOrEmpty()) {
            try {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(raw),
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (ignored: Exception) {
                // 权限可能已被系统回收
            }
        }
        TransferPrefs.get(context).backupDirUri = null
    }

    /** 在当前备份目录里新建一个文档并返回可写流（SAF 与默认目录统一入口）。 */
    fun createOutput(context: Context, name: String): OutputStream? {
        val saf = safDir(context)
        if (saf != null) {
            val file = saf.createFile("application/octet-stream", name) ?: return null
            return try {
                context.contentResolver.openOutputStream(file.uri)
            } catch (e: Exception) {
                null
            }
        }
        return try {
            File(dir(context), name).outputStream()
        } catch (e: Exception) {
            null
        }
    }

    /** 打开一个备份文件（SAF 或默认目录）。 */
    fun openInput(context: Context, name: String): java.io.InputStream? {
        val saf = safDir(context)
        if (saf != null) {
            val file = saf.findFile(name) ?: return null
            return try {
                context.contentResolver.openInputStream(file.uri)
            } catch (e: Exception) {
                null
            }
        }
        val file = File(dir(context), name)
        if (!file.isFile) return null
        return try {
            file.inputStream()
        } catch (e: Exception) {
            null
        }
    }

    /** 备份文件列表（name + 修改时间），SAF 与默认目录统一。 */
    fun listNamed(context: Context): List<Pair<String, Long>> {
        val saf = safDir(context)
        if (saf != null) {
            return saf.listFiles()
                .filter { it.isFile && isListedFile(it.name.orEmpty()) }
                .map { (it.name.orEmpty()) to (it.lastModified()) }
                .sortedByDescending { it.second }
        }
        return list(context).map { it.name to it.lastModified() }
    }

    /** 删除一个备份文件。 */
    fun delete(context: Context, name: String): Boolean {
        val saf = safDir(context)
        if (saf != null) {
            return saf.findFile(name)?.delete() ?: false
        }
        return File(dir(context), name).delete()
    }

    // ---------------- 默认位置 ----------------

    fun dir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(base, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /** 备份位置的展示文案（SAF 时显示用户目录名）。 */
    fun displayPath(context: Context): String {
        val saf = safDir(context)
        if (saf != null) {
            return saf.name ?: saf.uri.toString()
        }
        val base = context.getExternalFilesDir(null)
        val prefix = if (base != null) "Android/data/" + context.packageName + "/files/" else ""
        return prefix + DIR_NAME
    }

    fun newFileName(context: Context, time: Long = System.currentTimeMillis()): String {
        val prefs = TransferPrefs.get(context)
        val version = dev.shoreninth.rine.BuildConfig.VERSION_NAME
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ROOT).format(Date(time))
        return TransferPrefs.sanitize("OenTap_${version}_${prefs.deviceName}_$stamp") + EXT
    }

    fun list(context: Context): List<File> {
        val dir = dir(context)
        return dir.listFiles()
            ?.filter { it.isFile && isListedFile(it.name) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    /** 只保留最近 [maxCount] 份（原版「自动管理备份文件」，默认 50 份）。 */
    fun prune(context: Context, maxCount: Int = TransferPrefs.get(context).backupMaxCount): Int {
        if (maxCount <= 0) return 0
        // 只清理本应用生成的备份，别动用户放进来的原版 .lch
        val names = listNamed(context).filter { it.first.endsWith(EXT, ignoreCase = true) }
        if (names.size <= maxCount) return 0
        var removed = 0
        names.drop(maxCount).forEach { (name, _) ->
            if (delete(context, name)) removed++
        }
        return removed
    }

    /** 自动备份是否需要执行（间隔按小时）。 */
    fun shouldAutoBackup(context: Context): Boolean {
        val prefs = TransferPrefs.get(context)
        if (!prefs.autoBackupLocal) return false
        val interval = prefs.backupHour.toLong() * 3600L * 1000L
        val last = prefs.lastBackupTime
        return last <= 0L || Math.abs(System.currentTimeMillis() - last) >= interval
    }

    /**
     * 在当前备份目录（SAF 或默认位置）写一份完整备份，返回文件名；失败返回 null。
     * 列表/备份/恢复三条路径都走这里，保证 SAF 目录与默认目录行为一致。
     */
    suspend fun writeBackup(context: Context, manager: BackupManager): String? {
        return try {
            val name = newFileName(context)
            val output = createOutput(context, name) ?: return null
            output.use { stream -> manager.write(stream, manager.createSnapshot()) }
            name
        } catch (e: Exception) {
            null
        }
    }

    /** 执行一次本地自动备份；返回生成的文件名（失败返回 null）。 */
    suspend fun autoBackup(context: Context): String? {
        return try {
            val name = writeBackup(context, BackupManager(context)) ?: return null
            val prefs = TransferPrefs.get(context)
            prefs.lastBackupTime = System.currentTimeMillis()
            prefs.lastBackupFile = name
            if (prefs.autoManageBackups) prune(context)
            name
        } catch (e: Exception) {
            null
        }
    }
}
