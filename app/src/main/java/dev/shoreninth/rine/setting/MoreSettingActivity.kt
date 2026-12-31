package dev.shoreninth.rine.setting

import android.content.Intent
import android.os.Bundle
import androidx.core.content.pm.ShortcutManagerCompat
import dev.shoreninth.rine.R
import dev.shoreninth.rine.appwidget.AppWidgetDataSettingActivity
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.core.util.applyRecentsSetting
import dev.shoreninth.rine.databinding.SettingMoreActivityBinding
import dev.shoreninth.rine.extra.HelpActivity

/**
 * 扩展功能（原版 com.cxincx.xxjz.setting.SettingMoreActivity，布局 setting_more_activity.xml）。
 *
 * 原版 initView：桌面小组件设置入口 / 创建「记一笔」快捷方式 / 隐藏后台开关 /
 * URL Scheme 开关 + 接口文档（asset support/scheme.html）。
 */
class MoreSettingActivity : XxSettingActivity() {

    private lateinit var binding: SettingMoreActivityBinding
    private val settings by lazy { Settings.get(this) }

    override fun initContentView() {
        binding = SettingMoreActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.setting_app_more)

        // 原版 tvAppWidget -> AppWidgetDataSettingActivity
        binding.tvAppWidget.setOnClickListener {
            startActivity(Intent(this, AppWidgetDataSettingActivity::class.java))
        }

        binding.ckbScheme.setCheckedWithoutAnim(settings.enableScheme)
        binding.ckbScheme.setOnCheckedChangeListener { _, checked ->
            settings.enableScheme = checked
        }

        // 原版 tvSchemeDoc -> HelpActivity.start(asset support/scheme.html)
        binding.tvSchemeDoc.setOnClickListener {
            HelpActivity.start(this, SCHEME_DOC_URL)
        }

        binding.tvShortcut.setOnClickListener { requestPinShortcut() }

        binding.switchRemoveRecent.setCheckedWithoutAnim(settings.removeRecent)
        binding.switchRemoveRecent.setOnCheckedChangeListener { _, checked ->
            settings.removeRecent = checked
            applyRecentsSetting()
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
