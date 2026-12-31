package dev.shoreninth.rine.auto.data

import android.content.Context
import android.content.SharedPreferences

/**
 * 自动记账设置（对应原版 x9.d 里的 auto 相关字段 + AppConfigEntity 里的 auto_* 键）。
 *
 * 独立 SharedPreferences（xxjz_auto）而不是塞进 core/Settings.kt：
 * 无障碍服务需要同步读开关，且本模块的自有配置较多，独立文件可避免与其它模块互相影响。
 */
class AutoSettings private constructor(private val sp: SharedPreferences) {

    /** 自动记账（无障碍）总开关，原版 open_auto / x9.d.g。 */
    var enabled: Boolean
        get() = sp.getBoolean(KEY_ENABLED, false)
        set(value) = sp.edit().putBoolean(KEY_ENABLED, value).apply()

    /** 首次在系统中启用服务时同步开关，后续重连保留用户在应用内的选择。 */
    fun onServiceConnected() {
        if (!sp.contains(KEY_ENABLED)) enabled = true
    }

    /** 短信识别开关（原版 open_sms）。 */
    var smsEnabled: Boolean
        get() = sp.getBoolean(KEY_SMS, false)
        set(value) = sp.edit().putBoolean(KEY_SMS, value).apply()

    /** 读取剪贴板短信（原版 open_sms_clip）。 */
    var smsClip: Boolean
        get() = sp.getBoolean(KEY_SMS_CLIP, false)
        set(value) = sp.edit().putBoolean(KEY_SMS_CLIP, value).apply()

    /** 重复账单是否提示（原版 x9.d.o）。 */
    var showRepeat: Boolean
        get() = sp.getBoolean(KEY_SHOW_REPEAT, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_REPEAT, value).apply()

    /** 旧版自动记账页单独保存的开关，供全局设置迁移。 */
    internal val legacyRemoveRecent: Boolean
        get() = sp.getBoolean(KEY_REMOVE_RECENT, false)

    /** 启动应用时检查服务状态（原版 auto_setting）。 */
    var checkOnLaunch: Boolean
        get() = sp.getBoolean(KEY_CHECK_ON_LAUNCH, true)
        set(value) = sp.edit().putBoolean(KEY_CHECK_ON_LAUNCH, value).apply()

    /**
     * 识别成功后是否直接入账（true）/ 存入草稿箱待确认（false）。
     *
     * 原版没有这个开关：识别成功后弹「自动记账」悬浮面板让用户确认。
     * 新工程不做悬浮窗，改为「直接入账 / 待确认」二选一。
     */
    var directSave: Boolean
        get() = sp.getBoolean(KEY_DIRECT_SAVE, true)
        set(value) = sp.edit().putBoolean(KEY_DIRECT_SAVE, value).apply()

    /**
     * 识别成功后是否先弹确认面板（原版 AutoWidget：有悬浮窗权限时就是悬浮面板）。
     *
     * 与原版对齐后默认开启：识别成功 → 面板确认 → 保存才落库；
     * 关闭后回到「直接入账 / 存入草稿」的老行为。
     */
    var confirmPanel: Boolean
        get() = sp.getBoolean(KEY_CONFIRM_PANEL, true)
        set(value) = sp.edit().putBoolean(KEY_CONFIRM_PANEL, value).apply()

    /**
     * 账本选择（原版 x9.d.h）：
     * 0 = 当前账本（默认）、-1 = 同商户记忆上次所选、>0 = 指定账本 id。
     */
    var bookMode: Long
        get() = sp.getLong(KEY_BOOK_MODE, 0L)
        set(value) = sp.edit().putLong(KEY_BOOK_MODE, value).apply()

    /**
     * 默认账户 id（0 = 无）。
     *
     * 原版把默认账户放在 AccountBookEntity.defaultAccount（按账本），
     * 新工程 AccountBookEntity 没有该字段，这里退化为全局默认账户。
     */
    var defaultAccountId: Long
        get() = sp.getLong(KEY_DEFAULT_ACCOUNT, 0L)
        set(value) = sp.edit().putLong(KEY_DEFAULT_ACCOUNT, value).apply()

    /** 角色：0 = 同商户记忆上次所选，1 = 账本中的默认角色。 */
    var memberMode: Int
        get() = sp.getInt(KEY_MEMBER_MODE, 1)
        set(value) = sp.edit().putInt(KEY_MEMBER_MODE, value).apply()

    /** 商家：0 = 同商户记忆上次所选，1 = 空。 */
    var shopMode: Int
        get() = sp.getInt(KEY_SHOP_MODE, 0)
        set(value) = sp.edit().putInt(KEY_SHOP_MODE, value).apply()

    /** 标签：0 = 同商户记忆上次所选，1 = 空。 */
    var tagMode: Int
        get() = sp.getInt(KEY_TAG_MODE, 0)
        set(value) = sp.edit().putInt(KEY_TAG_MODE, value).apply()

    /** 备注：0 = 商户或商品说明，1 = 空，2 = 同商户记忆上次所填。 */
    var remarkMode: Int
        get() = sp.getInt(KEY_REMARK_MODE, 0)
        set(value) = sp.edit().putInt(KEY_REMARK_MODE, value).apply()

    /** 自动添加「交易渠道」标签（原版 x9.d.N）。 */
    var channelTag: Boolean
        get() = sp.getBoolean(KEY_CHANNEL_TAG, false)
        set(value) = sp.edit().putBoolean(KEY_CHANNEL_TAG, value).apply()

    /** 显示常用类别（原版 auto_show_common_type）。 */
    var commonType: Boolean
        get() = sp.getBoolean(KEY_COMMON_TYPE, true)
        set(value) = sp.edit().putBoolean(KEY_COMMON_TYPE, value).apply()

    /** 余额不足提示（原版 auto_show_balance_tip）。 */
    var balanceTip: Boolean
        get() = sp.getBoolean(KEY_BALANCE_TIP, true)
        set(value) = sp.edit().putBoolean(KEY_BALANCE_TIP, value).apply()

    /** 自动创建账户（原版 auto_create_account）；识别到的账户不存在时按页面文本建账户。 */
    var autoCreateAccount: Boolean
        get() = sp.getBoolean(KEY_AUTO_CREATE_ACCOUNT, false)
        set(value) = sp.edit().putBoolean(KEY_AUTO_CREATE_ACCOUNT, value).apply()

    // ---- 常驻通知（原版 AutoNotifySettingActivity）----

    /** 通知样式：0 = 原生，1 = 经典。 */
    var notifyStyle: Int
        get() = sp.getInt(KEY_NOTIFY_STYLE, NOTIFY_STYLE_SYSTEM)
        set(value) = sp.edit().putInt(KEY_NOTIFY_STYLE, value).apply()

    var notifyHideCreate: Boolean
        get() = sp.getBoolean(KEY_NOTIFY_HIDE_CREATE, false)
        set(value) = sp.edit().putBoolean(KEY_NOTIFY_HIDE_CREATE, value).apply()

    var notifyHideLogo: Boolean
        get() = sp.getBoolean(KEY_NOTIFY_HIDE_LOGO, false)
        set(value) = sp.edit().putBoolean(KEY_NOTIFY_HIDE_LOGO, value).apply()

    var notifyHideTemplate: Boolean
        get() = sp.getBoolean(KEY_NOTIFY_HIDE_TEMPLATE, false)
        set(value) = sp.edit().putBoolean(KEY_NOTIFY_HIDE_TEMPLATE, value).apply()

    /** 只显示通知标题（原版 auto_notify_only_show_title）。 */
    var notifyOnlyTitle: Boolean
        get() = sp.getBoolean(KEY_NOTIFY_ONLY_TITLE, false)
        set(value) = sp.edit().putBoolean(KEY_NOTIFY_ONLY_TITLE, value).apply()

    /** 点击通知的行为：0 = 打开应用 + 点图标暂停；1 = 暂停 + 点图标打开；2 = 都打开应用。 */
    var notifyAction: Int
        get() = sp.getInt(KEY_NOTIFY_ACTION, 0)
        set(value) = sp.edit().putInt(KEY_NOTIFY_ACTION, value).apply()

    /** 常驻通知显示的账本 id（-1 = 当前账本）。 */
    var notifyBookId: Long
        get() = sp.getLong(KEY_NOTIFY_BOOK, -1L)
        set(value) = sp.edit().putLong(KEY_NOTIFY_BOOK, value).apply()

    /** 通知数据一（见 DATA_* 常量）。 */
    var notifyData1: Int
        get() = sp.getInt(KEY_NOTIFY_DATA1, DATA_EXPENSE)
        set(value) = sp.edit().putInt(KEY_NOTIFY_DATA1, value).apply()

    /** 通知数据二（见 DATA_* 常量）。 */
    var notifyData2: Int
        get() = sp.getInt(KEY_NOTIFY_DATA2, DATA_BALANCE)
        set(value) = sp.edit().putInt(KEY_NOTIFY_DATA2, value).apply()

    /** 是否已经保存过「应用开关」（原版 AutoConfig.getSupportPackages() == null 的另一面）。 */
    val hasSourceConfig: Boolean get() = sp.contains(KEY_SOURCE_CONFIG)

    /** 来源 App 开关 + 微信分身包名。 */
    fun sourceConfig(): AutoSourceConfig =
        AutoSourceConfig.decode(sp.getString(KEY_SOURCE_CONFIG, null))

    fun saveSourceConfig(config: AutoSourceConfig) {
        sp.edit().putString(KEY_SOURCE_CONFIG, config.encode()).apply()
    }

    /** 待确认面板的识别结果（JSON），供悬浮面板与兜底页在进程内/重建后恢复。 */
    var pendingConfirm: String?
        get() = sp.getString(KEY_PENDING_CONFIRM, null)
        set(value) = sp.edit().putString(KEY_PENDING_CONFIRM, value).apply()

    /** 待确认结果的来源包名。 */
    var pendingConfirmPackage: String?
        get() = sp.getString(KEY_PENDING_PACKAGE, null)
        set(value) = sp.edit().putString(KEY_PENDING_PACKAGE, value).apply()

    /** 待确认结果命中的已存在明细 id（>0 时面板进入「该账单已添加」模式，原版 AutoWidget 的 vm.c）。 */
    var pendingConfirmExistingId: Long
        get() = sp.getLong(KEY_PENDING_EXISTING, 0L)
        set(value) = sp.edit().putLong(KEY_PENDING_EXISTING, value).apply()

    /** 「该账单已添加」提示卡的「我知道了」是否已点过（原版 x9.d.b("auto_edit_tip", false)）。 */
    var editTipSeen: Boolean
        get() = sp.getBoolean(KEY_EDIT_TIP, false)
        set(value) = sp.edit().putBoolean(KEY_EDIT_TIP, value).apply()

    fun clearPendingConfirm() {
        sp.edit()
            .remove(KEY_PENDING_CONFIRM)
            .remove(KEY_PENDING_PACKAGE)
            .remove(KEY_PENDING_EXISTING)
            .apply()
    }

    fun resetNotifyDefaults() {
        sp.edit()
            .remove(KEY_NOTIFY_STYLE)
            .remove(KEY_NOTIFY_HIDE_CREATE)
            .remove(KEY_NOTIFY_HIDE_LOGO)
            .remove(KEY_NOTIFY_HIDE_TEMPLATE)
            .remove(KEY_NOTIFY_ONLY_TITLE)
            .remove(KEY_NOTIFY_ACTION)
            .remove(KEY_NOTIFY_BOOK)
            .remove(KEY_NOTIFY_DATA1)
            .remove(KEY_NOTIFY_DATA2)
            .apply()
    }

    companion object {
        const val NOTIFY_STYLE_SYSTEM = 0
        const val NOTIFY_STYLE_CLASSIC = 1

        /** 通知数据：不显示。 */
        const val DATA_NONE = -1

        /** 通知数据：今日支付推荐账户（免息最长的信用账户）。 */
        const val DATA_ACCOUNT = -2

        /** 通知数据：今日支出。 */
        const val DATA_EXPENSE = 0

        /** 通知数据：今日收入。 */
        const val DATA_INCOME = 1

        /** 通知数据：今日结余。 */
        const val DATA_BALANCE = 2

        private const val PREFS = "xxjz_auto"

        private const val KEY_ENABLED = "auto_enabled"
        private const val KEY_SMS = "auto_sms"
        private const val KEY_SMS_CLIP = "auto_sms_clip"
        private const val KEY_SHOW_REPEAT = "auto_show_repeat"
        private const val KEY_REMOVE_RECENT = "auto_remove_recent"
        private const val KEY_CHECK_ON_LAUNCH = "auto_check_on_launch"
        private const val KEY_DIRECT_SAVE = "auto_direct_save"
        private const val KEY_CONFIRM_PANEL = "auto_confirm_panel"
        private const val KEY_PENDING_CONFIRM = "auto_pending_confirm"
        private const val KEY_PENDING_PACKAGE = "auto_pending_confirm_package"
        private const val KEY_PENDING_EXISTING = "auto_pending_existing_id"
        private const val KEY_EDIT_TIP = "auto_edit_tip"
        private const val KEY_BOOK_MODE = "auto_book_mode"
        private const val KEY_DEFAULT_ACCOUNT = "auto_default_account"
        private const val KEY_MEMBER_MODE = "auto_member_mode"
        private const val KEY_SHOP_MODE = "auto_shop_mode"
        private const val KEY_TAG_MODE = "auto_tag_mode"
        private const val KEY_REMARK_MODE = "auto_remark_mode"
        private const val KEY_CHANNEL_TAG = "auto_channel_tag"
        private const val KEY_COMMON_TYPE = "auto_common_type"
        private const val KEY_BALANCE_TIP = "auto_balance_tip"
        private const val KEY_AUTO_CREATE_ACCOUNT = "auto_create_account"
        private const val KEY_NOTIFY_STYLE = "auto_notify_style"
        private const val KEY_NOTIFY_HIDE_CREATE = "auto_hide_create"
        private const val KEY_NOTIFY_HIDE_LOGO = "auto_hide_logo"
        private const val KEY_NOTIFY_HIDE_TEMPLATE = "auto_hide_template"
        private const val KEY_NOTIFY_ONLY_TITLE = "auto_notify_only_show_title"
        private const val KEY_NOTIFY_ACTION = "auto_notify_action"
        private const val KEY_NOTIFY_BOOK = "auto_notify_book"
        private const val KEY_NOTIFY_DATA1 = "auto_notify_data1"
        private const val KEY_NOTIFY_DATA2 = "auto_notify_data2"
        private const val KEY_SOURCE_CONFIG = "auto_source_config"

        @Volatile
        private var instance: AutoSettings? = null

        fun get(context: Context): AutoSettings =
            instance ?: synchronized(this) {
                instance ?: AutoSettings(
                    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                ).also { instance = it }
            }
    }
}
