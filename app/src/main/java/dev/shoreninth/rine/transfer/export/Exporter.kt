package dev.shoreninth.rine.transfer.export

import android.Manifest
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.transfer.TransferPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 账单导出：取数据 -> 写文件 -> 返回可分享结果。
 *
 * 保存位置：
 * - Android 10+ 通过 MediaStore 写入公共 `Documents/一点记/账单导出/`（无需存储权限，文件管理器可见）；
 * - Android 9 及以下在授予写权限时直接写入同一公共目录；
 * - 若公共目录写入失败或未授权，降级到应用专属外部目录 `Android/data/dev.shoreninth.rine/files/账单导出/`。
 * CSV 为本工程新增的轻量格式；xls 与原版一致。
 */
object Exporter {

    /** 导出目录名。 */
    const val DIR_NAME = "账单导出"
    private const val PUBLIC_FOLDER = "一点记"

    private const val APP_NAME = "一点记"

    private val publicRelativePath: String
        get() = Environment.DIRECTORY_DOCUMENTS + "/" + PUBLIC_FOLDER + "/" + DIR_NAME

    @Suppress("DEPRECATION")
    private fun publicDocsDir(): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "$PUBLIC_FOLDER/$DIR_NAME")

    private fun appExportDir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, DIR_NAME)
    }

    fun buildFileName(
        bookName: String,
        format: Int,
        all: Boolean = true,
        start: Long = 0L,
        end: Long = 0L,
        now: Long = System.currentTimeMillis()
    ): String {
        val safeBook = TransferPrefs.sanitize(bookName)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date(now))
        val ext = if (format == TransferPrefs.EXPORT_FORMAT_CSV) "csv" else "xls"
        // 原版 ExportViewModel.getExportFileName：非「全部」时文件名带「起始日期至结束日期」。
        val range = if (all) {
            ""
        } else {
            val day = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            "_" + day.format(Date(start)) + "至" + day.format(Date(end))
        }
        return APP_NAME + "_" + safeBook + range + "_" + stamp + "." + ext
    }

    /**
     * 执行导出。
     *
     * @param bookIds 选中的账本（空 = 全部账本）
     * @param bookName 文件名里用的账本名（「全部账本」时传全部账本）
     * @param all 是否导出全部时间
     */
    suspend fun export(
        context: Context,
        bookIds: List<Long>,
        bookName: String,
        start: Long,
        end: Long,
        all: Boolean
    ): ExportResult = withContext(Dispatchers.IO) {
        val prefs = TransferPrefs.get(context)
        val config = ExportConfig.load(context)
        if (!config.isValid()) throw IllegalStateException("请至少选择一个导出字段")
        val imageMode = prefs.exportImageMode
        val db = AppDatabase.get(context)
        // 原版 ExportViewModel.getTime 受全局 hide_time（明细显示具体时间）控制。
        val settings = dev.shoreninth.rine.core.Settings.get(context)
        val hideTime = settings.hideTime
        // 原版 utils.b.c -> setting.currency.c.i 用当前账本（x9.d.s().a()）的本位币判定是否追加币种 code。
        val baseCurrencyId = db.accountBookDao().find(settings.currentBookId)?.currency ?: 0
        val sheets = ExportDataBuilder(db).build(
            bookIds, start, end, all, config, imageMode, hideTime, baseCurrencyId
        )
        val total = sheets.sumOf { it.rows.size }

        val format = prefs.exportFormat
        val fileName = buildFileName(bookName, format, all, start, end)
        val tempDir = File(context.cacheDir, "export_tmp").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            val tempMain = File(tempDir, fileName)
            val extraTemps: List<File> = if (format == TransferPrefs.EXPORT_FORMAT_CSV) {
                SheetWriters.writeCsv(tempMain, sheets)
                emptyList()
            } else {
                SheetWriters.writeXls(
                    tempMain,
                    sheets,
                    embedImage = imageMode == ExportDataBuilder.IMAGE_EMBED,
                    zipImages = imageMode == ExportDataBuilder.IMAGE_ZIP
                )
            }
            val tempFiles = listOf(tempMain) + extraTemps
            val published = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                publishToMediaStore(context, tempFiles) ?: publishToAppDir(context, tempFiles)
            } else {
                publishToLegacyDocuments(context, tempFiles) ?: publishToAppDir(context, tempFiles)
            }
            val main = published.first()
            prefs.lastExportPath = main.displayPath
            ExportResult(file = main, extraFiles = published.drop(1), detailCount = total)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    /** Android 10+：通过 MediaStore 写入公共 Documents/一点记/账单导出/，无需存储权限。 */
    private fun publishToMediaStore(context: Context, tempFiles: List<File>): List<ExportedFile>? {
        val resolver = context.contentResolver
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val created = ArrayList<Uri>()
        val result = ArrayList<ExportedFile>()
        try {
            tempFiles.forEach { temp ->
                val mime = mimeOf(temp.name)
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, temp.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, publicRelativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore insert failed")
                created.add(uri)
                resolver.openOutputStream(uri)?.use { out ->
                    temp.inputStream().use { input -> input.copyTo(out) }
                } ?: throw IOException("MediaStore openOutputStream failed")
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                result.add(
                    ExportedFile(
                        name = temp.name,
                        displayPath = File(publicDocsDir(), temp.name).absolutePath,
                        uri = uri,
                        mimeType = mime
                    )
                )
            }
            return result
        } catch (t: Throwable) {
            // 清理本轮已插入的公共目录半成品，随后由调用方降级到应用目录
            created.forEach { uri -> runCatching { resolver.delete(uri, null, null) } }
            return null
        }
    }

    /** Android 9 及以下：授予写权限后直接写入公共 Documents 目录。 */
    private fun publishToLegacyDocuments(context: Context, tempFiles: List<File>): List<ExportedFile>? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) return null
        return try {
            val dir = publicDocsDir()
            if (!dir.exists() && !dir.mkdirs()) return null
            tempFiles.map { temp ->
                val dest = File(dir, temp.name)
                temp.inputStream().use { input -> dest.outputStream().use { input.copyTo(it) } }
                ExportedFile(
                    name = temp.name,
                    displayPath = dest.absolutePath,
                    file = dest,
                    mimeType = mimeOf(temp.name)
                )
            }
        } catch (t: Throwable) {
            null
        }
    }

    /** 降级保存位置：应用专属外部目录。 */
    private fun publishToAppDir(context: Context, tempFiles: List<File>): List<ExportedFile> {
        val dir = appExportDir(context)
        if (!dir.exists()) dir.mkdirs()
        return tempFiles.map { temp ->
            val dest = File(dir, temp.name)
            temp.inputStream().use { input -> dest.outputStream().use { input.copyTo(it) } }
            ExportedFile(
                name = temp.name,
                displayPath = dest.absolutePath,
                file = dest,
                mimeType = mimeOf(temp.name)
            )
        }
    }

    /** 分享导出文件；优先使用 MediaStore/FileProvider 的 Content Uri。 */
    fun share(context: Context, result: ExportResult) {
        val items = ArrayList<ExportedFile>()
        items.add(result.file)
        items.addAll(result.extraFiles)
        val uris = ArrayList<Uri>()
        items.forEach { item ->
            val uri = item.uri ?: item.file?.let { file ->
                try {
                    FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                } catch (e: Exception) {
                    null
                }
            }
            if (uri != null && item.mimeType.isNotEmpty()) uris.add(uri)
        }
        if (uris.isEmpty()) {
            Toast.makeText(
                context,
                "文件已保存：" + result.file.displayPath,
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = result.file.mimeType
                putExtra(Intent.EXTRA_STREAM, uris[0])
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
        }
        try {
            intent.clipData = ClipData.newUri(context.contentResolver, "账单导出", uris[0])
        } catch (ignored: Exception) {
            // 个别 ContentProvider 不支持 clipData 时仅依赖 EXTRA_STREAM + 读权限标记
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(Intent.createChooser(intent, "分享账单文件"))
        } catch (e: Exception) {
            Toast.makeText(
                context,
                "分享失败，请您手动传输文件：" + result.file.displayPath,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun mimeOf(name: String): String = when {
        name.endsWith(".xls", ignoreCase = true) -> "application/vnd.ms-excel"
        name.endsWith(".csv", ignoreCase = true) -> "text/csv"
        name.endsWith(".zip", ignoreCase = true) -> "application/zip"
        else -> "application/octet-stream"
    }
}

/** 没有可导出的明细（原版 `setting_export_failure_count` 专用提示）。 */
class NoExportableDetailException : IllegalStateException("no exportable detail")
