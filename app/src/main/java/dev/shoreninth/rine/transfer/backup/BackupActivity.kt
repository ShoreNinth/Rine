package dev.shoreninth.rine.transfer.backup

import dev.shoreninth.rine.ui.inputLedgerText
import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.LedgerAction
import dev.shoreninth.rine.ui.showLedgerActions
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.core.util.InsetsUtils
import dev.shoreninth.rine.databinding.BackupActivityBinding
import dev.shoreninth.rine.extra.HelpActivity
import dev.shoreninth.rine.transfer.TransferPrefs
import dev.shoreninth.rine.transfer.TransferUi
import dev.shoreninth.rine.transfer.webdav.WebDavConfig
import dev.shoreninth.rine.transfer.webdav.WebDavSettingActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 数据备份与恢复（原版 `setting/backup/BackupActivity`，布局 backup_activity.xml）。
 *
 * 行项目与原版一一对应：
 * - 本地：「备份路径」卡片 + 「自动备份」开关
 * - 云盘：账号卡片（未配置 / 已配置 + 退出账号）+ 自动备份、快速同步、仅WiFi 三个开关
 * - 设置：「自动备份的时间间隔」「本机名称」「自动管理备份文件」+ 关闭自动管理的红色提示
 * - 底部「恢复数据 / 立即备份」：恢复打开原版底部弹窗（本地 / 云盘两个 Tab），备份弹「备份数据至本地 / 云盘」
 * - 标题栏问号菜单打开内置帮助页 support/backup/index.html
 */
class BackupActivity : XxSettingActivity() {

    private lateinit var binding: BackupActivityBinding
    private lateinit var prefs: TransferPrefs
    private var busy: Boolean = false

    override val useBottomBar: Boolean = true

    override fun initContentView() {
        binding = BackupActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        prefs = TransferPrefs.get(this)
        toolbar.title = getString(R.string.menu_backup)
        toolbar.inflateMenu(R.menu.common_action_menu_info_circle)
        toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_info) {
                HelpActivity.start(this, HELP_URL)
                true
            } else {
                false
            }
        }

        bottomBar.visibility = View.VISIBLE
        btnCancel.apply {
            setText(R.string.setting_backup_btn_import)
            visibility = View.VISIBLE
            setOnClickListener { showRestoreSheet() }
        }
        btnSave.apply {
            setText(R.string.setting_backup_btn_export)
            visibility = View.VISIBLE
            setOnClickListener { showBackupChoice() }
        }
        InsetsUtils.setNavigationBarPadding(bottomBar)

        bindLocal()
        bindCloud()
        bindSettings()
    }

    override fun onResume() {
        super.onResume()
        if (::prefs.isInitialized) bindCloud()
    }

    // ---------------- 本地 ----------------

    private fun bindLocal() {
        binding.switchLocalAuto.setCheckedWithoutAnim(prefs.autoBackupLocal)
        binding.switchLocalAuto.setOnCheckedChangeListener { _, checked ->
            prefs.autoBackupLocal = checked
            // 开关变化后重排下一次（关掉时会自动取消任务，见 BackupScheduler.nextDueTime）
            BackupScheduler.setup(this)
        }
        // 原版只展示固定目录；本工程允许用户用 SAF 指定公共目录（如 Documents/一点记/数据备份），
        // 这样卸载不丢备份、也能与原版备份放在同一处（transfer.md #10）。
        binding.tvLocalPath.setOnClickListener { showLocalPathDialog() }
    }

    /** 备份目录说明 + 「选择目录 / 恢复默认」两个动作（SAF 选目录）。 */
    private fun showLocalPathDialog() {
        val actions = buildList {
            add(LedgerAction(getString(R.string.backup_local_pick), R.drawable.ic_ui_archive, run = ::pickBackupDir))
            if (LocalBackupStore.usesSaf(this@BackupActivity)) {
                add(LedgerAction(getString(R.string.backup_local_reset), R.drawable.ic_ui_cycle) {
                    LocalBackupStore.clearSafDir(this@BackupActivity)
                })
            }
        }
        showLedgerActions(getString(R.string.setting_backup_export_local_path), actions, LocalBackupStore.displayPath(this))
    }

    private fun pickBackupDir() {
        try {
            startActivityForResult(
                android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT_TREE)
                    .addFlags(
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                            android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                    ),
                REQ_BACKUP_DIR
            )
        } catch (e: Exception) {
            toast(getString(R.string.setting_backup_export_failure))
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_BACKUP_DIR) return
        val uri = data?.data ?: return
        if (resultCode != android.app.Activity.RESULT_OK) return
        if (LocalBackupStore.setSafDir(this, uri)) {
            toast(getString(R.string.save_success))
        } else {
            toast(getString(R.string.setting_backup_export_failure))
        }
    }
    // ---------------- 云盘 ----------------

    /**
     * P1-23 对齐说明：原版云盘列表还包含阿里云盘、坚果云等第三方网盘；
     * 本版仅实现标准 WebDAV 协议（兼容坚果云 WebDAV），不接入各厂商私有 SDK，
     * 因此这里只展示 WebDAV 账号配置。
     */
    private fun bindCloud() {
        val config = WebDavConfig.load(this)
        val configured = WebDavBackupStore.isConfigured(this)
        binding.layoutAccountLogin.visibility = if (configured) View.VISIBLE else View.GONE
        binding.layoutAccountEmpty.visibility = if (configured) View.GONE else View.VISIBLE
        if (configured) {
            binding.tvAccount.text = config.username
            // 所有 WebDAV 账号统一使用一点记云同步图标。
            val iconRes = R.drawable.ic_ui_cloud
            val icon = androidx.core.content.ContextCompat.getDrawable(this, iconRes)
            icon?.setBounds(0, 0, icon.minimumWidth, icon.minimumHeight)
            binding.tvAccount.setCompoundDrawables(icon, null, null, null)
        }

        binding.layoutAccount.setOnClickListener {
            if (configured) showLogoutDialog(config) else WebDavSettingActivity.start(this, false)
        }
        binding.layoutAccountEmpty.setOnClickListener {
            WebDavSettingActivity.start(this, false)
        }

        binding.switchWebAuto.setCheckedWithoutAnim(prefs.autoBackupWeb)
        binding.switchWebAuto.setOnClickListener { onWebAutoClick() }
        binding.switchQuickSync.setCheckedWithoutAnim(prefs.quickSync)
        binding.switchQuickSync.setOnClickListener { onQuickSyncClick() }
        binding.ckbWifi.setCheckedWithoutAnim(prefs.backupWifiOnly)
        binding.ckbWifi.setOnCheckedChangeListener { _, checked -> prefs.backupWifiOnly = checked }
    }

    /** 自动备份（云盘）行：未配置先引导配置；已配置切换开关。 */
    private fun onWebAutoClick() {
        if (!WebDavBackupStore.isConfigured(this)) {
            TransferUi.toast(this, getString(R.string.backup_web_no_login))
            WebDavSettingActivity.start(this, false)
            return
        }
        val next = !prefs.autoBackupWeb
        prefs.autoBackupWeb = next
        binding.switchWebAuto.setCheckedWithoutAnim(next)
        BackupScheduler.setup(this)
    }

    /** 快速同步行：原版先弹使用须知，确认后才打开。 */
    private fun onQuickSyncClick() {
        if (prefs.quickSync) {
            prefs.quickSync = false
            binding.switchQuickSync.setCheckedWithoutAnim(false)
            return
        }
        showLedgerMessage(getText(R.string.setting_backup_quick_sync_tip_title),
            getText(R.string.setting_backup_quick_sync_tip),
            getText(R.string.setting_backup_quick_sync_btn)) {
            prefs.quickSync = true
            binding.switchQuickSync.setCheckedWithoutAnim(true)
        }
    }

    /** 已配置云盘：点账号卡片弹出「云盘信息 / 退出账号 / 复制信息」。 */
    private fun showLogoutDialog(config: WebDavConfig) {
        showLedgerMessage(getText(R.string.backup_logout),
            getString(R.string.backup_logout_msg, config.username),
            getText(R.string.backup_logout_btn),
            other = getText(R.string.backup_logout_copy), onOther = {
                copyAccount(config)
            }) {
            WebDavConfig.clear(this)
            prefs.autoBackupWeb = false
            prefs.quickSync = false
            BackupScheduler.setup(this)
            bindCloud()
        }
    }

    private fun copyAccount(config: WebDavConfig) {
        val text = config.username + "\n" + config.normalizedUrl()
        try {
            val manager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            manager.setPrimaryClip(ClipData.newPlainText(getString(R.string.backup_web_account_title), text))
            TransferUi.toast(this, getString(R.string.backup_web_account_title))
        } catch (e: Exception) {
            // 复制失败不影响退出账号
        }
    }

    // ---------------- 设置项 ----------------

    private fun bindSettings() {
        binding.tvHour.setText(getString(R.string.setting_backup_time_value, prefs.backupHour))
        binding.tvHour.setOnClickListener {
            val values = resources.getStringArray(R.array.setting_backup_hour)
            TransferUi.listPick(this, values.toList()) { which ->
                prefs.backupHour = values[which].toIntOrNull() ?: 12
                binding.tvHour.setText(getString(R.string.setting_backup_time_value, prefs.backupHour))
                // 间隔变了要按新间隔重排（原版 BackupService 每次触发时读设置项比较）
                BackupScheduler.setup(this)
            }
        }

        binding.tvDevice.setText(prefs.deviceName)
        binding.tvDevice.setOnClickListener { editDeviceName() }

        updateManageText()
        binding.ckbData.setOnClickListener {
            val values = resources.getStringArray(R.array.setting_backup_count)
            TransferUi.listPick(this, values.toList()) { which ->
                if (which >= values.size - 1) {
                    prefs.autoManageBackups = false
                } else {
                    prefs.autoManageBackups = true
                    prefs.backupMaxCount = 10 * (which + 1)
                    lifecycleScope.launch {
                        withContext(Dispatchers.IO) { LocalBackupStore.prune(this@BackupActivity) }
                    }
                }
                updateManageText()
            }
        }
    }

    private fun updateManageText() {
        binding.ckbData.setText(
            if (prefs.autoManageBackups) "保留" + prefs.backupMaxCount + "份" else "关闭"
        )
        binding.tvCloseManageTip.visibility = if (prefs.autoManageBackups) View.GONE else View.VISIBLE
    }

    private fun editDeviceName() {
        inputLedgerText(getText(R.string.setting_backup_device_name), prefs.deviceName,
            getText(R.string.setting_backup_device_name_hint), maxLength = 16) {
            prefs.deviceName = TransferPrefs.sanitize(it)
            binding.tvDevice.setText(prefs.deviceName)
        }
    }

    // ---------------- 备份 ----------------

    /** 原版：dialog.d.k(c.setting_backup_export) —— 「备份数据至本地 / 备份数据至云盘」。 */
    private fun showBackupChoice() {
        val items = resources.getStringArray(R.array.setting_backup_export)
        TransferUi.listPick(this, items.toList()) { which ->
            if (which == 0) {
                backupLocal()
            } else {
                if (!WebDavBackupStore.isConfigured(this)) {
                    TransferUi.toast(this, getString(R.string.backup_web_no_login))
                    WebDavSettingActivity.start(this, false)
                } else {
                    backupCloud()
                }
            }
        }
    }

    private fun backupLocal() {
        if (busy) return
        busy = true
        showLoadingDialog(R.string.setting_backup_exporting)
        lifecycleScope.launch {
            // 走 LocalBackupStore.writeBackup：用户设置了 SAF 目录时写入所选目录，
            // 否则退回默认目录；原版 `BackupViewModel` 也是先取用户选的目录再落盘。
            val name = try {
                withContext(Dispatchers.IO) {
                    val written = LocalBackupStore.writeBackup(
                        this@BackupActivity,
                        BackupManager(this@BackupActivity)
                    )
                    if (written != null && prefs.autoManageBackups) {
                        LocalBackupStore.prune(this@BackupActivity)
                    }
                    written
                }
            } catch (e: Exception) {
                null
            }
            busy = false
            dismissLoadingDialog()
            if (isFinishingOrDestroyed()) return@launch
            if (name == null) {
                TransferUi.toast(this@BackupActivity, getString(R.string.setting_backup_export_failure))
            } else {
                prefs.lastBackupTime = System.currentTimeMillis()
                prefs.lastBackupFile = name
                BackupScheduler.setup(this@BackupActivity)
                toast(getString(R.string.setting_backup_export_success))
            }
        }
    }

    private fun backupCloud() {
        if (busy) return
        if (prefs.backupWifiOnly && !WebDavBackupStore.isWifiConnected(this)) {
            toast(getString(R.string.setting_backup_export_auto_wifi))
            return
        }
        busy = true
        showLoadingDialog(R.string.setting_backup_uploading)
        lifecycleScope.launch {
            val name = try {
                withContext(Dispatchers.IO) { WebDavBackupStore.backup(this@BackupActivity) }
            } catch (e: Exception) {
                null
            }
            busy = false
            dismissLoadingDialog()
            if (isFinishingOrDestroyed()) return@launch
            if (name == null) {
                toast(getString(R.string.setting_backup_get_failure))
            } else {
                BackupScheduler.setup(this@BackupActivity)
                toast(getString(R.string.setting_backup_web_export_success))
            }
        }
    }

    // ---------------- 恢复（原版 BackupDialog：本地 / 云盘两个 Tab） ----------------

    /** 原版 BackupDialog：整屏底部弹窗，本地 / 云盘两个 Tab 列出备份文件。 */
    private fun showRestoreSheet(initialTab: Int = 0) {
        BackupDialogSheet.show(this, showMenu = false, initialTab = initialTab)
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val REQ_BACKUP_DIR = 2201
        private const val HELP_URL = "file:///android_asset/support/backup/index.html"

        fun start(context: Context) {
            val intent = android.content.Intent(context, BackupActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
