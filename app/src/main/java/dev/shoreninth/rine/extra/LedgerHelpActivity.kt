package dev.shoreninth.rine.extra

import android.content.Intent
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import dev.shoreninth.rine.transfer.TransferEntry
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SmallTitle

class LedgerHelpActivity : LedgerPage() {
    @Composable
    override fun Content() {
        val group = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)
        Page("使用帮助") {
            item {
                SmallTitle("Rine")
                LedgerCard(group) {
                    ArrowPreference(title = "记一笔",
                        summary = "点首页的加号，选择收支类型和分类，输入金额后保存。点左上角账本名可切换账本。",
                        onClick = { startActivity(Intent(this@LedgerHelpActivity, DetailCreateActivity::class.java)) })
                }
            }
            item {
                SmallTitle("迁移账单")
                LedgerCard(group) {
                    ArrowPreference(title = "导入 .lch 备份",
                        summary = "打开「账单导入」，选择 .lch 备份后会自动解密并预览。核对账本和笔数后确认导入。",
                        onClick = { TransferEntry.openImport(this@LedgerHelpActivity) })
                    ArrowPreference(title = "导入或导出表格",
                        summary = "导入微信、支付宝或其他来源的账单时，先选对应来源和目标账本。",
                        onClick = { TransferEntry.openImportExport(this@LedgerHelpActivity) })
                }
            }
            item {
                SmallTitle("数据管理")
                LedgerCard(group) {
                    ArrowPreference(title = "备份与恢复",
                        summary = "点「立即备份」保存 Rine 数据。换机前将备份复制到新设备，或在两台设备上设置同一云盘。",
                        onClick = { TransferEntry.openBackup(this@LedgerHelpActivity) })
                    ArrowPreference(title = "使用手册",
                        summary = "搜索自动记账、银行卡、日历和备份等功能的使用方法。",
                        onClick = { HelpActivity.start(this@LedgerHelpActivity, "file:///android_asset/support/index.html") })
                }
            }
        }
    }
}
