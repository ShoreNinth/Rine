package dev.shoreninth.rine.transfer.import

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

/**
 * 统一入口：把用户选择的文件读成若干张原始表（CSV 单表 / xls、xlsx 多 Sheet）。
 *
 * 支持：小星记账导出的 xls 与 csv、微信支付账单 csv、支付宝账单 csv、通用模板 csv。
 */
object TableReader {

    /** 读取文件；[fileName] 用于判断格式。 */
    fun read(context: Context, uri: Uri, fileName: String): List<RawTable> {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("无法读取文件")
        if (bytes.isEmpty()) throw IllegalArgumentException("文件内容为空")
        return readBytes(context, bytes, fileName)
    }

    fun readBytes(context: Context, bytes: ByteArray, fileName: String): List<RawTable> {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".csv") || lower.endsWith(".txt") ->
                listOf(RawTable(fileName.substringBeforeLast('.'), CsvReader.parse(CsvReader.decode(bytes))))
            lower.endsWith(".xlsx") -> XlsxReader.read(copyToTemp(context, bytes, ".xlsx"))
            lower.endsWith(".xls") -> XlsReader.read(copyToTemp(context, bytes, ".xls"))
            else -> readByContent(context, bytes)
        }
    }

    /** 扩展名未知时按内容嗅探：zip（xlsx）/ OLE2（xls）/ 文本（csv）。 */
    private fun readByContent(context: Context, bytes: ByteArray): List<RawTable> {
        if (bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            return XlsxReader.read(copyToTemp(context, bytes, ".xlsx"))
        }
        if (bytes.size > 8 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte()) {
            return XlsReader.read(copyToTemp(context, bytes, ".xls"))
        }
        return listOf(RawTable("CSV", CsvReader.parse(CsvReader.decode(bytes))))
    }

    private fun copyToTemp(context: Context, bytes: ByteArray, suffix: String): File {
        val file = File.createTempFile("oentap_import_", suffix, context.cacheDir)
        file.writeBytes(bytes)
        return file
    }

    /** 取文件的显示名（ContentResolver 查询不到时用备用名）。 */
    fun displayName(context: Context, uri: Uri, fallback: String): String {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) {
                            val name = cursor.getString(index)
                            if (!name.isNullOrEmpty()) return name
                        }
                    }
                }
        } catch (e: Exception) {
            // 忽略，退回 fallback
        }
        return uri.lastPathSegment ?: fallback
    }
}
