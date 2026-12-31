package dev.shoreninth.rine.transfer

import android.content.Context
import android.content.SharedPreferences

/**
 * 导入 / 导出 / 备份模块的本地配置。
 *
 * 说明：本模块不修改 core/Settings.kt（属于其他包），因此自建一份 SharedPreferences，
 * 键名对齐原版 4.0.8 的 x9/d 存取点（auto_backup、backup_hour、last_backup_time …）。
 */
class TransferPrefs private constructor(private val sp: SharedPreferences) {

    // ---------------- 导出 ----------------

    /** 导出格式：0=xls（原版），1=csv。 */
    var exportFormat: Int
        get() = sp.getInt(KEY_EXPORT_FORMAT, EXPORT_FORMAT_XLS)
        set(value) = sp.edit().putInt(KEY_EXPORT_FORMAT, value).apply()

    /** 导出配置 JSON（ExportConfig 序列化）。 */
    var exportConfigJson: String?
        get() = sp.getString(KEY_EXPORT_CONFIG, null)
        set(value) = sp.edit().putString(KEY_EXPORT_CONFIG, value).apply()

    /** 账单图片：0=不导出 1=嵌入Excel 2=导出至Zip（对齐原版 export_img_mode）。 */
    var exportImageMode: Int
        get() = sp.getInt(KEY_EXPORT_IMAGE_MODE, 0)
        set(value) = sp.edit().putInt(KEY_EXPORT_IMAGE_MODE, value).apply()

    /** 上一次导出保存的绝对路径（成功弹窗里展示）。 */
    var lastExportPath: String?
        get() = sp.getString(KEY_LAST_EXPORT_PATH, null)
        set(value) = sp.edit().putString(KEY_LAST_EXPORT_PATH, value).apply()

    // ---------------- 导入 ----------------

    /** 重复数据检测（同金额+同时间+同备注视为重复）。 */
    var importCheckDuplicate: Boolean
        get() = sp.getBoolean(KEY_IMPORT_DEDUPE, true)
        set(value) = sp.edit().putBoolean(KEY_IMPORT_DEDUPE, value).apply()

    /** 只导入支出与收入（对齐原版 import_only_type 选中态）。 */
    var importOnlySpeedingIncome: Boolean
        get() = sp.getBoolean(KEY_IMPORT_ONLY_SI, true)
        set(value) = sp.edit().putBoolean(KEY_IMPORT_ONLY_SI, value).apply()

    /** 最近一次使用的导入来源（ImportSource.ordinal）。 */
    var lastImportSource: Int
        get() = sp.getInt(KEY_LAST_IMPORT_SOURCE, 0)
        set(value) = sp.edit().putInt(KEY_LAST_IMPORT_SOURCE, value).apply()

    /** 导入批次记录 JSON（AppConfigDao 不可用时仍然有兜底，见 ImportBatchStore）。 */
    var importBatchesJson: String?
        get() = sp.getString(KEY_IMPORT_BATCHES, null)
        set(value) = sp.edit().putString(KEY_IMPORT_BATCHES, value).apply()

    // ---------------- 本地备份 ----------------

    /** 首页进入时自动本地备份。 */
    var autoBackupLocal: Boolean
        get() = sp.getBoolean(KEY_AUTO_BACKUP, false)
        set(value) = sp.edit().putBoolean(KEY_AUTO_BACKUP, value).apply()

    /** 自动备份间隔（小时，对齐原版 backup_hour 默认 12）。 */
    var backupHour: Int
        get() = sp.getInt(KEY_BACKUP_HOUR, 12)
        set(value) = sp.edit().putInt(KEY_BACKUP_HOUR, value.coerceIn(1, 24 * 7)).apply()

    /** 本机名称（备份文件名的一部分）。 */
    /** 用户通过 SAF 选定的备份目录（tree uri 字符串；空 = 用默认位置）。 */
    var backupDirUri: String?
        get() = sp.getString(KEY_BACKUP_DIR_URI, null)
        set(value) = sp.edit().putString(KEY_BACKUP_DIR_URI, value).apply()

    var deviceName: String
        get() = sp.getString(KEY_DEVICE_NAME, null) ?: defaultDeviceName()
        set(value) = sp.edit().putString(KEY_DEVICE_NAME, sanitize(value)).apply()

    /** 自动保留最近 N 份备份（对齐原版 backup_max_count 默认 50）。 */
    var backupMaxCount: Int
        get() = sp.getInt(KEY_BACKUP_MAX_COUNT, 50)
        set(value) = sp.edit().putInt(KEY_BACKUP_MAX_COUNT, value).apply()

    /** 最近一次本地备份完成时间。 */
    var lastBackupTime: Long
        get() = sp.getLong(KEY_LAST_BACKUP_TIME, 0L)
        set(value) = sp.edit().putLong(KEY_LAST_BACKUP_TIME, value).apply()

    /** 本地备份文件名（最近一次，用于「恢复数据」预选）。 */
    var lastBackupFile: String?
        get() = sp.getString(KEY_LAST_BACKUP_FILE, null)
        set(value) = sp.edit().putString(KEY_LAST_BACKUP_FILE, value).apply()

    // ---------------- 云备份（WebDAV） ----------------

    var autoBackupWeb: Boolean
        get() = sp.getBoolean(KEY_AUTO_BACKUP_WEB, false)
        set(value) = sp.edit().putBoolean(KEY_AUTO_BACKUP_WEB, value).apply()

    /** 快速同步开关（原版「多台设备共同记账」依赖厂商云同步 SDK，本工程只持久化该开关）。 */
    var quickSync: Boolean
        get() = sp.getBoolean(KEY_QUICK_SYNC, false)
        set(value) = sp.edit().putBoolean(KEY_QUICK_SYNC, value).apply()

    /** 仅 WiFi 时执行自动备份（对齐原版 auto_backup_web_wifi）。 */
    var backupWifiOnly: Boolean
        get() = sp.getBoolean(KEY_AUTO_BACKUP_WIFI, false)
        set(value) = sp.edit().putBoolean(KEY_AUTO_BACKUP_WIFI, value).apply()

    var lastBackupTimeWeb: Long
        get() = sp.getLong(KEY_LAST_BACKUP_TIME_WEB, 0L)
        set(value) = sp.edit().putLong(KEY_LAST_BACKUP_TIME_WEB, value).apply()

    /** 自动备份管理开关（关闭后提示手动清理）。 */
    var autoManageBackups: Boolean
        get() = sp.getBoolean(KEY_AUTO_MANAGE, true)
        set(value) = sp.edit().putBoolean(KEY_AUTO_MANAGE, value).apply()

    private fun defaultDeviceName(): String {
        val brand = android.os.Build.MANUFACTURER ?: ""
        val model = android.os.Build.MODEL ?: ""
        val name = (brand + model).trim()
        return sanitize(if (name.isEmpty()) "Android" else name)
    }

    companion object {
        const val EXPORT_FORMAT_XLS = 0
        const val EXPORT_FORMAT_CSV = 1

        private const val PREFS = "xxjz_transfer"

        private const val KEY_EXPORT_FORMAT = "export_format"
        private const val KEY_EXPORT_CONFIG = "export_config"
        private const val KEY_EXPORT_IMAGE_MODE = "export_img_mode"
        private const val KEY_LAST_EXPORT_PATH = "export_last_path"
        private const val KEY_IMPORT_DEDUPE = "import_check_duplicate"
        private const val KEY_IMPORT_ONLY_SI = "import_only_speeding_income"
        private const val KEY_LAST_IMPORT_SOURCE = "import_last_source"
        private const val KEY_IMPORT_BATCHES = "import_batches"
    private const val KEY_BACKUP_DIR_URI = "backup_dir_uri"
        private const val KEY_AUTO_BACKUP = "auto_backup"
        private const val KEY_BACKUP_HOUR = "backup_hour"
        private const val KEY_DEVICE_NAME = "backup_device_name"
        private const val KEY_BACKUP_MAX_COUNT = "backup_max_count"
        private const val KEY_LAST_BACKUP_TIME = "last_backup_time"
        private const val KEY_LAST_BACKUP_FILE = "last_backup_file"
        private const val KEY_QUICK_SYNC = "quick_sync"
        private const val KEY_AUTO_BACKUP_WEB = "auto_backup_web"
        private const val KEY_AUTO_BACKUP_WIFI = "auto_backup_web_wifi"
        private const val KEY_LAST_BACKUP_TIME_WEB = "last_backup_time_web"
        private const val KEY_AUTO_MANAGE = "backup_auto_manage"

        @Volatile
        private var instance: TransferPrefs? = null

        fun get(context: Context): TransferPrefs {
            return instance ?: synchronized(this) {
                instance ?: TransferPrefs(
                    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                ).also { instance = it }
            }
        }

        /** 去掉文件名的非法字符（对齐原版「请不要使用 \/:*?"| 等特殊字符」）。 */
        fun sanitize(name: String): String =
            name.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").trim().ifEmpty { "Android" }
    }
}
