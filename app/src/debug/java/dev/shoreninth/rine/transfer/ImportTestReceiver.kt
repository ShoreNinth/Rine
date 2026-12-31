package dev.shoreninth.rine.transfer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.transfer.import.BillParser
import dev.shoreninth.rine.transfer.import.ImportAccountActivity
import dev.shoreninth.rine.transfer.import.ImportEngine
import dev.shoreninth.rine.transfer.import.ImportOptions
import dev.shoreninth.rine.transfer.import.ImportPreviewActivity
import dev.shoreninth.rine.transfer.import.ImportSession
import dev.shoreninth.rine.transfer.import.ImportSource
import dev.shoreninth.rine.transfer.import.TableReader
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * 仅 debug：把设备上的一份账单文件直接送进真实的解析 → 预览链路，便于自动化验证导入。
 *
 * adb shell am broadcast -a dev.shoreninth.rine.action.TEST_IMPORT \
 *   -n dev.shoreninth.rine/dev.shoreninth.rine.transfer.ImportTestReceiver \
 *   --es path /sdcard/Android/data/dev.shoreninth.rine/files/import_test.csv \
 *   --es source wechat --ez onlySi false
 *
 * 文件优先取 [EXTRA_PATH]，留空时用应用外部目录下的 import_test.csv。
 */
class ImportTestReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                val path = intent.getStringExtra(EXTRA_PATH)
                    ?: File(app.getExternalFilesDir(null), "import_test.csv").absolutePath
                val file = File(path)
                if (!file.exists()) {
                    android.util.Log.w(
                        TAG,
                        "文件不存在 path=" + path + " external=" + app.getExternalFilesDir(null)
                    )
                    return@Thread
                }
                android.util.Log.d(TAG, "解析 " + file.absolutePath + " size=" + file.length())
                val source = when (intent.getStringExtra(EXTRA_SOURCE)?.lowercase()) {
                    "alipay" -> ImportSource.ALIPAY
                    "xxjz" -> ImportSource.XXJZ
                    "custom" -> ImportSource.CUSTOM
                    "other" -> ImportSource.OTHER
                    else -> ImportSource.WECHAT
                }
                val onlySi = intent.getBooleanExtra(EXTRA_ONLY_SI, false)
                val tables = TableReader.readBytes(app, file.readBytes(), file.name)
                val parsed = BillParser.parse(source, file.name, tables, null)
                if (parsed.rows.isEmpty()) {
                    return@Thread
                }
                val db = AppDatabase.get(app)
                val books = runBlocking { db.accountBookDao().all() }
                val current = Settings.get(app).currentBookId
                val book = books.firstOrNull { it.id == current } ?: books.firstOrNull()
                val options = ImportOptions(
                    bookId = book?.id ?: 0L,
                    bookName = book?.name.orEmpty(),
                    onlySpeedingIncome = onlySi,
                    checkDuplicate = true
                )
                ImportSession.put(ImportSession.PendingImport(result = parsed, options = options))
                val needMapping = runBlocking { ImportEngine(db).needsAccountMapping(parsed, options.bookId) }
                android.util.Log.d(
                    TAG,
                    "解析完成 rows=" + parsed.rows.size + " needMapping=" + needMapping +
                        " accounts=" + parsed.accounts.size + " categories=" + parsed.categoryNames.size
                )
                parsed.rows.take(8).forEach { row ->
                    android.util.Log.d(
                        TAG,
                        "row type=" + row.detailType + " cat=" + row.categoryName + " item=" + row.itemName +
                            " account=" + row.accountName + " amount=" + row.amount
                    )
                }
                if (intent.getBooleanExtra(EXTRA_DIRECT, false)) {
                    // 直接落库（不弹预览页）：验证 ImportEngine 的分类解析与规则命中
                    val result = kotlinx.coroutines.runBlocking {
                        dev.shoreninth.rine.transfer.import.ImportEngine(db).run(app, parsed, options)
                    }
                    android.util.Log.d(
                        TAG,
                        "直接导入 success=" + result.success + " dup=" + result.duplicate +
                            " failed=" + result.failed
                    )
                    val rows = runBlocking { db.detailDao().listRange(options.bookId, 0L, Long.MAX_VALUE) }
                    rows.sortedByDescending { it.id }.take(8).forEach { d ->
                        android.util.Log.d(
                            TAG,
                            "DB id=" + d.id + " type=" + d.typeName + "/" + d.itemTypeName +
                                " amount=" + d.amount + " account=" + d.accountId +
                                " from=" + d.from + " sameImport=" + d.sameImport
                        )
                    }
                    return@Thread
                }
                if (needMapping) {
                    android.util.Log.d(TAG, "跳关联账户页")
                    ImportAccountActivity.start(app)
                } else {
                    android.util.Log.d(TAG, "跳预览页")
                    ImportPreviewActivity.start(app)
                }
            } catch (e: Exception) {
                android.util.Log.w(TAG, "测试导入失败", e)
            } finally {
                pending.finish()
            }
        }.start()
    }

    companion object {
        private const val TAG = "XxImportTest"
        const val EXTRA_PATH = "path"
        const val EXTRA_SOURCE = "source"
        const val EXTRA_ONLY_SI = "onlySi"

        /** --ez direct true：跳过预览页，直接落库并打印结果（验证分类解析）。 */
        const val EXTRA_DIRECT = "direct"
    }
}
