package dev.shoreninth.rine.transfer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.fragment.app.Fragment
import dev.shoreninth.rine.R
import dev.shoreninth.rine.transfer.export.ExportFragment
import dev.shoreninth.rine.transfer.import.ImportFragment
import dev.shoreninth.rine.transfer.import.ImportSession
import dev.shoreninth.rine.transfer.import.TableReader

/**
 * 账单导入与导出（原版 `setting/export/ExportImportHomeActivity`）。
 *
 * - Tab0「账单导入」= [ImportFragment]，Tab1「账单导出」= [ExportFragment]
 * - 默认 Tab 由 Intent 里的 int 参数 "init" 决定：0 = 导入（原版默认），1 = 导出
 * - [android:exported] = true：接收其它应用「分享 / 打开」的 csv、xls、xlsx 文件直接进入导入页
 *   （原版 Manifest 里的 ACTION_SEND / ACTION_VIEW intent-filter）。
 */
class ExportImportActivity : TransferTabsActivity() {

    override val pageTitleRes: Int = R.string.menu_export

    override fun buildTabs(): List<TabItem> = listOf(
        TabItem({ ImportFragment() as Fragment }, getString(R.string.setting_export_import)),
        TabItem({ ExportFragment() as Fragment }, getString(R.string.setting_export_export))
    )

    override val initialTabIndex: Int
        get() = intent?.getIntExtra(EXTRA_INIT, TAB_IMPORT) ?: TAB_IMPORT

    override fun initView(savedInstanceState: Bundle?) {
        super.initView(savedInstanceState)
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** 处理「分享 / 打开」进来的账单文件（原版 handleIntent / handleUri）。 */
    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        ImportSession.clearExternal()
        if (intent.getBooleanExtra(EXTRA_XLS, false)) {
            binding.viewpager.setCurrentItem(TAB_IMPORT, false)
            return
        }
        val uri: Uri = when (intent.action) {
            Intent.ACTION_SEND -> {
                intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                    ?: parcelableExtra(intent, Intent.EXTRA_STREAM)
            }
            Intent.ACTION_VIEW -> intent.data
            else -> null
        } ?: return
        if (uri.scheme != "content") return
        val name = TableReader.displayName(this, uri, "账单文件")
        if (name.endsWith(".lch", ignoreCase = true) || intent.type == "application/x-lch") {
            startActivity(Intent(this, dev.shoreninth.rine.startup.StartupActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                setDataAndType(uri, "application/x-lch")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
            finish()
            return
        }
        if (!isSupported(name)) {
            TransferUi.toast(this, getString(R.string.setting_import_file_error))
            return
        }
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) {
            // 不是持久授权也没关系，本次会话内仍可读
        }
        ImportSession.externalUri = uri
        ImportSession.externalName = name
        // 原版 onNewIntent：有外部账单时切到「导入」Tab
        if (binding.viewpager.currentItem != TAB_IMPORT) {
            binding.viewpager.setCurrentItem(TAB_IMPORT, false)
        }
    }

    private fun isSupported(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".csv") || lower.endsWith(".xls") || lower.endsWith(".xlsx") ||
            lower.endsWith(".txt")
    }

    @Suppress("DEPRECATION")
    private fun parcelableExtra(intent: Intent, key: String): Uri? {
        return try {
            intent.getParcelableExtra(key)
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        /** Tab 下标（与原版一致：0 = 导入，1 = 导出）。 */
        const val TAB_IMPORT = 0
        const val TAB_EXPORT = 1

        /** 原版 Intent extra "init"（int）。 */
        const val EXTRA_INIT = "init"
        const val EXTRA_XLS = "openXlsImport"

        /** 入口：[tabIndex] 决定打开后停在哪一页，默认「账单导入」。 */
        fun start(context: Context, tabIndex: Int = TAB_IMPORT) {
            val intent = Intent(context, ExportImportActivity::class.java)
            intent.putExtra(EXTRA_INIT, tabIndex)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
