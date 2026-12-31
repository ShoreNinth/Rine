package dev.shoreninth.rine.transfer.backup

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dev.shoreninth.rine.transfer.TransferPrefs
import dev.shoreninth.rine.transfer.webdav.WebDavClient
import dev.shoreninth.rine.transfer.webdav.WebDavConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 云盘（WebDAV）备份：复用 [BackupManager] 打包的 ZIP（数据 + 图片），上传到配置的远端目录。
 *
 * 规则对齐原版：
 * - 备份文件名与本地一致（OenTap_版本_本机_时间.oentapbak）
 * - 自动保留最近 N 份（读不到远端列表时跳过清理，不阻塞备份）
 * - 仅 WiFi / 时间间隔由调用方（[BackupActivity] / [BackupWorker]）决定
 */
object WebDavBackupStore {

    fun config(context: Context): WebDavConfig = WebDavConfig.load(context)

    fun isConfigured(context: Context): Boolean = config(context).isConfigured

    /** 是否满足「仅 WiFi」限制。 */
    fun isWifiConnected(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun shouldAutoBackup(context: Context): Boolean {
        val prefs = TransferPrefs.get(context)
        if (!prefs.autoBackupWeb) return false
        if (!isConfigured(context)) return false
        if (prefs.backupWifiOnly && !isWifiConnected(context)) return false
        val interval = prefs.backupHour.toLong() * 3600L * 1000L
        val last = prefs.lastBackupTimeWeb
        return last <= 0L || Math.abs(System.currentTimeMillis() - last) >= interval
    }

    /** 上传一次备份，返回远端文件名。 */
    suspend fun backup(context: Context): String = withContext(Dispatchers.IO) {
        val conf = config(context)
        if (!conf.isConfigured) throw IllegalStateException("请先配置云盘账号")
        val snapshot = BackupManager(context).createSnapshot()
        val bytes = BackupManager(context).toBytes(snapshot)
        val name = LocalBackupStore.newFileName(context)
        val client = WebDavClient(conf)
        try {
            client.testConnection()
        } catch (e: Exception) {
            client.ensureDirectory()
        }
        client.put(bytes, name)
        val prefs = TransferPrefs.get(context)
        prefs.lastBackupTimeWeb = System.currentTimeMillis()
        prefs.lastBackupFile = name
        pruneRemote(context, client, prefs.backupMaxCount)
        name
    }

    suspend fun list(context: Context): List<BackupFileItem> = withContext(Dispatchers.IO) {
        val conf = config(context)
        if (!conf.isConfigured) return@withContext emptyList()
        WebDavClient(conf).list()
            .filter { !it.directory && LocalBackupStore.isBackupFile(it.name) }
            .sortedByDescending { it.time }
            .map {
                BackupFileItem(
                    name = it.name,
                    path = null,
                    size = it.size,
                    time = it.time,
                    remotePath = it.name,
                    local = false
                )
            }
    }

    suspend fun restore(context: Context, name: String) = withContext(Dispatchers.IO) {
        val conf = config(context)
        if (!conf.isConfigured) throw IllegalStateException("请先配置云盘账号")
        val bytes = WebDavClient(conf).get(name)
        BackupManager(context).restoreFromBytes(bytes)
    }

    /** 删除远端某份备份。 */
    suspend fun delete(context: Context, name: String) = withContext(Dispatchers.IO) {
        val conf = config(context)
        if (!conf.isConfigured) throw IllegalStateException("请先配置云盘账号")
        WebDavClient(conf).delete(name)
    }

    private fun pruneRemote(context: Context, client: WebDavClient, maxCount: Int) {
        if (maxCount <= 0) return
        try {
            val files = client.list()
                .filter { !it.directory && it.name.endsWith(LocalBackupStore.EXT, ignoreCase = true) }
                .sortedByDescending { it.time }
            if (files.size <= maxCount) return
            files.drop(maxCount).forEach { item ->
                try {
                    client.delete(item.name)
                } catch (e: Exception) {
                    // 单个删除失败忽略
                }
            }
        } catch (e: Exception) {
            // 列表失败不影响备份结果
        }
    }
}
