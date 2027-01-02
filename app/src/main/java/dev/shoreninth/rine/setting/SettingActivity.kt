package dev.shoreninth.rine.setting

import android.content.Intent
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.shoreninth.rine.R
import dev.shoreninth.rine.ui.MenuGlyph
import androidx.compose.ui.unit.dp
import dev.shoreninth.rine.BuildConfig
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.transfer.TransferEntry
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SmallTitle
import dev.shoreninth.rine.ui.WindowDropdownPreference

class SettingActivity : LedgerPage() {
    private fun open(activity: Class<*>) = startActivity(Intent(this, activity))

    @Composable
    override fun Content() {
        val settings = Settings.get(this)
        var mode by remember { mutableIntStateOf(settings.themeMode.coerceIn(0, 2)) }
        val group = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)
        val blue = Color(0xFF2975F4)
        val iris = Color(0xFF7764DF)
        val teal = Color(0xFF0DA38B)
        val coral = Color(0xFFEB704F)
        val slate = Color(0xFF607493)
        Page("设置") {
            item {
                LedgerCard(Modifier.padding(12.dp)) {
                    // 窗口级下拉框：不依赖 Miuix Scaffold 的弹层宿主，适配 M3 页面骨架。
                    WindowDropdownPreference(title = "外观模式",
                        startAction = { MenuGlyph(R.drawable.ic_ui_moon, iris) },
                        items = listOf("跟随系统", "浅色", "深色"), selectedIndex = mode,
                        onSelectedIndexChange = {
                            mode = it
                            settings.themeMode = it
                            settings.applyNightMode()
                        })
                    ArrowPreference(title = "主题与显示", startAction = { MenuGlyph(R.drawable.ic_ui_palette, coral) },
                        onClick = { open(ThemeSettingActivity::class.java) })
                    ArrowPreference(title = "自定义首页", startAction = { MenuGlyph(R.drawable.ic_ui_home, blue) },
                        onClick = { open(HomeSettingActivity::class.java) })
                }
            }
            item {
                SmallTitle("账本")
                LedgerCard(group) {
                    ArrowPreference(title = "账本管理", startAction = { MenuGlyph(R.drawable.ic_ui_book, blue) },
                        onClick = { open(BookSettingActivity::class.java) })
                    ArrowPreference(title = "记账设置", startAction = { MenuGlyph(R.drawable.ic_ui_edit, teal) },
                        onClick = { open(CreateSettingActivity::class.java) })
                    ArrowPreference(title = "报表与统计", startAction = { MenuGlyph(R.drawable.ic_ui_stats, iris) },
                        onClick = { open(ChartSettingActivity::class.java) })
                    ArrowPreference(title = "通知与提醒", startAction = { MenuGlyph(R.drawable.ic_ui_bell, coral) },
                        onClick = { open(NotifySettingActivity::class.java) })
                }
            }
            item {
                SmallTitle("数据与隐私")
                LedgerCard(group) {
                    ArrowPreference(title = "账单导入与导出", startAction = { MenuGlyph(R.drawable.ic_ui_archive, blue) },
                        onClick = { TransferEntry.openImportExport(this@SettingActivity) })
                    ArrowPreference(title = "数据备份与恢复", startAction = { MenuGlyph(R.drawable.ic_ui_cloud, teal) },
                        onClick = { TransferEntry.openBackup(this@SettingActivity) })
                    ArrowPreference(title = "应用锁", startAction = { MenuGlyph(R.drawable.ic_ui_lock, slate) },
                        onClick = { open(PrivacySettingActivity::class.java) })
                }
            }
            item {
                LedgerCard(group) {
                    ArrowPreference(title = "扩展功能", startAction = { MenuGlyph(R.drawable.ic_ui_grid, slate) },
                        onClick = { open(MoreSettingActivity::class.java) })
                    ArrowPreference(title = "关于 Rine", startAction = { MenuGlyph(R.drawable.ic_ui_info, blue) },
                        summary = "Rine  " + BuildConfig.VERSION_NAME,
                        onClick = { open(AboutActivity::class.java) })
                }
            }
        }
    }
}
