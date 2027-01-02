package dev.shoreninth.rine.setting

import android.content.Intent
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutManagerCompat
import dev.shoreninth.rine.R
import dev.shoreninth.rine.appwidget.AppWidgetDataSettingActivity
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.applyRecentsSetting
import dev.shoreninth.rine.extra.HelpActivity
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SmallTitle
import dev.shoreninth.rine.ui.SwitchPreference

/**
 * 扩展功能（原版 com.cxincx.xxjz.setting.SettingMoreActivity，布局 setting_more_activity.xml）。
 *
 * 原版 initView：桌面小组件设置入口 / 创建「记一笔」快捷方式 / 隐藏后台开关 /
 * URL Scheme 开关 + 接口文档（asset support/scheme.html）。
 */
class MoreSettingActivity : LedgerPage() {

    private val settings by lazy { Settings.get(this) }
    private var removeRecent by mutableStateOf(false)
    private var enableScheme by mutableStateOf(false)

    override fun onStart() {
        super.onStart()
        removeRecent = settings.removeRecent
        enableScheme = settings.enableScheme
    }

    @Composable
    override fun Content() {
        Page(getString(R.string.setting_app_more)) {
            item {
                SmallTitle(getString(R.string.setting_app_title))
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    // 原版 tvAppWidget -> AppWidgetDataSettingActivity
                    ArrowPreference(
                        title = getString(R.string.setting_app_widget),
                        summary = "在桌面上长按可添加小组件",
                        onClick = { startActivity(Intent(this@MoreSettingActivity, AppWidgetDataSettingActivity::class.java)) }
                    )
                    ArrowPreference(
                        title = getString(R.string.setting_shortcut),
                        onClick = { requestPinShortcut() }
                    )
                    SwitchPreference(
                        checked = removeRecent,
                        onCheckedChange = {
                            removeRecent = it
                            settings.removeRecent = it
                            applyRecentsSetting()
                        },
                        title = getString(R.string.auto_remove_recent),
                        summary = getString(R.string.auto_remove_recent_sub)
                    )
                }
            }
            item {
                SmallTitle("接口")
                LedgerCard(Modifier.padding(horizontal = 12.dp)) {
                    SwitchPreference(
                        checked = enableScheme,
                        onCheckedChange = {
                            enableScheme = it
                            settings.enableScheme = it
                        },
                        title = getString(R.string.scheme2),
                        summary = getString(R.string.scheme_sub)
                    )
                    // 原版 tvSchemeDoc -> HelpActivity.start(asset support/scheme.html)
                    ArrowPreference(
                        title = getString(R.string.scheme_doc),
                        onClick = { HelpActivity.start(this@MoreSettingActivity, SCHEME_DOC_URL) }
                    )
                }
            }
        }
    }

    /** 创建「记一笔」桌面快捷方式（原版 c1 case 2）。 */
    private fun requestPinShortcut() {
        val supported = try {
            ShortcutManagerCompat.isRequestPinShortcutSupported(this)
        } catch (e: Exception) {
            false
        }
        if (!supported) {
            SettingNav.toast(this, getString(R.string.setting_shortcut_failure))
            return
        }
        var ok = false
        try {
            // 原版 detail/widget/c.java：id xxjz_detail_create、图标 ic_detail_create_shortcut、记一笔 ACTION_VIEW
            val shortcut = dev.shoreninth.rine.core.AppShortcuts.pinnedDetailCreate(this)
            ok = ShortcutManagerCompat.requestPinShortcut(this, shortcut, null)
        } catch (e: Exception) {
            ok = false
        }
        if (ok) {
            SettingNav.message(this, getString(R.string.tip), getString(R.string.setting_shortcut_success))
        } else {
            SettingNav.toast(this, getString(R.string.setting_shortcut_failure))
        }
    }

    companion object {
        /** 原版 SettingMoreActivity 的接口文档地址。 */
        private const val SCHEME_DOC_URL = "file:///android_asset/support/scheme.html"
    }
}
