package dev.shoreninth.rine.transfer.backup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.runBlocking

/**
 * 仅 debug：用 adb 广播触发一次真实的数据恢复，走的是备份弹窗「恢复数据」同一个
 * [BackupManager.restoreFromFile]，便于在没有 UI 交互的条件下验证恢复结果与首页刷新。
 *
 * adb shell am broadcast -a dev.shoreninth.rine.action.TEST_RESTORE \
 *   -n dev.shoreninth.rine/dev.shoreninth.rine.transfer.backup.BackupTestReceiver
 *
 * 可选 --es name <备份文件名>；留空时取本地最新一份备份。
 */
class BackupTestReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                if (intent.action == ACTION_BACKUP) {
                    // 触发一次真实备份，并把快照里各表条数打到日志（验证新表是否进快照）
                    val snapshot = runBlocking {
                        BackupManager(app).backupToFile(
                            java.io.File(app.getExternalFilesDir(null), "数据备份/debug_probe.xxjzbak")
                        )
                    }
                    Log.i(
                        TAG,
                        "备份完成 details=" + snapshot.detailCount +
                            " rules=" + snapshot.importTypeMaps.size +
                            " summaries=" + snapshot.summaries.size +
                            " appConfig=" + snapshot.appConfig.size +
                            " version=" + snapshot.version
                    )
                    return@Thread
                }
                val name = intent.getStringExtra(EXTRA_NAME)
                val file = if (name.isNullOrBlank()) {
                    LocalBackupStore.list(app).firstOrNull()
                } else {
                    LocalBackupStore.list(app).firstOrNull { it.name == name }
                }
                if (file == null || !file.isFile) {
                    Log.w(TAG, "恢复失败：找不到备份文件 name=" + name)
                    return@Thread
                }
                Log.i(TAG, "开始恢复 " + file.name + " (" + file.length() + " B)")
                runBlocking { BackupManager(app).restoreFromFile(file) }
                Log.i(TAG, "恢复完成 " + file.name)
            } catch (e: Exception) {
                Log.e(TAG, "恢复异常", e)
            } finally {
                pending.finish()
            }
        }.start()
    }

    companion object {
        private const val TAG = "XxRestore"
        private const val EXTRA_NAME = "name"

        /** 触发一次真实备份并打印快照内容（验证 import_type_map 等新表是否进快照）。 */
        const val ACTION_BACKUP = "dev.shoreninth.rine.action.TEST_BACKUP"
    }
}
