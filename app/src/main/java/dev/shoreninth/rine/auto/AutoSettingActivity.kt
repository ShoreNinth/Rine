package dev.shoreninth.rine.auto

import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.chooseOne
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.unit.dp
import kotlin.reflect.KMutableProperty0
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.auto.AutoAccessibilityService
import dev.shoreninth.rine.R
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.applyRecentsSetting
import dev.shoreninth.rine.ui.GlassPage
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.detail.DetailListActivity
import dev.shoreninth.rine.extra.HelpActivity
import dev.shoreninth.rine.sms.SmsActivity
import dev.shoreninth.rine.sms.SmsFilterActivity
import dev.shoreninth.rine.sms.SmsPermission
import kotlinx.coroutines.launch
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.BasicComponent
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SmallTitle
import dev.shoreninth.rine.ui.SwitchPreference
import dev.shoreninth.rine.ui.WindowDropdownPreference

class AutoSettingActivity : GlassPage() {
    private val settings by lazy { AutoSettings.get(this) }
    private var autoEnabled by mutableStateOf(false)
    private var overlayGranted by mutableStateOf(false)
    private var notificationAccess by mutableStateOf(false)
    private var enablingAfterPermission = false
    private var smsEnabled by mutableStateOf(false)
    private var bookName by mutableStateOf("")
    private var drafts by mutableIntStateOf(0)

    @Composable
    override fun Content() {
        val group = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)
        Page("自动记账", actions = {
            IconButton(onClick = { openHelp("index") }) {
                Icon(painterResource(R.drawable.ic_ui_help), "使用手册", Modifier.size(24.dp))
            }
        }) {
            item {
                LedgerCard(group.padding(top = 10.dp)) {
                    SwitchPreference(title = getString(R.string.notify_channel_auto_create2),
                        summary = if (autoEnabled) "无障碍服务已开启" else "识别所选应用中的收支账单",
                        startAction = { Image(painterResource(R.drawable.oentap_logo), null,
                            Modifier.padding(end = 6.dp).size(42.dp)) },
                        checked = autoEnabled, onCheckedChange = { onAutoRowClick() })
                    ArrowPreference(title = getString(R.string.auto_config_label),
                        summary = "选择需要识别的支付和购物应用",
                        onClick = { AutoConfigActivity.start(this@AutoSettingActivity) })
                    Toggle(getString(R.string.auto_confirm_switch_title), settings::confirmPanel,
                        getString(R.string.auto_confirm_switch_sub_title))
                }
                if (!isSimplifiedChinese()) SmallTitle(getString(R.string.auto_no_simple_chinese))
            }
            item {
                LedgerCard(group) {
                    ArrowPreference(title = getString(R.string.auto_draft),
                        summary = if (drafts > 0) getString(R.string.auto_draft_home_tip, drafts) else null,
                        startAction = { EntryIcon(R.drawable.ic_ui_archive) },
                        onClick = { AutoDraftActivity.start(this@AutoSettingActivity) })
                    ArrowPreference(title = getString(R.string.auto_detail_list),
                        startAction = { EntryIcon(R.drawable.ic_ui_receipt) }, onClick = ::openDetails)
                }
            }
            item {
                SmallTitle("权限与通知")
                LedgerCard(group) {
                    ArrowPreference(title = "悬浮窗权限",
                        summary = if (overlayGranted) "已允许在付款后显示确认面板" else "允许在微信等应用上方显示确认面板",
                        onClick = { AutoStarter.openOverlaySettings(this@AutoSettingActivity) })
                    ArrowPreference(title = "通知使用权",
                        summary = if (notificationAccess) "已允许识别微信支付、收款和银行通知" else "识别微信支付、收款和银行通知",
                        onClick = ::openNotificationAccess)
                    ArrowPreference(title = getString(R.string.auto_wiki2), onClick = { openHelp("16") })
                    ArrowPreference(title = getString(R.string.auto_wiki), onClick = { openHelp("index") })
                }
                LedgerCard(modifier = group.clip(RoundedCornerShape(16.dp)).combinedClickable(
                    onClick = { AutoNotifySettingActivity.start(this@AutoSettingActivity) },
                    onLongClick = ::openNotificationAccess
                )) {
                    BasicComponent(title = getString(R.string.auto_notify_label2),
                        summary = "设置通知内容和快捷操作", startAction = { EntryIcon(R.drawable.ic_ui_bell) },
                        endActions = { Icon(painterResource(R.drawable.ic_ui_arrow), null, Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant) })
                }
            }
            item {
                SmallTitle("短信识别")
                LedgerCard(group) {
                    SwitchPreference(title = getString(R.string.sms_title), checked = smsEnabled,
                        onCheckedChange = { onSmsRowClick() })
                    ArrowPreference(title = getString(R.string.sms_list),
                        onClick = { SmsActivity.start(this@AutoSettingActivity) })
                    ArrowPreference(title = getString(R.string.sms_filter), summary = getString(R.string.sms_filter_sub),
                        onClick = { SmsFilterActivity.start(this@AutoSettingActivity) })
                    Toggle(getString(R.string.auto_sms_clip), settings::smsClip, getString(R.string.auto_sms_clip_sub))
                }
            }
            item {
                SmallTitle("默认填写")
                LedgerCard(group) {
                    ArrowPreference(title = getString(R.string.auto_account_book_setting), summary = bookName,
                        onClick = ::pickBook)
                    ArrowPreference(title = getString(R.string.auto_type_setting),
                        summary = getString(R.string.auto_type_setting_sub),
                        onClick = { AutoDefaultTypeActivity.start(this@AutoSettingActivity) })
                    ArrowPreference(title = getString(R.string.auto_account_setting),
                        summary = getString(R.string.auto_account_setting_sub),
                        onClick = { AutoAccountSettingActivity.start(this@AutoSettingActivity) })
                    Choice(R.string.auto_remark_setting, settings::remarkMode, stringArrayResource(R.array.auto_remark))
                    Choice(R.string.auto_member_setting, settings::memberMode,
                        arrayOf(getString(R.string.auto_book_default), getString(R.string.auto_book_default2)))
                    Choice(R.string.auto_shop_setting, settings::shopMode, stringArrayResource(R.array.auto_tag))
                    Choice(R.string.auto_tag_setting, settings::tagMode, stringArrayResource(R.array.auto_tag))
                    Toggle(getString(R.string.auto_channel_tag), settings::channelTag, "将支付渠道作为标签保存")
                }
            }
            item {
                SmallTitle("显示与提醒")
                LedgerCard(group) {
                    Toggle("显示常用类别", settings::commonType)
                    Toggle("余额不足提示", settings::balanceTip, "当账户余额不足以覆盖交易金额时显示提示")
                    Toggle(getString(R.string.auto_switch_setting), settings::checkOnLaunch,
                        getString(R.string.auto_switch_setting_sub))
                    Toggle(getString(R.string.auto_show_repeat), settings::showRepeat, getString(R.string.auto_show_repeat_sub))
                    Toggle(getString(R.string.auto_remove_recent), Settings.get(this@AutoSettingActivity)::removeRecent,
                        getString(R.string.auto_remove_recent_sub)) { applyRecentsSetting() }
                }
            }
        }
    }

    @Composable
    private fun EntryIcon(icon: Int) {
        Icon(painterResource(icon), null, Modifier.padding(end = 6.dp).size(23.dp), tint = MaterialTheme.colorScheme.primary)
    }

    @Composable
    private fun Toggle(
        title: String,
        property: KMutableProperty0<Boolean>,
        summary: String? = null,
        onChanged: (() -> Unit)? = null
    ) {
        var checked by remember { mutableStateOf(property.get()) }
        SwitchPreference(title = title, summary = summary, checked = checked, onCheckedChange = {
            property.set(it)
            checked = it
            onChanged?.invoke()
        })
    }

    @Composable
    private fun Choice(title: Int, property: KMutableProperty0<Int>, labels: Array<String>) {
        var selected by remember { mutableIntStateOf(property.get().coerceIn(labels.indices)) }
        WindowDropdownPreference(title = getString(title), items = labels.toList(), selectedIndex = selected,
            onSelectedIndexChange = {
                property.set(it)
                selected = it
            })
    }

    private fun openDetails() {
        DetailListActivity.startFiltered(
            context = this, from = DetailEntity.FROM_AUTO, title = getString(R.string.auto_detail_list_title),
            crossBook = true, limit = 500, emptyTipRes = R.string.auto_detail_empty_tip, allTime = true
        )
    }

    private fun openNotificationAccess() {
        if (!notificationAccess) AutoStarter.toast(this, "请开启「Rine」的通知使用权")
        AutoStarter.openNotificationListenerSettings(this)
    }

    override fun onResume() {
        super.onResume()
        val serviceOn = AutoStarter.isAccessibilityServiceOn(this)
        notificationAccess = packageName in androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(this)
        overlayGranted = AutoStarter.hasOverlayPermission(this)
        autoEnabled = settings.enabled && serviceOn
        if (enablingAfterPermission) {
            enablingAfterPermission = false
            if (serviceOn && settings.sourceConfig().packages().isNotEmpty()) enableAutoService()
        }
        smsEnabled = settings.smsEnabled && SmsPermission.granted(this)
        refreshBookName()
        lifecycleScope.launch { drafts = AppDatabase.get(this@AutoSettingActivity).autoDao().unreadCount() }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != SmsPermission.REQUEST_CODE) return
        if (SmsPermission.isGrantedResult(requestCode, grantResults)) {
            settings.smsEnabled = true
            smsEnabled = true
        } else {
            settings.smsEnabled = false
            smsEnabled = false
            AutoStarter.toast(this, getString(R.string.sms_permission_request_failure))
        }
    }

    private fun onAutoRowClick() {
        if (autoEnabled) {
            settings.enabled = false
            AutoAccessibilityService.refreshForegroundState()
            autoEnabled = false
            return
        }
        if (!AutoStarter.isAccessibilityServiceOn(this)) {
            showLedgerMessage(getText(R.string.permission_tip_title), getText(R.string.auto_permission_auto),
                getText(R.string.auto_permission_auto_go), cancelable = false, onCancel = ::revertAutoSwitch) {
                enablingAfterPermission = true
                AutoStarter.openAccessibilitySettings(this)
            }
            return
        }
        enableAutoService()
    }

    /** 原版 o.java case 4 + openSms：已开 → 关闭；未开 → 申请短信权限后开启。 */
    private fun onSmsRowClick() {
        if (smsEnabled) {
            settings.smsEnabled = false
            smsEnabled = false
            return
        }
        if (SmsPermission.granted(this)) {
            settings.smsEnabled = true
            smsEnabled = true
            return
        }
        showLedgerMessage(getText(R.string.permission_tip_title), getText(R.string.sms_permission_tip),
            getText(R.string.tip_confirm)) {
            SmsPermission.request(this)
        }
    }

    private fun enableAutoService() {
        if (settings.sourceConfig().packages().isEmpty()) {
            settings.enabled = false
            autoEnabled = false
            AutoStarter.toast(this, getString(R.string.auto_no_app))
            enablingAfterPermission = true
            AutoConfigActivity.start(this)
            return
        }
        AutoAccessibilityService.paused = false
        settings.enabled = true
        autoEnabled = true
        AutoAccessibilityService.refreshForegroundState()
        AutoStarter.toast(this, "已开启自动记账")
    }

    private fun revertAutoSwitch() {
        settings.enabled = false
        AutoAccessibilityService.refreshForegroundState()
        autoEnabled = false
    }

    private fun pickBook() {
        lifecycleScope.launch {
            val books = AppDatabase.get(this@AutoSettingActivity).accountBookDao().all()
            val labels = ArrayList<String>()
            labels.add(getString(R.string.auto_book_default_cur))
            labels.add(getString(R.string.auto_book_default))
            books.forEach { labels.add(it.name) }
            val checked = when {
                settings.bookMode > 0L -> {
                    val index = books.indexOfFirst { it.id == settings.bookMode }
                    if (index >= 0) index + 2 else 0
                }
                settings.bookMode == 0L -> 0
                else -> 1
            }
            chooseOne(getString(R.string.auto_account_book_setting), labels, checked.coerceIn(0, labels.size - 1)) { which ->
                settings.bookMode = when {
                    which == 0 -> 0L
                    which == 1 -> -1L
                    else -> books[which - 2].id
                }
                refreshBookName()
            }
        }
    }

    private fun refreshBookName() {
        lifecycleScope.launch {
            val mode = settings.bookMode
            val text = when {
                mode > 0L -> AppDatabase.get(this@AutoSettingActivity).accountBookDao().find(mode)?.name
                    ?: getString(R.string.auto_book_default_cur)
                mode == 0L -> getString(R.string.auto_book_default_cur)
                else -> getString(R.string.auto_book_default)
            }
            bookName = text
        }
    }

    private fun openHelp(page: String) {
        HelpActivity.start(this, "file:///android_asset/support/auto/" + page + ".html")
    }

    private fun isSimplifiedChinese(): Boolean =
        java.util.Locale.getDefault().language.equals("zh", true)

    companion object {
        fun start(context: android.content.Context) = AutoStarter.start(context)

        /** 原版 AutoSettingActivity.canUse()。 */
        fun canUse(context: android.content.Context): Boolean = AutoStarter.canUse(context)
    }
}
