package dev.shoreninth.rine.transfer

import android.content.Context
import dev.shoreninth.rine.transfer.backup.BackupActivity
import dev.shoreninth.rine.transfer.backup.BackupScheduler
import dev.shoreninth.rine.transfer.webdav.WebDavSettingActivity

/**
 * 本模块对外入口（给 Lead / 首页 / 抽屉调用）。
 *
 * 典型接线：
 * - 抽屉「导入导出」→ [openImportExport]（默认停在「账单导入」）；快捷入口「导出」「导入」→ [openExport] / [openImport]
 * - 抽屉「备份」→ [openBackup]；备份页里的云盘配置 → [openWebDavSetting]
 * - 启动页调用 [setupAutoBackup]：按设置项排下一次自动备份（单次任务 + 完成后自排，见 BackupScheduler）
 *
 * 原版只有 ExportImportHomeActivity 一个页面（两个 Tab），这里不再单独开「导出」「导入」页，
 * 仅切换默认 Tab，保持与原版一致的入口数量与 Tab 顺序。
 */
object TransferEntry {

    /** 账单导入与导出（两个 Tab，默认「账单导入」）。 */
    fun openImportExport(context: Context) {
        ExportImportActivity.start(context, ExportImportActivity.TAB_IMPORT)
    }

    /** 账单导入与导出，并停在「账单导出」Tab。 */
    fun openExport(context: Context) {
        ExportImportActivity.start(context, ExportImportActivity.TAB_EXPORT)
    }

    /** 账单导入与导出，并停在「账单导入」Tab。 */
    fun openImport(context: Context) {
        ExportImportActivity.start(context, ExportImportActivity.TAB_IMPORT)
    }

    /** 数据备份与恢复。 */
    fun openBackup(context: Context) {
        BackupActivity.start(context)
    }

    /** 云盘（WebDAV / 坚果云）配置。 */
    fun openWebDavSetting(context: Context, jgy: Boolean = false) {
        WebDavSettingActivity.start(context, jgy)
    }

    /** 注册自动备份周期任务（幂等，可在每次启动时调用）。 */
    fun setupAutoBackup(context: Context) {
        BackupScheduler.setup(context)
    }
}
