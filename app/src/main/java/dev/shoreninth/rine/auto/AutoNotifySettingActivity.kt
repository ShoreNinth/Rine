package dev.shoreninth.rine.auto

import dev.shoreninth.rine.ui.chooseOne
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.auto.AutoAccessibilityService
import dev.shoreninth.rine.R
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.SettingAutoNotifyActivityBinding
import dev.shoreninth.rine.extra.HelpActivity
import kotlinx.coroutines.launch

/**
 * 常驻通知设置（原版 com.cxincx.xxjz.setting.AutoNotifySettingActivity，
 * 布局 setting_auto_notify_activity.xml）。
 *
 * 「数据一/数据二」与原版一致：先选 R.array.auto_notify_type2 的 4 项
 * （显示统计数据 / 显示账户余额 / 今日支付推荐 / 不显示），
 * 选「显示统计数据」再进 24 项统计项（ConfigEntity.TYPE 顺序，见 [AutoNotifyData]）。
 * 右上角 info 菜单进帮助页 auto/23.html。
 */
class AutoNotifySettingActivity : XxSettingActivity() {

    private lateinit var binding: SettingAutoNotifyActivityBinding
    private val settings by lazy { AutoSettings.get(this) }

    override fun initContentView() {
        binding = SettingAutoNotifyActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.auto_notify_label2)

        binding.layoutSetting.setOnClickListener { AutoStarter.openAppNotificationSettings(this) }
        setupStyle()
        setupSwitches()
        setupActions()

        binding.layoutNotify.setOnClickListener {
            pickData { value ->
                settings.notifyData1 = value
                refreshDataTexts()
                refreshNotification()
            }
        }
        binding.layoutNotify2.setOnClickListener {
            pickData { value ->
                settings.notifyData2 = value
                refreshDataTexts()
                refreshNotification()
            }
        }
        binding.layoutBook.setOnClickListener { pickBook() }

        refreshDataTexts()
        refreshBook()
        applyStyleVisibility()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.common_action_menu_info_circle, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_info) {
            // 原版 onOptionsItemSelected：action_info → 帮助页 auto/23.html
            HelpActivity.start(this, "file:///android_asset/support/auto/23.html")
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    // ---- 样式 ----

    private fun setupStyle() {
        binding.rgStyle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            settings.notifyStyle = if (checkedId == R.id.rb_custom) {
                AutoSettings.NOTIFY_STYLE_CLASSIC
            } else {
                AutoSettings.NOTIFY_STYLE_SYSTEM
            }
            applyStyleVisibility()
            refreshNotification()
        }
        if (settings.notifyStyle == AutoSettings.NOTIFY_STYLE_CLASSIC) {
            binding.rgStyle.check(R.id.rb_custom)
        } else {
            binding.rgStyle.check(R.id.rb_system)
        }
    }

    private fun applyStyleVisibility() {
        val system = settings.notifyStyle == AutoSettings.NOTIFY_STYLE_SYSTEM
        binding.layoutSwitchContent.visibility = if (system) View.VISIBLE else View.GONE
        binding.layoutSwitchLogo.visibility = if (system) View.GONE else View.VISIBLE
        binding.layoutAction.visibility = if (system) View.GONE else View.VISIBLE
        binding.tvTip.visibility = if (system) View.VISIBLE else View.GONE
    }

    // ---- 开关 ----

    private fun setupSwitches() {
        binding.layoutSwitchCreate.setChecked(!settings.notifyHideCreate)
        binding.layoutSwitchCreate.setOnCheckedChangeListener { _, checked ->
            settings.notifyHideCreate = !checked
            refreshNotification()
        }
        binding.layoutSwitchTemplate.setChecked(!settings.notifyHideTemplate)
        binding.layoutSwitchTemplate.setOnCheckedChangeListener { _, checked ->
            settings.notifyHideTemplate = !checked
            refreshNotification()
        }
        binding.layoutSwitchLogo.setChecked(!settings.notifyHideLogo)
        binding.layoutSwitchLogo.setOnCheckedChangeListener { _, checked ->
            settings.notifyHideLogo = !checked
            refreshNotification()
        }
        binding.layoutSwitchContent.setChecked(settings.notifyOnlyTitle)
        binding.layoutSwitchContent.setOnCheckedChangeListener { _, checked ->
            settings.notifyOnlyTitle = checked
            refreshNotification()
        }
    }

    private fun setupActions() {
        when (settings.notifyAction) {
            1 -> binding.rbAction2.setChecked(true)
            2 -> binding.rbAction3.setChecked(true)
            else -> binding.rbAction1.setChecked(true)
        }
        binding.rgAction.setOnCheckedChangeListener { _, checkedId ->
            settings.notifyAction = when (checkedId) {
                R.id.rb_action2 -> 1
                R.id.rb_action3 -> 2
                else -> 0
            }
            refreshNotification()
        }
    }

    // ---- 通知数据 ----

    /** 原版 showNotifyTypeDialog：直接列出 R.array.auto_notify_type2 的 4 个选项（无标题）。 */
    private fun pickData(onPick: (Int) -> Unit) {
        chooseOne("通知内容", resources.getStringArray(R.array.auto_notify_type2).toList(), -1) { which ->
            when (which) {
                0 -> pickStatistic(onPick)
                1 -> pickAccount(onPick)
                2 -> onPick(AutoSettings.DATA_ACCOUNT)
                else -> onPick(AutoSettings.DATA_NONE)
            }
        }
    }

    /** 原版 d.o(activity, ConfigEntity.k(), true, ...)：24 项统计口径（无标题 + 取消）。 */
    private fun pickStatistic(onPick: (Int) -> Unit) {
        chooseOne("统计数据", AutoNotifyData.statNames().toList(), -1) { which -> onPick(which) }
    }

    /** 「显示账户余额」：选账户，值 = -(账户 id + 100)（原版 main/home/f.java case 2）。 */
    private fun pickAccount(onPick: (Int) -> Unit) {
        lifecycleScope.launch {
            val accounts = AppDatabase.get(this@AutoNotifySettingActivity).accountDao().all()
                .filter { !it.isDelete }
            if (accounts.isEmpty()) {
                AutoStarter.toast(this@AutoNotifySettingActivity, "暂无账户")
                return@launch
            }
            val names = accounts.map { it.name as CharSequence }.toTypedArray()
            chooseOne("选择账户", names.toList(), -1) { which ->
                onPick(-((accounts[which].id + 100L).toInt()))
            }
        }
    }

    private fun refreshDataTexts() {
        lifecycleScope.launch {
            binding.layoutNotify.setText(
                AutoNotifyData.name(this@AutoNotifySettingActivity, settings.notifyData1)
            )
            binding.layoutNotify2.setText(
                AutoNotifyData.name(this@AutoNotifySettingActivity, settings.notifyData2)
            )
        }
    }

    private fun pickBook() {
        lifecycleScope.launch {
            val books = AppDatabase.get(this@AutoNotifySettingActivity).accountBookDao().all()
            val labels = ArrayList<String>()
            labels.add(getString(R.string.auto_book_default_cur))
            books.forEach { labels.add(it.name) }
            val checked = if (settings.notifyBookId > 0L) {
                books.indexOfFirst { it.id == settings.notifyBookId } + 1
            } else {
                0
            }
            chooseOne(getString(R.string.auto_notify_book), labels, checked.coerceAtLeast(0)) { which ->
                settings.notifyBookId = if (which == 0) -1L else books[which - 1].id
                refreshBook()
                refreshNotification()
            }
        }
    }

    private fun refreshBook() {
        lifecycleScope.launch {
            val text = if (settings.notifyBookId > 0L) {
                AppDatabase.get(this@AutoNotifySettingActivity).accountBookDao().find(settings.notifyBookId)?.name
                    ?: getString(R.string.auto_book_default_cur)
            } else {
                getString(R.string.auto_book_default_cur)
            }
            binding.layoutBook.setText(text)
        }
    }

    private fun refreshNotification() {
        AutoNotifyManager.update(this, AutoAccessibilityService.paused)
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, AutoNotifySettingActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
