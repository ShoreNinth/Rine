package dev.shoreninth.rine.core

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import dev.shoreninth.rine.auto.data.AutoSettings

/**
 * 全局设置存取（SharedPreferences）。
 * 逐步对齐原版设置项；新增设置项时在这里加属性即可。
 */
class Settings private constructor(private val sp: SharedPreferences) {

    // ---------------- 主题 / 外观 ----------------

    var themeMode: Int
        get() = sp.getInt(KEY_THEME_MODE, THEME_FOLLOW_SYSTEM)
        set(value) {
            sp.edit().putInt(KEY_THEME_MODE, value).apply()
        }

    /** 动态主题（Material You 跟随壁纸取色）。原版默认关闭，配色用 md_theme_* 静态色板。 */
    var dynamicTheme: Boolean
        get() = sp.getBoolean(KEY_DYNAMIC_THEME, false)
        set(value) {
            sp.edit().putBoolean(KEY_DYNAMIC_THEME, value).apply()
        }

    /** 主题颜色索引，0 = 默认（跟随动态取色）。 */
        /** 收支配色：true = 支出红/收入绿，false = 支出绿/收入红。 */
    var amountColorRed: Boolean
        get() = sp.getBoolean(KEY_AMOUNT_COLOR_RED, true)
        set(value) {
            sp.edit().putBoolean(KEY_AMOUNT_COLOR_RED, value).apply()
        }

    /** 金额字体跟随系统（false = 内置字体）。 */
    var fontFollowSystem: Boolean
        get() = sp.getBoolean(KEY_FONT_FOLLOW_SYSTEM, false)
        set(value) {
            sp.edit().putBoolean(KEY_FONT_FOLLOW_SYSTEM, value).apply()
        }

    /** 字体缩放（0.9 ~ 1.3）。 */
    var fontScale: Float
        get() = sp.getFloat(KEY_FONT_SCALE, 1f).coerceIn(0.9f, 1.3f)
        set(value) {
            sp.edit().putFloat(KEY_FONT_SCALE, value.coerceIn(0.9f, 1.3f)).apply()
        }

    /** 主页导航顺序（0/1/2，见 arrays.setting_bottom_bar）。 */
    var bottomBarStyle: Int
        get() = sp.getInt(KEY_BOTTOM_BAR_STYLE, 0)
        set(value) {
            sp.edit().putInt(KEY_BOTTOM_BAR_STYLE, value).apply()
        }

    /** 底栏样式：0 经典 / 1 悬浮 / 2 液态玻璃。 */
        /** 显示主页底部导航栏。 */
    var showBottomBar: Boolean
        get() = sp.getBoolean(KEY_SHOW_BOTTOM_BAR, true)
        set(value) {
            sp.edit().putBoolean(KEY_SHOW_BOTTOM_BAR, value).apply()
        }

    /** 明细显示具体时间（关闭后只显示日期）。 */
    var showTime: Boolean
        get() = sp.getBoolean(KEY_SHOW_TIME, true)
        set(value) {
            sp.edit().putBoolean(KEY_SHOW_TIME, value).apply()
        }

    /** 日期简写（今天/昨天）。原版默认关闭，记一笔页显示完整日期 2026-11-07。 */
    var shortDateFormat: Boolean
        // 原版 date_format 默认 true —— 日期显示为「今天 周六 / 昨天 周五 / 11月12日 周四」
        get() = sp.getBoolean(KEY_SHORT_DATE_FORMAT, true)
        set(value) {
            sp.edit().putBoolean(KEY_SHORT_DATE_FORMAT, value).apply()
        }

    /** 类别图标圆角。 */
    var roundCategoryIcon: Boolean
        get() = sp.getBoolean(KEY_ROUND_CATEGORY, true)
        set(value) {
            sp.edit().putBoolean(KEY_ROUND_CATEGORY, value).apply()
        }

    /** 账户图标圆角。 */
    var roundAccountIcon: Boolean
        get() = sp.getBoolean(KEY_ROUND_ACCOUNT, true)
        set(value) {
            sp.edit().putBoolean(KEY_ROUND_ACCOUNT, value).apply()
        }

    /** 明细列表隐藏系统明细（退款/分期等）。 */
    var hideSystemType: Boolean
        get() = sp.getBoolean(KEY_HIDE_SYSTEM_TYPE, true)
        set(value) {
            sp.edit().putBoolean(KEY_HIDE_SYSTEM_TYPE, value).apply()
        }

    /** 金额缩写（亿/万）。 */
    var amountCompact: Boolean
        get() = sp.getBoolean(KEY_AMOUNT_COMPACT, false)
        set(value) {
            sp.edit().putBoolean(KEY_AMOUNT_COMPACT, value).apply()
        }

    /** 金额隐身（明细里显示 ****）。 */
    var hideAmount: Boolean
        get() = sp.getBoolean(KEY_HIDE_AMOUNT, false)
        set(value) {
            sp.edit().putBoolean(KEY_HIDE_AMOUNT, value).apply()
        }

    // ---------------- 记账设置 ----------------

    /** 初始选中类型：0 支出 / 1 收入 / 2 转账 / 3 借贷。 */
    var defaultTab: Int
        get() = sp.getInt(KEY_DEFAULT_TAB, 0).coerceIn(0, 3)
        set(value) {
            sp.edit().putInt(KEY_DEFAULT_TAB, value.coerceIn(0, 3)).apply()
        }

    /**
     * 记账页 chip / 账本栏显示开关。原版在 ObjectBox 存 hide_*（true=隐藏），
     * 我方设置页写的是 show_*（勾选=显示）。早期这里直接读 hide_* 且没有任何写入点，
     * 导致「时间/成员/标签/商家/优惠/币种」六个开关点完 chip 不变（审计 entry §六第 5 条）。
     * 现在统一以 show_* 为唯一数据源：hideXxx = !showXxx。默认全部显示。
     */
    var hideBook: Boolean
        get() = hideBookBar
        set(value) { hideBookBar = value }

    var hideTime: Boolean
        get() = !showTime
        set(value) { showTime = !value }

    var hideMember: Boolean
        get() = !showMember
        set(value) { showMember = !value }

    var hideTag: Boolean
        get() = !showTag
        set(value) { showTag = !value }

    var hideShop: Boolean
        get() = !showShop
        set(value) { showShop = !value }

    var hidePreferential: Boolean
        get() = !showPreferential
        set(value) { showPreferential = !value }

    var hideCurrency: Boolean
        get() = !showCurrency
        set(value) { showCurrency = !value }

    /** 记账界面类别按钮数量：8 / 12 / 16。原版默认 12（3 行 × 4 列）。 */
    var typeCount: Int
        get() = sp.getInt(KEY_TYPE_COUNT, 12)
        set(value) {
            sp.edit().putInt(KEY_TYPE_COUNT, value).apply()
        }

    /** 账单图片质量：0 标清 / 1 高清。 */
    var imageQuality: Int
        get() = sp.getInt(KEY_IMAGE_QUALITY, 1).coerceIn(0, 1)
        set(value) {
            sp.edit().putInt(KEY_IMAGE_QUALITY, value.coerceIn(0, 1)).apply()
        }

    /** 从相册添加图片后自动删除原图。 */
    var imageAutoDelete: Boolean
        get() = sp.getBoolean(KEY_IMAGE_AUTO_DELETE, false)
        set(value) {
            sp.edit().putBoolean(KEY_IMAGE_AUTO_DELETE, value).apply()
        }

    /** 选择类别后自动切换上次使用的账户。 */
    var changeAccountByType: Boolean
        get() = sp.getBoolean(KEY_CHANGE_ACCOUNT, true)
        set(value) {
            sp.edit().putBoolean(KEY_CHANGE_ACCOUNT, value).apply()
        }

    /** 选择类别后自动切换上次使用的角色。 */
    var changeMemberByType: Boolean
        get() = sp.getBoolean(KEY_CHANGE_MEMBER, true)
        set(value) {
            sp.edit().putBoolean(KEY_CHANGE_MEMBER, value).apply()
        }

    /** 键盘默认显示 +-×÷。 */
    var showCalculator: Boolean
        get() = sp.getBoolean(KEY_SHOW_CALCULATOR, false)
        set(value) {
            sp.edit().putBoolean(KEY_SHOW_CALCULATOR, value).apply()
        }

    /** 数字键盘触感反馈。 */
    var keyboardHaptic: Boolean
        get() = sp.getBoolean(KEY_KEYBOARD_HAPTIC, true)
        set(value) {
            sp.edit().putBoolean(KEY_KEYBOARD_HAPTIC, value).apply()
        }

    /** 数字按键倒序排列。 */
    var keyboardDesc: Boolean
        get() = sp.getBoolean(KEY_KEYBOARD_DESC, false)
        set(value) {
            sp.edit().putBoolean(KEY_KEYBOARD_DESC, value).apply()
        }

    /** 键盘大按键。 */
    var keyboardLarge: Boolean
        get() = sp.getBoolean(KEY_KEYBOARD_LARGE, false)
        set(value) {
            sp.edit().putBoolean(KEY_KEYBOARD_LARGE, value).apply()
        }

    /** 复制明细时保留日期时间。 */
    var copySaveTime: Boolean
        get() = sp.getBoolean(KEY_COPY_SAVE_TIME, false)
        set(value) {
            sp.edit().putBoolean(KEY_COPY_SAVE_TIME, value).apply()
        }

    /** 标签默认多选。 */
    var tagMulti: Boolean
        get() = sp.getBoolean(KEY_TAG_MULTI, false)
        set(value) {
            sp.edit().putBoolean(KEY_TAG_MULTI, value).apply()
        }

    /** 日历格子显示农历（原版 x9.d.d0，AppConfig: calendar_lunar），默认 true。 */
    var calendarLunar: Boolean
        get() = sp.getBoolean("calendar_lunar", true)
        set(value) {
            sp.edit().putBoolean("calendar_lunar", value).apply()
        }

    /** 日历热力图口径：0 关闭 / 1 支出 / 2 收入 / 3 结余（原版 x9.l.o()，AppConfig: calendar_heat_map）。 */
    var calendarHeatMap: Int
        get() = sp.getInt("calendar_heat_map", 0)
        set(value) {
            sp.edit().putInt("calendar_heat_map", value.coerceIn(0, 3)).apply()
        }

    /** 记录地理位置。 */
    var saveLocation: Boolean
        get() = sp.getBoolean(KEY_SAVE_LOCATION, false)
        set(value) {
            sp.edit().putBoolean(KEY_SAVE_LOCATION, value).apply()
        }

    /** 长按记账按钮动作：-1 未设置 / 0 语音 / 1 模板。 */
    var longClickAction: Int
        get() = sp.getInt(KEY_LONG_CLICK, -1)
        set(value) {
            sp.edit().putInt(KEY_LONG_CLICK, value).apply()
        }

    /** 记账悬浮按钮位置：0 右 / 1 中 / 2 左。 */
    var fabPosition: Int
        get() = sp.getInt(KEY_FAB_POSITION, 0).coerceIn(0, 2)
        set(value) {
            sp.edit().putInt(KEY_FAB_POSITION, value.coerceIn(0, 2)).apply()
        }

    /** 语音内容作为默认备注。 */
    var voiceRemark: Boolean
        get() = sp.getBoolean(KEY_VOICE_REMARK, true)
        set(value) {
            sp.edit().putBoolean(KEY_VOICE_REMARK, value).apply()
        }

    /** 报销：账户首页显示待报销。 */
    var bxShow: Boolean
        get() = sp.getBoolean(KEY_BX_SHOW, true)
        set(value) {
            sp.edit().putBoolean(KEY_BX_SHOW, value).apply()
        }

    /** 报销：待报销计入净资产。 */
    var bxInclude: Boolean
        get() = sp.getBoolean(KEY_BX_INCLUDE, true)
        set(value) {
            sp.edit().putBoolean(KEY_BX_INCLUDE, value).apply()
        }

    /** 明细列表优先进入关联界面。 */
    var linkPriority: Boolean
        get() = sp.getBoolean(KEY_LINK_PRIORITY, true)
        set(value) {
            sp.edit().putBoolean(KEY_LINK_PRIORITY, value).apply()
        }

    // ---------------- 首页设置 ----------------

    /** 首页封面图资源名（home0 ~ home17，空 = 默认）。 */
    var homeCover: String
        get() = sp.getString(KEY_HOME_COVER, "").orEmpty()
        set(value) {
            sp.edit().putString(KEY_HOME_COVER, value).apply()
        }

    /** 封面文字深色（false = 浅色）。 */
    var coverTextDark: Boolean
        get() = sp.getBoolean(KEY_COVER_TEXT_DARK, false)
        set(value) {
            sp.edit().putBoolean(KEY_COVER_TEXT_DARK, value).apply()
        }

    /** 封面卡三栏金额口径（索引见 SettingOptions.HOME_COLUMNS）。 */
    var homeColumn1: Int
        get() = sp.getInt(KEY_HOME_COLUMN_1, 5)
        set(value) {
            sp.edit().putInt(KEY_HOME_COLUMN_1, value).apply()
        }

    var homeColumn2: Int
        get() = sp.getInt(KEY_HOME_COLUMN_2, 4)
        set(value) {
            sp.edit().putInt(KEY_HOME_COLUMN_2, value).apply()
        }

    var homeColumn3: Int
        get() = sp.getInt(KEY_HOME_COLUMN_3, 3)
        set(value) {
            sp.edit().putInt(KEY_HOME_COLUMN_3, value).apply()
        }

    /** 首页最近明细条数：0~6（原版 Math.min(AppConfigEntity.b("home_detail_count", 4), 6)）。 */
    var homeDetailCount: Int
        get() = sp.getInt(KEY_HOME_DETAIL_COUNT, 4).coerceIn(0, 6)
        set(value) {
            sp.edit().putInt(KEY_HOME_DETAIL_COUNT, value.coerceIn(0, 6)).apply()
        }

    /** 首页显示快捷入口。 */
    var homeShowQuickEntry: Boolean
        get() = sp.getBoolean(KEY_HOME_QUICK_ENTRY, true)
        set(value) {
            sp.edit().putBoolean(KEY_HOME_QUICK_ENTRY, value).apply()
        }

    /** 首页显示预算卡。 */
    var homeBudgetItem: Boolean
        get() = sp.getBoolean(KEY_HOME_BUDGET_ITEM, true)
        set(value) {
            sp.edit().putBoolean(KEY_HOME_BUDGET_ITEM, value).apply()
        }

    /** 首页隐藏「更多预算」按钮。 */
    var homeBudgetHideMore: Boolean
        get() = sp.getBoolean(KEY_HOME_BUDGET_HIDE_MORE, false)
        set(value) {
            sp.edit().putBoolean(KEY_HOME_BUDGET_HIDE_MORE, value).apply()
        }

    /** 点击封面切换账本。 */
    var clickCoverToBook: Boolean
        get() = sp.getBoolean(KEY_CLICK_COVER_TO_BOOK, false)
        set(value) {
            sp.edit().putBoolean(KEY_CLICK_COVER_TO_BOOK, value).apply()
        }

    /** 首页下拉操作（见 arrays.setting_refresh）。 */
    var homeRefresh: Int
        get() = sp.getInt(KEY_HOME_REFRESH, 0)
        set(value) {
            sp.edit().putInt(KEY_HOME_REFRESH, value).apply()
        }

    /** 首页备份图标「未看过」红点：点过备份入口就置 true（原版 home_backup_click）。 */
    var homeBackupClicked: Boolean
        get() = sp.getBoolean(KEY_HOME_BACKUP_CLICK, false)
        set(value) {
            sp.edit().putBoolean(KEY_HOME_BACKUP_CLICK, value).apply()
        }

    /** 首页模块顺序（逗号分隔的模块 type，见 SettingOptions.HOME_ORDER）。 */
    var homeOrder: String
        get() = sp.getString(KEY_HOME_ORDER, "").orEmpty()
        set(value) {
            sp.edit().putString(KEY_HOME_ORDER, value).apply()
        }

    // ---------------- 报表 / 通知 / 其它 ----------------

    /** 报表小结。 */
    var chartSummary: Boolean
        get() = sp.getBoolean(KEY_CHART_SUMMARY, false)
        set(value) {
            sp.edit().putBoolean(KEY_CHART_SUMMARY, value).apply()
        }

    /** 报表显示「无标签」数据。 */
    var chartTagEmpty: Boolean
        get() = sp.getBoolean(KEY_CHART_TAG_EMPTY, true)
        set(value) {
            sp.edit().putBoolean(KEY_CHART_TAG_EMPTY, value).apply()
        }

    /** 报表显示「无商家」数据。 */
    var chartShopEmpty: Boolean
        get() = sp.getBoolean(KEY_CHART_SHOP_EMPTY, true)
        set(value) {
            sp.edit().putBoolean(KEY_CHART_SHOP_EMPTY, value).apply()
        }

    /** 每月起始日（1-28，默认 1）。 */
    var monthStartDay: Int
        get() = sp.getInt(KEY_MONTH_START_DAY, 1).coerceIn(1, 28)
        set(value) {
            sp.edit().putInt(KEY_MONTH_START_DAY, value.coerceIn(1, 28)).apply()
        }

    /** 一周起始日（1=周一，7=周日）。 */
    var weekStartDay: Int
        get() = sp.getInt(KEY_WEEK_START_DAY, 1) // 原版 ConfigEntity.weekStart=0 -> week_arr[0]=周一
        set(value) {
            sp.edit().putInt(KEY_WEEK_START_DAY, value).apply()
        }

    /** 每日记账提醒开关。 */
    var notifyCreate: Boolean
        get() = sp.getBoolean(KEY_NOTIFY_CREATE, false)
        set(value) {
            sp.edit().putBoolean(KEY_NOTIFY_CREATE, value).apply()
        }

    /** 每日记账提醒时间（小时）。 */
    var notifyCreateTime: Int
        get() = sp.getInt(KEY_NOTIFY_CREATE_TIME, 20).coerceIn(0, 23)
        set(value) {
            sp.edit().putInt(KEY_NOTIFY_CREATE_TIME, value.coerceIn(0, 23)).apply()
        }

    /** 信用账户还款提醒。 */
    var notifyCredit: Boolean
        get() = sp.getBoolean(KEY_NOTIFY_CREDIT, true)
        set(value) {
            sp.edit().putBoolean(KEY_NOTIFY_CREDIT, value).apply()
        }

    /** 还款提醒时间（小时）。 */
    var notifyCreditTime: Int
        get() = sp.getInt(KEY_NOTIFY_CREDIT_TIME, 6).coerceIn(0, 23)
        set(value) {
            sp.edit().putInt(KEY_NOTIFY_CREDIT_TIME, value.coerceIn(0, 23)).apply()
        }

    /** 借贷收还款提醒。 */
    var notifyBorrow: Boolean
        get() = sp.getBoolean(KEY_NOTIFY_BORROW, true)
        set(value) {
            sp.edit().putBoolean(KEY_NOTIFY_BORROW, value).apply()
        }

    /** 借贷提醒时间（小时）。 */
    var notifyBorrowTime: Int
        get() = sp.getInt(KEY_NOTIFY_BORROW_TIME, 6).coerceIn(0, 23)
        set(value) {
            sp.edit().putInt(KEY_NOTIFY_BORROW_TIME, value.coerceIn(0, 23)).apply()
        }

    /** 扩展功能：退出后隐藏后台。 */
    var removeRecent: Boolean
        get() = sp.getBoolean(KEY_REMOVE_RECENT, false)
        set(value) {
            sp.edit().putBoolean(KEY_REMOVE_RECENT, value).apply()
        }

    /** 扩展功能：开启 URL Scheme。 */
    var enableScheme: Boolean
        get() = sp.getBoolean(KEY_ENABLE_SCHEME, false)
        set(value) {
            sp.edit().putBoolean(KEY_ENABLE_SCHEME, value).apply()
        }

    /** 关于页：日志输出开关。 */
    var writeLog: Boolean
        get() = sp.getBoolean(KEY_WRITE_LOG, false)
        set(value) {
            sp.edit().putBoolean(KEY_WRITE_LOG, value).apply()
        }

    /** 首次启动时间（抽屉「已陪伴 N 天」）。 */
    var firstStart: Long
        get() = sp.getLong("first_start", 0L)
        set(value) {
            sp.edit().putLong("first_start", value).apply()
        }

    /** 当前账本 id。 */
    var currentBookId: Long
        get() = sp.getLong(KEY_CURRENT_BOOK_ID, 0L)
        set(value) {
            sp.edit().putLong(KEY_CURRENT_BOOK_ID, value).apply()
        }

    // ---------------- 功能开关（功能展示） ----------------

    var showBudget: Boolean
        get() = sp.getBoolean("feature_budget", true)
        set(value) {
            sp.edit().putBoolean("feature_budget", value).apply()
        }

    var showTag: Boolean
        get() = sp.getBoolean("feature_tag", true)
        set(value) {
            sp.edit().putBoolean("feature_tag", value).apply()
        }

    var showMember: Boolean
        get() = sp.getBoolean("feature_member", true)
        set(value) {
            sp.edit().putBoolean("feature_member", value).apply()
        }

    var showShop: Boolean
        get() = sp.getBoolean("feature_shop", true)
        set(value) {
            sp.edit().putBoolean("feature_shop", value).apply()
        }

    var showBook: Boolean
        get() = sp.getBoolean("feature_book", false)
        set(value) {
            sp.edit().putBoolean("feature_book", value).apply()
        }

    /** 隐藏账本栏（原版 x9.d.I：开启后首页/账户页不显示账本切换）。键名对齐原版 c3/e.java:137 的 hide_book。 */
    var hideBookBar: Boolean
        get() = if (sp.contains("hide_book")) {
            sp.getBoolean("hide_book", false)
        } else {
            // 兼容旧版本写入的 hide_book_bar
            sp.getBoolean("hide_book_bar", false)
        }
        set(value) {
            sp.edit().putBoolean("hide_book", value).putBoolean("hide_book_bar", value).apply()
        }

    var showCurrency: Boolean
        get() = sp.getBoolean("feature_currency", true)
        set(value) {
            sp.edit().putBoolean("feature_currency", value).apply()
        }

    var showPreferential: Boolean
        get() = sp.getBoolean("feature_preferential", true)
        set(value) {
            sp.edit().putBoolean("feature_preferential", value).apply()
        }

    var showIncomeBig: Boolean
        get() = sp.getBoolean("feature_income_big", false)
        set(value) {
            sp.edit().putBoolean("feature_income_big", value).apply()
        }

    // ---------------- 明细列表样式 ----------------

    var itemShowAccount: Boolean
        get() = sp.getBoolean("item_show_account", true)
        set(value) {
            sp.edit().putBoolean("item_show_account", value).apply()
        }

    var itemShowRemark: Boolean
        get() = sp.getBoolean("item_show_remark", true)
        set(value) {
            sp.edit().putBoolean("item_show_remark", value).apply()
        }

    var itemShowImage: Boolean
        get() = sp.getBoolean("item_show_image", true)
        set(value) {
            sp.edit().putBoolean("item_show_image", value).apply()
        }

    var itemShowTag: Boolean
        get() = sp.getBoolean("item_show_tag", true)
        set(value) {
            sp.edit().putBoolean("item_show_tag", value).apply()
        }

    var itemShowShop: Boolean
        get() = sp.getBoolean("item_show_shop", true)
        set(value) {
            sp.edit().putBoolean("item_show_shop", value).apply()
        }

    var itemShowMember: Boolean
        get() = sp.getBoolean("item_show_member", false)
        set(value) {
            sp.edit().putBoolean("item_show_member", value).apply()
        }

    var itemShowType: Boolean
        get() = sp.getBoolean("item_show_type", false)
        set(value) {
            sp.edit().putBoolean("item_show_type", value).apply()
        }

    var itemShowRec: Boolean
        get() = sp.getBoolean("item_show_rec", false)
        set(value) {
            sp.edit().putBoolean("item_show_rec", value).apply()
        }

    var itemRemarkSingle: Boolean
        get() = sp.getBoolean("item_remark_single", false)
        set(value) {
            sp.edit().putBoolean("item_remark_single", value).apply()
        }

    var itemShowMicrometer: Boolean
        get() = sp.getBoolean("item_show_micrometer", true)
        set(value) {
            sp.edit().putBoolean("item_show_micrometer", value).apply()
        }

    // ---------------- 通用 ----------------

    /** 已展示引导/评分等标记。 */
    fun flag(key: String): Boolean = sp.getBoolean("flag_$key", false)

    fun setFlag(key: String, value: Boolean = true) {
        sp.edit().putBoolean("flag_$key", value).apply()
    }

    fun applyNightMode() {
        val mode = when (themeMode) {
            THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    companion object {
        const val THEME_FOLLOW_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2

        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_THEME = "dynamic_theme"
                private const val KEY_AMOUNT_COLOR_RED = "amount_color_red"
        private const val KEY_FONT_FOLLOW_SYSTEM = "font_follow_system"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_BOTTOM_BAR_STYLE = "bottom_bar_style"
                private const val KEY_SHOW_BOTTOM_BAR = "show_bottom_bar"
        private const val KEY_SHOW_TIME = "show_time"
        private const val KEY_SHORT_DATE_FORMAT = "short_date_format"
        private const val KEY_ROUND_CATEGORY = "round_category_icon"
        private const val KEY_ROUND_ACCOUNT = "round_account_icon"
        private const val KEY_HIDE_SYSTEM_TYPE = "hide_system_type"
        private const val KEY_AMOUNT_COMPACT = "amount_compact"
        private const val KEY_HIDE_AMOUNT = "hide_amount"

        private const val KEY_DEFAULT_TAB = "default_tab"
        private const val KEY_TYPE_COUNT = "type_count"
        private const val KEY_IMAGE_QUALITY = "image_quality"
        private const val KEY_IMAGE_AUTO_DELETE = "image_auto_delete"
        private const val KEY_CHANGE_ACCOUNT = "change_account_by_type"
        private const val KEY_CHANGE_MEMBER = "change_member_by_type"
        private const val KEY_SHOW_CALCULATOR = "show_calculator"
        private const val KEY_KEYBOARD_HAPTIC = "keyboard_haptic"
        private const val KEY_KEYBOARD_DESC = "keyboard_desc"
        private const val KEY_KEYBOARD_LARGE = "keyboard_large"
        private const val KEY_COPY_SAVE_TIME = "copy_save_time"
        private const val KEY_TAG_MULTI = "tag_multi"
        private const val KEY_SAVE_LOCATION = "location"
        private const val KEY_LONG_CLICK = "long_click_action"
        private const val KEY_FAB_POSITION = "fab_position"
        private const val KEY_VOICE_REMARK = "voice_remark"
        private const val KEY_BX_SHOW = "bx_show"
        private const val KEY_BX_INCLUDE = "bx_include"
        private const val KEY_LINK_PRIORITY = "link_priority"

        private const val KEY_HOME_COVER = "home_cover"
        private const val KEY_COVER_TEXT_DARK = "cover_text_dark"
        private const val KEY_HOME_COLUMN_1 = "home_column_1"
        private const val KEY_HOME_COLUMN_2 = "home_column_2"
        private const val KEY_HOME_COLUMN_3 = "home_column_3"
        private const val KEY_HOME_DETAIL_COUNT = "home_detail_count"
        private const val KEY_HOME_QUICK_ENTRY = "home_show_quick_entry"
        private const val KEY_HOME_BUDGET_ITEM = "home_budget_item"
        private const val KEY_HOME_BUDGET_HIDE_MORE = "home_budget_hide_more"
        private const val KEY_CLICK_COVER_TO_BOOK = "click_cover_to_book"
        private const val KEY_HOME_REFRESH = "home_refresh"
        private const val KEY_HOME_BACKUP_CLICK = "home_backup_click"
        private const val KEY_HOME_ORDER = "home_order"

        private const val KEY_CHART_SUMMARY = "chart_summary"
        private const val KEY_CHART_TAG_EMPTY = "chart_tag_empty"
        private const val KEY_CHART_SHOP_EMPTY = "chart_shop_empty"
        private const val KEY_MONTH_START_DAY = "month_start_day"
        private const val KEY_WEEK_START_DAY = "week_start_day"
        private const val KEY_NOTIFY_CREATE = "notify_create"
        private const val KEY_NOTIFY_CREATE_TIME = "notify_create_time"
        private const val KEY_NOTIFY_CREDIT = "notify_credit"
        private const val KEY_NOTIFY_CREDIT_TIME = "notify_credit_time"
        private const val KEY_NOTIFY_BORROW = "notify_borrow"
        private const val KEY_NOTIFY_BORROW_TIME = "notify_borrow_time"
        private const val KEY_REMOVE_RECENT = "remove_recent"
        private const val KEY_ENABLE_SCHEME = "scheme"
        private const val KEY_WRITE_LOG = "write_log"
        private const val KEY_CURRENT_BOOK_ID = "current_book_id"

        private const val PREFS = "xxjz_settings"

        @Volatile
        private var instance: Settings? = null

        fun get(context: Context): Settings {
            return instance ?: synchronized(this) {
                instance ?: Settings(
                    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                ).also { settings ->
                    if (!settings.sp.contains(KEY_REMOVE_RECENT) && AutoSettings.get(context).legacyRemoveRecent) {
                        settings.removeRecent = true
                    }
                    instance = settings
                }
            }
        }
    }
}
