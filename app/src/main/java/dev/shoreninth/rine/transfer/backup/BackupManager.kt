package dev.shoreninth.rine.transfer.backup

import android.content.Context
import android.content.Intent
import androidx.room.withTransaction
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import dev.shoreninth.rine.BuildConfig
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.misc.DetailPhotoStore
import dev.shoreninth.rine.transfer.TransferPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 备份 / 恢复：把 Room 全量数据序列化成 JSON，连同账单图片打成 ZIP，恢复时清空并回写。
 *
 * 说明：
 * - 容器：ZIP，含 `data.json`（[BackupSnapshot]）与 `photo/` 下的图片文件（对应
 *   [DetailPhotoStore.photoDir]，账单图片、账本自定义封面、自定义图标都在这一个目录里）。
 *   v1/v2 的旧纯 JSON 备份仍可直接恢复（按字节内容识别，不看扩展名）。
 * - 不清表后插入的方式：清表用 `openHelper.writableDatabase.execSQL`，插入仍走 DAO（保留显式 id，关系不丢）。
 * - .lch 数据库由 LchImportActivity 追加导入。
 */
class BackupManager(private val context: Context) {

    companion object {
        /** 恢复成功后发出的全局刷新广播（原版 g4/c.java:22-25 的 q()）。 */
        const val ACTION_DATA_RESTORED = "dev.shoreninth.rine.action.DATA_RESTORED"

        /** ZIP 里的数据条目名（v3 起）。 */
        private const val ENTRY_DATA = "data.json"

        /** ZIP 里的图片目录前缀（对应 getExternalFilesDir/photo）。 */
        private const val ENTRY_PHOTO = "photo/"
    }

    private val db = AppDatabase.get(context)
    private val gson: Gson = GsonBuilder().serializeNulls().create()

    // ---------------- 备份 ----------------

    /** 读取全量数据生成快照。 */
    suspend fun createSnapshot(): BackupSnapshot = withContext(Dispatchers.IO) {
        val books = db.accountBookDao().all()
        val details = ArrayList<dev.shoreninth.rine.data.entity.DetailEntity>()
        val deleted = ArrayList<dev.shoreninth.rine.data.entity.DetailEntity>()
        val budgets = ArrayList<dev.shoreninth.rine.data.entity.BudgetItemEntity>()
        books.forEach { book ->
            details.addAll(db.detailDao().listRange(book.id, 0L, Long.MAX_VALUE))
            try {
                deleted.addAll(db.detailDao().observeRecycleBin(book.id).first())
            } catch (e: Exception) {
                // 回收站读取失败不影响主备份
            }
            budgets.addAll(db.budgetDao().list(book.id))
        }
        BackupSnapshot(
            appVersion = BuildConfig.VERSION_NAME,
            createdAt = System.currentTimeMillis(),
            deviceName = TransferPrefs.get(context).deviceName,
            books = books,
            accounts = db.accountDao().all(),
            categories = db.categoryDao().all(),
            subCategories = db.subCategoryDao().all(),
            tags = db.tagDao().all(),
            tagGroups = db.tagGroupDao().all(),
            shops = db.shopDao().all(),
            shopGroups = db.shopGroupDao().all(),
            members = db.memberDao().all(),
            details = details,
            deletedDetails = deleted,
            budgets = budgets,
            currencies = db.currencyDao().all(),
            config = db.configDao().get(),
            appConfig = db.appConfigDao().all(),
            locations = db.locationDao().all(),
            linkGroups = db.detailLinkDao().all(),
            summaries = db.chartSummaryDao().all(),
            importTypeMaps = db.importTypeMapDao().all(),
            importBatches = db.importBatchDao().all(),
            cycles = db.cycleDao().all(),
            typeMaps = db.typeMapDao().all(),
            autoTypeMaps = db.autoDao().allTypeMaps(),
            autoAccountMaps = db.autoDao().allAccountMaps(),
            autoBookMaps = db.autoDao().allBookMaps(),
            autoMemberMaps = db.autoDao().allMemberMaps(),
            autoRemarkMaps = db.autoDao().allRemarkMapsAll(),
            autoShopMaps = db.autoDao().allShopMaps(),
            autoTagMaps = db.autoDao().allTagMaps(),
            autoDrafts = db.autoDao().drafts()
        )
    }

    /** 打包成 ZIP 写到输出流（ZIP 内含 data.json 与 photo/ 图片）。 */
    suspend fun write(output: OutputStream, snapshot: BackupSnapshot) = withContext(Dispatchers.IO) {
        ZipOutputStream(BufferedOutputStream(output)).use { zip ->
            zip.putNextEntry(ZipEntry(ENTRY_DATA))
            zip.write(gson.toJson(snapshot).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            DetailPhotoStore.photoDir(context).listFiles()
                ?.filter { it.isFile && it.length() > 0L }
                ?.sortedBy { it.name }
                ?.forEach { file ->
                    zip.putNextEntry(ZipEntry(ENTRY_PHOTO + file.name))
                    file.inputStream().use { input -> input.copyTo(zip) }
                    zip.closeEntry()
                }
        }
    }

    /** 打包成字节数组（云盘上传用）。 */
    suspend fun toBytes(snapshot: BackupSnapshot): ByteArray = withContext(Dispatchers.IO) {
        val buffer = ByteArrayOutputStream()
        write(buffer, snapshot)
        buffer.toByteArray()
    }

    /** 解析备份（ZIP 或 v1/v2 旧 JSON），不落库。 */
    suspend fun read(input: InputStream): BackupSnapshot = withContext(Dispatchers.IO) {
        parseSnapshot(input.readBytes())
    }

    /** 备份到本地文件。 */
    suspend fun backupToFile(file: File): BackupSnapshot {
        val snapshot = createSnapshot()
        file.parentFile?.mkdirs()
        file.outputStream().use { output -> write(output, snapshot) }
        return snapshot
    }

    suspend fun restoreFromFile(file: File) {
        restoreFromBytes(file.readBytes())
    }

    /**
     * 按名字恢复（当前备份目录，SAF 或默认位置都支持）。
     * SAF 目录里的文件没有 `java.io.File` 路径，只能通过 LocalBackupStore.openInput 读流。
     */
    suspend fun restoreByName(name: String) {
        val stream = dev.shoreninth.rine.transfer.backup.LocalBackupStore.openInput(context, name)
            ?: throw java.io.FileNotFoundException(name)
        val bytes = withContext(Dispatchers.IO) { stream.use { it.readBytes() } }
        restoreFromBytes(bytes)
    }

    /** 恢复一份备份字节：先还原图片文件，再按文件名修正明细里的图片路径，最后写库。 */
    suspend fun restoreFromBytes(bytes: ByteArray) {
        val snapshot = withContext(Dispatchers.IO) { parseSnapshot(bytes) }
        withContext(Dispatchers.IO) { extractPhotos(bytes) }
        restore(normalizePhotoPaths(snapshot))
    }

    // ---------------- 容器编解码 ----------------

    private fun parseSnapshot(bytes: ByteArray): BackupSnapshot {
        val text = if (isZip(bytes)) readZipData(bytes) else bytes.toString(Charsets.UTF_8)
        val snapshot = try {
            gson.fromJson(text, BackupSnapshot::class.java)
        } catch (e: Exception) {
            null
        } ?: throw IllegalStateException("不是有效的备份文件")
        if (snapshot.format != BackupSnapshot.FORMAT && snapshot.format != BackupSnapshot.PREVIOUS_FORMAT) {
            throw IllegalStateException("不是一点记的备份文件")
        }
        if (snapshot.version > BackupSnapshot.VERSION) {
            throw IllegalStateException("备份文件版本高于当前应用版本，无法恢复")
        }
        return snapshot
    }

    private fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()

    /** 取 ZIP 里的 data.json；原版 .lch 是 AES 加密包，这里会给出可读的失败原因。 */
    private fun readZipData(bytes: ByteArray): String {
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name == ENTRY_DATA) {
                        return zip.readBytes().toString(Charsets.UTF_8)
                    }
                    entry = zip.nextEntry
                }
            }
        } catch (e: Exception) {
            throw IllegalStateException("压缩包读取失败，.lch 文件请使用「导入 .lch 备份」", e)
        }
        throw IllegalStateException("缺少 data.json，.lch 文件请使用「导入 .lch 备份」")
    }

    /** 把 photo/ 下的图片写回本机图片目录（明细里的图片只存文件名，换机后靠这一步重建）。 */
    private fun extractPhotos(bytes: ByteArray) {
        if (!isZip(bytes)) return
        val dir = DetailPhotoStore.photoDir(context)
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory && name.startsWith(ENTRY_PHOTO)) {
                        val fileName = name.removePrefix(ENTRY_PHOTO)
                        if (fileName.isNotEmpty() && !fileName.contains('/') && !fileName.contains("..")) {
                            val target = File(dir, fileName)
                            target.outputStream().use { output -> zip.copyTo(output) }
                        }
                    }
                    entry = zip.nextEntry
                }
            }
        } catch (e: Exception) {
            // 单张图片写失败不阻塞数据恢复
        }
    }

    /** 旧备份里可能是其它设备的绝对路径，恢复时按文件名映射到本机图片目录。 */
    private fun normalizePhotoPaths(snapshot: BackupSnapshot): BackupSnapshot {
        val all = ArrayList<dev.shoreninth.rine.data.entity.DetailEntity>(snapshot.details.size + snapshot.deletedDetails.size)
        all.addAll(snapshot.details)
        all.addAll(snapshot.deletedDetails)
        all.forEach { detail ->
            val images = DetailPhotoStore.read(detail.img)
            if (images.isEmpty()) return@forEach
            var changed = false
            val mapped = images.map { entry ->
                val file = File(entry)
                if (file.isAbsolute) {
                    changed = true
                    file.name
                } else {
                    entry
                }
            }
            if (changed) detail.img = DetailPhotoStore.encode(mapped)
        }
        return snapshot
    }

    // ---------------- 恢复 ----------------

    /** 清空现有数据并写入快照（事务内完成，失败整体回滚）。 */
    suspend fun restore(snapshot: BackupSnapshot) {
        withContext(Dispatchers.IO) {
            db.withTransaction {
                val sqlite = db.openHelper.writableDatabase
                BackupSnapshot.TABLES.forEach { table ->
                    // app_config 是 v3 才进快照的：恢复旧备份时不能清，否则设置全丢
                    if (table == "app_config" && snapshot.version < 3) return@forEach
                    // chart_summary 是 v4 才进快照的：恢复旧备份时不能清，否则现有小结被抹掉
                    if (table == "chart_summary" && snapshot.version < 4) return@forEach
                    // import_type_map 是 v5 才进快照的：同上，旧备份不动现有规则
                    if (table == "import_type_map" && snapshot.version < 5) return@forEach
                    // import_batch 是 v7 才进快照的：旧备份不清，否则「导入管理」历史被抹掉
                    if (table == "import_batch" && snapshot.version < 7) return@forEach
                    // v6 新增的周期/自动记账/类别记忆表：旧备份不动，避免抹掉现有映射
                    if (snapshot.version < 6 && (table == "cycle" || table == "type_map" || table.startsWith("auto_"))) return@forEach
                    try {
                        sqlite.execSQL("DELETE FROM " + table)
                    } catch (e: Exception) {
                        // 表不存在时忽略
                    }
                }
                snapshot.books.forEach { db.accountBookDao().insert(it) }
                snapshot.categories.forEach { db.categoryDao().insert(it) }
                snapshot.subCategories.forEach { db.subCategoryDao().insert(it) }
                snapshot.accounts.forEach { db.accountDao().insert(it) }
                snapshot.tagGroups.forEach { db.tagGroupDao().insert(it) }
                snapshot.tags.forEach { db.tagDao().insert(it) }
                snapshot.shopGroups.forEach { db.shopGroupDao().insert(it) }
                snapshot.shops.forEach { db.shopDao().insert(it) }
                snapshot.members.forEach { db.memberDao().insert(it) }
                snapshot.currencies.forEach { db.currencyDao().insert(it) }
                snapshot.budgets.forEach { db.budgetDao().insert(it) }
                snapshot.details.forEach { db.detailDao().insert(it) }
                snapshot.deletedDetails.forEach { db.detailDao().insert(it) }
                snapshot.locations.forEach { db.locationDao().insert(it) }
                snapshot.linkGroups.forEach { db.detailLinkDao().insert(it) }
                snapshot.config?.let { db.configDao().save(it) }
                snapshot.appConfig.forEach { db.appConfigDao().put(it) }
                snapshot.summaries.forEach { db.chartSummaryDao().put(it) }
                snapshot.importTypeMaps.forEach { db.importTypeMapDao().put(it) }
                // v7：导入批次历史（原版整库备份自带 ImportBillEntity）
                if (snapshot.version >= 7) snapshot.importBatches.forEach { db.importBatchDao().put(it) }
                // v6：周期任务、类别记忆、自动记账映射与草稿
                snapshot.cycles.forEach { db.cycleDao().insert(it) }
                snapshot.typeMaps.forEach { db.typeMapDao().put(it) }
                snapshot.autoTypeMaps.forEach { db.autoDao().putTypeMap(it) }
                snapshot.autoAccountMaps.forEach { db.autoDao().putAccountMap(it) }
                snapshot.autoBookMaps.forEach { db.autoDao().putBookMap(it) }
                snapshot.autoMemberMaps.forEach { db.autoDao().putMemberMap(it) }
                snapshot.autoRemarkMaps.forEach { db.autoDao().putRemarkMapForRestore(it) }
                snapshot.autoShopMaps.forEach { db.autoDao().putShopMap(it) }
                snapshot.autoTagMaps.forEach { db.autoDao().putTagMap(it) }
                snapshot.autoDrafts.forEach { db.autoDao().putDraft(it) }
            }
            // 恢复后刷新桌面小组件（原版恢复完同样会调 AppWidget.b()）
            dev.shoreninth.rine.appwidget.AppWidgetRefresher.refresh(context)
            // 通知界面重建：首页/账户/报表/明细都在 onResume 读库，原版这里发的是全局刷新事件
            try {
                context.sendBroadcast(Intent(ACTION_DATA_RESTORED).setPackage(context.packageName))
            } catch (t: Throwable) {
                // 广播失败不影响恢复结果
            }
        }
    }
}
