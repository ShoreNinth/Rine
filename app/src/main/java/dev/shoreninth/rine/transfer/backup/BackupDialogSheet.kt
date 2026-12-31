package dev.shoreninth.rine.transfer.backup

import dev.shoreninth.rine.ui.showLedgerMessage
import android.content.Context
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.shoreninth.rine.ui.LedgerTheme
import dev.shoreninth.rine.ui.LedgerSegments
import dev.shoreninth.rine.R
import dev.shoreninth.rine.databinding.BackupDialogBinding
import dev.shoreninth.rine.databinding.BackupImportDialogBinding
import dev.shoreninth.rine.extra.HelpActivity
import dev.shoreninth.rine.transfer.TransferPrefs
import dev.shoreninth.rine.transfer.TransferUi
import dev.shoreninth.rine.transfer.webdav.WebDavSettingActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 「备份与恢复」底部弹窗（原版 setting/backup/BackupDialog + backup_dialog.xml）。
 *
 * 两个入口共用：
 * - 首页工具栏备份按钮 / 下拉「备份」：show(context, showMenu = true)，顶栏带
 *   「备份到本地 / 备份到云盘 / 备份管理」三个菜单项；
 * - 备份页底部「恢复数据」：show(context)，顶栏只留返回。
 *   （原版 BackupDialog.mShowMenu = false 时同样清空 menu。）
 *
 * 底栏两个 Tab（本地 / 云盘）都复用了 [BackupImportDialogBinding]：列表点击=恢复、长按=删除，
 * 与原版 BackupFragment 一致。弹窗是整屏高（原版 heightMatchParent() = true）。
 */
object BackupDialogSheet {

    fun show(context: Context, showMenu: Boolean = false, initialTab: Int = 0) {
        Sheet(context, showMenu, initialTab).open()
    }

    private class Sheet(
        private val context: Context,
        private val showMenu: Boolean,
        private val initialTab: Int
    ) {

        private val dialog = BottomSheetDialog(context)
        private val binding = BackupDialogBinding.inflate(LayoutInflater.from(context))
        private val prefs = TransferPrefs.get(context)
        private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
        private val local =
            BackupImportDialogBinding.inflate(LayoutInflater.from(context), binding.contentView, false)
        private val web =
            BackupImportDialogBinding.inflate(LayoutInflater.from(context), binding.contentView, false)
        private var progress: AlertDialog? = null
        private var busy = false

        fun open() {
            dialog.setContentView(binding.root)
            binding.toolbar.setNavigationOnClickListener { dialog.dismiss() }
            if (showMenu) {
                binding.toolbar.setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        R.id.action_backup_local -> {
                            backupLocal()
                            true
                        }
                        R.id.action_backup_web -> {
                            backupCloud()
                            true
                        }
                        R.id.action_manage -> {
                            dialog.dismiss()
                            BackupActivity.start(context)
                            true
                        }
                        else -> false
                    }
                }
            } else {
                binding.toolbar.menu.clear()
            }

            binding.contentView.addView(local.root)
            binding.contentView.addView(web.root)
            web.root.visibility = View.GONE

            val selected = mutableIntStateOf(initialTab.coerceIn(0, 1))
            val labels = listOf(context.getString(R.string.setting_backup_import_local),
                context.getString(R.string.setting_backup_import_web))
            fun select(index: Int) {
                selected.intValue = index
                local.root.visibility = if (index == 0) View.VISIBLE else View.GONE
                web.root.visibility = if (index == 1) View.VISIBLE else View.GONE
                if (index == 0) loadLocal() else loadCloud()
            }
            binding.tabs.setContent {
                LedgerTheme {
                    LedgerSegments(labels, selected.intValue, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        onSelect = ::select)
                }
            }
            select(selected.intValue)

            dialog.setOnShowListener {
                val bottomSheet = dialog.findViewById<View>(
                    com.google.android.material.R.id.design_bottom_sheet
                ) ?: return@setOnShowListener
                val screenHeight = context.resources.displayMetrics.heightPixels
                val lp = bottomSheet.layoutParams
                lp.height = screenHeight
                bottomSheet.layoutParams = lp
                val behavior = BottomSheetBehavior.from(bottomSheet)
                behavior.skipCollapsed = true
                behavior.peekHeight = screenHeight
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                bottomSheet.requestLayout()
            }
            dialog.setOnDismissListener {
                // 确认恢复时先 dismiss 弹窗再启动任务（原版同样先关弹窗）。
                // 若在这里无条件 cancel，恢复协程会被直接丢弃：点「确定」后既没有进度框结果，
                // 也没有成功/失败提示，数据保持原样。任务进行中时保留 scope 与进度框。
                if (busy) return@setOnDismissListener
                scope.cancel()
                progress?.dismiss()
                progress = null
            }
            dialog.show()
        }

        // ---------------- 备份 ----------------

        private fun backupLocal() {
            if (busy) return
            busy = true
            showProgress(R.string.setting_backup_exporting)
            scope.launch {
                val file = try {
                    withContext(Dispatchers.IO) {
                        // 走 LocalBackupStore 的统一写入：用户指定了 SAF 目录就写那里
                        val name = LocalBackupStore.writeBackup(context, BackupManager(context))
                        if (name != null && prefs.autoManageBackups) LocalBackupStore.prune(context)
                        name
                    }
                } catch (e: Exception) {
                    null
                }
                busy = false
                hideProgress()
                if (file == null) {
                    TransferUi.toast(context, context.getString(R.string.setting_backup_export_failure))
                } else {
                    prefs.lastBackupTime = System.currentTimeMillis()
                    prefs.lastBackupFile = file
                    TransferUi.toast(context, context.getString(R.string.setting_backup_export_success))
                    // 手动备份后重排下一次自动备份，别让它在已经备份过之后马上又跑一次
                    BackupScheduler.setup(context)
                    dialog.dismiss()
                }
            }
        }

        private fun backupCloud() {
            if (busy) return
            if (!WebDavBackupStore.isConfigured(context)) {
                dialog.dismiss()
                TransferUi.toast(context, context.getString(R.string.backup_web_no_login))
                WebDavSettingActivity.start(context, false)
                return
            }
            if (prefs.backupWifiOnly && !WebDavBackupStore.isWifiConnected(context)) {
                TransferUi.toast(context, context.getString(R.string.setting_backup_export_auto_wifi))
                return
            }
            busy = true
            showProgress(R.string.setting_backup_uploading)
            scope.launch {
                val name = try {
                    withContext(Dispatchers.IO) { WebDavBackupStore.backup(context) }
                } catch (e: Exception) {
                    null
                }
                busy = false
                hideProgress()
                if (name == null) {
                    TransferUi.toast(context, context.getString(R.string.setting_backup_get_failure))
                } else {
                    TransferUi.toast(context, context.getString(R.string.setting_backup_web_export_success))
                    BackupScheduler.setup(context)
                    dialog.dismiss()
                }
            }
        }

        // ---------------- 恢复 ----------------

        private fun loadLocal() {
            // SAF 目录与默认目录统一成 name + 时间；大小在 SAF 下取不到，传 0
            val files = LocalBackupStore.listNamed(context)
            local.rvList.layoutManager = LinearLayoutManager(context)
            local.rvList.setHasFixedSize(true)
            local.rvList.setEmptyView(local.emptyView)
            local.rvList.adapter = BackupFileAdapter(
                items = files.map { (name, modified) ->
                    BackupFileItem(name, name, 0L, modified)
                },
                onRestore = { item ->
                    val path = item.path
                    if (path != null && path.endsWith(".lch", ignoreCase = true)) {
                        restoreLocal(path)
                    } else {
                        // 原版 `setting/backup/e.java:37`：文件明细数为 0 时用 backup_web_import_msg2 警告。
                        scope.launch {
                            val blank = try {
                                withContext(Dispatchers.IO) {
                                    LocalBackupStore.openInput(context, item.name)?.use {
                                        BackupManager(context).read(it).detailCount == 0
                                    }
                                }
                            } catch (e: Exception) {
                                null
                            }
                            confirmRestore(item.name, blank == true) {
                                // 先由 restoreLocal 置 busy 并关弹窗：关闭时若 busy 为 false，
                                // setOnDismissListener 会把恢复协程一起取消。
                                restoreLocal(item.name)
                            }
                        }
                    }
                },
                onDelete = { item ->
                    confirmDelete(item.name) {
                        LocalBackupStore.delete(context, item.name)
                        TransferUi.toast(context, context.getString(R.string.recycle_delete_success))
                        loadLocal()
                    }
                }
            )
            if (files.isEmpty()) {
                local.emptyView.visibility = View.VISIBLE
                if (LocalBackupStore.safDir(context) != null) {
                    local.tvEmpty.setText(R.string.backup_web_empty_local2)
                    local.btnEmpty.visibility = View.VISIBLE
                    local.btnEmpty.setText(R.string.backup_web_empty_local_tip)
                    local.btnEmpty.setOnClickListener { HelpActivity.start(context, LOCAL_HELP_URL) }
                } else {
                    local.tvEmpty.setText(R.string.backup_web_empty_local2)
                    local.btnEmpty.visibility = View.VISIBLE
                    local.btnEmpty.text = "选择备份目录"
                    local.btnEmpty.setOnClickListener { requestLocalPermission() }
                }
            } else {
                local.emptyView.visibility = View.GONE
            }
        }

        /** 原版 onClickPermission()：权限提示弹窗，确认后申请存储权限（本工程走 SAF 目录授权）。 */
        private fun requestLocalPermission() {
            context.showLedgerMessage(context.getText(R.string.permission_tip_title),
                context.getText(R.string.setting_import_permission_tip),
                context.getText(R.string.tip_confirm)) { launchSafPicker() }
        }

        private fun launchSafPicker() {
            val activity = context as? androidx.activity.ComponentActivity
            if (activity == null) {
                TransferUi.toast(context, context.getString(R.string.setting_backup_export_failure))
                return
            }
            lateinit var launcher: androidx.activity.result.ActivityResultLauncher<android.net.Uri?>
            launcher = activity.activityResultRegistry.register(
                "backup_saf_dir_" + System.nanoTime(),
                androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                launcher.unregister()
                if (uri != null) {
                    if (LocalBackupStore.setSafDir(context, uri)) {
                        TransferUi.toast(context, context.getString(R.string.save_success))
                        loadLocal()
                    } else {
                        TransferUi.toast(context, context.getString(R.string.setting_backup_export_failure))
                    }
                }
            }
            try {
                launcher.launch(null)
            } catch (e: Exception) {
                launcher.unregister()
                TransferUi.toast(context, context.getString(R.string.setting_backup_export_failure))
            }
        }

        private fun loadCloud() {
            if (!WebDavBackupStore.isConfigured(context)) {
                web.rvList.adapter = null
                web.emptyView.visibility = View.VISIBLE
                web.tvEmpty.setText(R.string.backup_web_empty)
                web.btnEmpty.visibility = View.VISIBLE
                web.btnEmpty.setText(R.string.backup_web_login_label)
                web.btnEmpty.setOnClickListener {
                    dialog.dismiss()
                    WebDavSettingActivity.start(context, false)
                }
                return
            }
            web.emptyView.visibility = View.GONE
            web.rvList.layoutManager = LinearLayoutManager(context)
            web.rvList.setHasFixedSize(true)
            web.rvList.setEmptyView(web.emptyView)
            scope.launch {
                val files = try {
                    withContext(Dispatchers.IO) { WebDavBackupStore.list(context) }
                } catch (e: Exception) {
                    emptyList()
                }
                web.rvList.adapter = BackupFileAdapter(
                    items = files,
                    onRestore = { item ->
                        confirmRestore(item.name) {
                            restoreCloud(item.name)
                        }
                    },
                    onDelete = { item ->
                        confirmDelete(item.name) {
                            deleteCloud(item.name)
                        }
                    }
                )
                if (files.isEmpty()) {
                    web.emptyView.visibility = View.VISIBLE
                    web.tvEmpty.setText(R.string.backup_web_empty2)
                    web.btnEmpty.visibility = View.GONE
                } else {
                    web.emptyView.visibility = View.GONE
                }
            }
        }

        private fun restoreLocal(name: String) {
            if (name.endsWith(".lch", ignoreCase = true)) {
                dialog.dismiss()
                dev.shoreninth.rine.transfer.lch.LchImportActivity.start(context, local = name)
                return
            }
            android.util.Log.i("XxBackup", "restoreLocal start: $name busy=$busy")
            if (busy) return
            busy = true
            dialog.dismiss()
            showProgress(R.string.setting_backup_importing)
            scope.launch {
                val error = try {
                    withContext(Dispatchers.IO) { BackupManager(context).restoreByName(name) }
                    null
                } catch (e: Exception) {
                    android.util.Log.w("XxBackup", "restore failed: $name", e)
                    e.message?.takeIf { it.isNotBlank() }
                        ?: context.getString(R.string.setting_backup_import_failure)
                }
                busy = false
                hideProgress()
                TransferUi.toast(
                    context,
                    error ?: context.getString(R.string.setting_backup_import_success)
                )
            }
        }

        private fun restoreCloud(name: String) {
            if (busy) return
            busy = true
            dialog.dismiss()
            showProgress(R.string.setting_backup_importing)
            scope.launch {
                val error = try {
                    withContext(Dispatchers.IO) { WebDavBackupStore.restore(context, name) }
                    null
                } catch (e: Exception) {
                    android.util.Log.w("XxBackup", "restore from cloud failed: $name", e)
                    e.message?.takeIf { it.isNotBlank() }
                        ?: context.getString(R.string.setting_backup_import_failure)
                }
                busy = false
                hideProgress()
                TransferUi.toast(
                    context,
                    error ?: context.getString(R.string.setting_backup_import_success)
                )
            }
        }

        private fun deleteCloud(name: String) {
            scope.launch {
                val ok = try {
                    withContext(Dispatchers.IO) { WebDavBackupStore.delete(context, name) }
                    true
                } catch (e: Exception) {
                    false
                }
                TransferUi.toast(
                    context,
                    context.getString(
                        if (ok) R.string.recycle_delete_success else R.string.backup_web_delete_failure
                    )
                )
                if (ok) loadCloud()
            }
        }

        // ---------------- 通用 ----------------

        private fun confirmRestore(name: String, blank: Boolean = false, action: () -> Unit) {
            context.showLedgerMessage(context.getText(R.string.setting_backup_import),
                context.getString(
                    if (blank) R.string.backup_web_import_msg2 else R.string.backup_web_import_msg,
                    name
                )) { action() }
        }

        private fun confirmDelete(name: String, action: () -> Unit) {
            context.showLedgerMessage(context.getText(R.string.action_delete),
                context.getString(R.string.backup_web_delete_msg, name),
                context.getText(R.string.action_delete)) { action() }
        }

        private fun showProgress(messageRes: Int) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val pad = dp(20)
                setPadding(pad, pad, pad, pad)
            }
            row.addView(
                ProgressBar(context).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
                }
            )
            row.addView(
                TextView(context).apply {
                    text = context.getString(messageRes)
                    setPadding(dp(16), 0, 0, 0)
                },
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
            progress = MaterialAlertDialogBuilder(context)
                .setView(row)
                .setCancelable(false)
                .create()
            progress?.show()
        }

        private fun hideProgress() {
            progress?.dismiss()
            progress = null
        }

        private fun dp(value: Int): Int =
            (value * context.resources.displayMetrics.density).toInt()

        private companion object {
            const val HELP_URL = "file:///android_asset/support/backup/index.html"
            const val LOCAL_HELP_URL = "file:///android_asset/support/backup/1.html"
        }
    }
}
