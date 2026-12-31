package dev.shoreninth.rine.transfer.lch

import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest

internal class ImportProblem(message: String, val encrypted: Boolean = false) : Exception(message)

internal data class LchPreview(
    val fingerprint: String,
    val rows: Map<String, List<LchRow>>,
    val books: Map<Long, List<LchRow>>,
    val deleted: Int
) {
    val count = books.values.sumOf { it.size }
    private val bookNames = rows["AccountBookEntity"].orEmpty().associate { it.id to it.text("name") }
    fun name(id: Long) = bookNames[id] ?: if (id == 0L) "导入账本" else "账本 $id"
}

/** Zip4j verifies the WinZip AES authentication code when the stream reaches EOF. */
internal object LchArchive {
    private const val LIMIT = 128L * 1024 * 1024
    private val legacyDatabase = Regex("""v[0-9]+(?:[.][0-9]+){1,3}_data""", RegexOption.IGNORE_CASE)

    private fun InputStream.copyBounded(file: File) = file.outputStream().buffered().use { out ->
        val buffer = ByteArray(32768)
        var total = 0L
        while (true) {
            val read = read(buffer)
            if (read == -1) break
            total += read
            if (total > LIMIT) throw ImportProblem("文件超过 128 MB，请选择较小的备份。")
            out.write(buffer, 0, read)
        }
    }

    private fun ZipFile.databaseEntry(): Pair<String, Boolean> {
        val entry = fileHeaders.singleOrNull { header ->
            val name = header.fileName.substringAfterLast('/')
            !header.isDirectory && (name.endsWith("_db2", true) || name.endsWith("_db", true) ||
                name.equals("data.mdb", true) || legacyDatabase.matches(name))
        } ?: throw ImportProblem("找不到唯一的账本数据库，请选择完整的小星记账 .lch 备份。")
        return entry.fileName to entry.isEncrypted
    }

    private fun extract(archive: File, entryName: String, password: CharArray): LchPreview {
        return ZipFile(archive, password).use { zip ->
            val entry = zip.fileHeaders.singleOrNull { it.fileName == entryName }
                ?: throw ImportProblem("找不到唯一的账本数据库，请选择完整的小星记账 .lch 备份。")
            if (entry.uncompressedSize !in 1..LIMIT) throw ImportProblem("数据库为空或超过 128 MB。")
            val bytes = ByteArray(entry.uncompressedSize.toInt())
            try {
                zip.getInputStream(entry).use { source ->
                    var position = 0
                    while (position < bytes.size) {
                        val size = source.read(bytes, position, minOf(32768, bytes.size - position))
                        if (size <= 0) throw ImportProblem("数据库长度校验失败，请使用完整的备份。")
                        position += size
                    }
                    if (source.read() != -1) throw ImportProblem("数据库长度与备份记录不符。")
                }
                val fingerprint = MessageDigest.getInstance("SHA-256").digest(bytes)
                    .joinToString("") { "%02x".format(it) }
                val rows = ObjectBoxReader(ByteBuffer.wrap(bytes)).read()
                val deletedBooks = rows["AccountBookEntity"].orEmpty().filter { it.flag("isDelete") }.map { it.id }.toSet()
                val all = rows["DetailEntity"].orEmpty()
                val live = all.filterNot { it.flag("isDelete") || it.book in deletedBooks }
                if (live.isEmpty()) throw ImportProblem("备份中没有可导入的账单。")
                if (live.any { it.long("time") <= 0 || it.int("detailType") !in 0..4 || !it.amount("amount").isFinite() }) {
                    throw ImportProblem("备份包含无法识别的日期、金额或收支类型。")
                }
                LchPreview(fingerprint, rows - "DetailEntity", live.groupBy { it.book }, all.size - live.size)
            } finally {
                bytes.fill(0)
            }
        }
    }

    fun read(cacheDir: File, input: InputStream, password: CharArray): LchPreview {
        var temporary: File? = null
        var usedDefaultKey = false
        try {
            val archive = File.createTempFile("ledger-", ".lch", cacheDir)
            temporary = archive
            input.copyBounded(archive)
            val (entryName, encrypted) = ZipFile(archive).use { it.databaseEntry() }
            usedDefaultKey = encrypted && password.isEmpty()
            val key = if (usedDefaultKey) LchDefaultKey.copyPassword() else password
            try {
                return extract(archive, entryName, key)
            } finally {
                if (usedDefaultKey) key.fill(0.toChar())
            }
        } catch (e: ZipException) {
            if (e.type == ZipException.Type.WRONG_PASSWORD) {
                if (usedDefaultKey) {
                    throw ImportProblem("此备份已加密，请输入备份密码，或改用小星记账 .xls 导入。", encrypted = true)
                }
                throw ImportProblem("备份密码不正确，请重新输入。")
            }
            throw ImportProblem("备份损坏或格式不兼容，请检查文件和密码。")
        } catch (e: IOException) {
            throw ImportProblem("读取失败，请检查文件权限、剩余空间和备份完整性。")
        } catch (e: RuntimeException) {
            throw ImportProblem("无法解析账本数据库，请检查备份格式和版本。")
        } finally {
            password.fill(0.toChar())
            temporary?.delete()
        }
    }
}
