package dev.shoreninth.rine.scheme

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import dev.shoreninth.rine.R
import dev.shoreninth.rine.auto.AutoDraftActivity
import dev.shoreninth.rine.auto.AutoSettingActivity
import dev.shoreninth.rine.budget.BudgetActivity
import dev.shoreninth.rine.budget.CycleListActivity
import dev.shoreninth.rine.bx.BxActivity
import dev.shoreninth.rine.bx.PreActivity
import dev.shoreninth.rine.chart.ChartListActivity
import dev.shoreninth.rine.chart.ChartType
import dev.shoreninth.rine.detail.DetailListActivity
import dev.shoreninth.rine.detail.RecycleActivity
import dev.shoreninth.rine.extra.AccountChartActivity
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import dev.shoreninth.rine.manage.CategoryManageActivity
import dev.shoreninth.rine.manage.MemberManageActivity
import dev.shoreninth.rine.manage.ShopManageActivity
import dev.shoreninth.rine.manage.TagManageActivity
import dev.shoreninth.rine.misc.CurrencyManageActivity
import dev.shoreninth.rine.misc.DetailCalendarActivity
import dev.shoreninth.rine.setting.SettingActivity
import dev.shoreninth.rine.sms.SmsActivity
import dev.shoreninth.rine.transfer.TransferEntry
import java.util.Calendar

/** 一个快捷入口（原版 t3.c 的 id/名称/图标/配色/动作五要素）。 */
data class QuickEntryDef(
    /** 入口 id（与 HomeQuickEntryConfig 里存的数字一致） */
    val id: Int,
    @StringRes val nameRes: Int,
    @DrawableRes val iconRes: Int,
    /** 图标底色（原版 type_N） */
    val tintRes: Int,
    /** 图标前景色（原版 on_type_N） */
    val onTintRes: Int
)

/**
 * 快捷入口清单（原版 main/entry/d.java + t3/a|d|e|f|g|h|i|j）。
 *
 * id 值沿用原版编号，便于与原版的 home_quick_entry 配置对齐：
 * 0 日历、1 明细、2 预算、3 模板、4 周期记账、5 应付款、6 应收款、7 报销管理、8 语音记账、
 * 9 导入、10 导出、11 回收站、101 自动记账、102 短信、103 草稿箱、
 * 200 设置、201 支出类别、202 收入类别、203 标签、204 角色、205 商家、206 币种。
 *
 * 报表组沿用原版编号 300/301…317（原版 main/entry/d.java:21-115 的映射），
 * 全部落到 [ChartListActivity]；400/401/402 是旧版本本地保存过的别名，保留兼容。
 */
object QuickEntryDefs {

    /** 「记一笔」入口 id（原版模板入口的功能） */
    const val ID_NEW_ENTRY = 900

    /** 旧版本（本工程早期）保存过的三个报表入口 id，仅用于兼容已存储的 home_quick_entry。 */
    private const val ID_EXPENSE_REPORT_LEGACY = 400
    private const val ID_INCOME_REPORT_LEGACY = 401
    private const val ID_BALANCE_REPORT_LEGACY = 402

    private val DEFS: List<QuickEntryDef> = listOf(
        def(0, R.string.action_calendar2, R.drawable.ic_calendar, 5),
        def(1, R.string.new_detail_label, R.drawable.ic_detail, 9),
        def(2, R.string.budget_label, R.drawable.ic_default_budget, 2),
        def(3, R.string.template_title, R.drawable.ic_template, 10),
        def(4, R.string.cycle_title, R.drawable.ic_menu_cycle, 9),
        def(5, R.string.pre_speeding, R.drawable.ic_cash_minus, 1),
        def(6, R.string.pre_income, R.drawable.ic_cash_plus, 8),
        def(7, R.string.bx_action_name, R.drawable.ic_menu_bx, 12),
        def(8, R.string.home_voice, R.drawable.ic_action_voice, 14),
        def(9, R.string.setting_export_import, R.drawable.ic_action_import2, 6),
        def(10, R.string.setting_export_export, R.drawable.ic_action_import, 6),
        def(11, R.string.menu_recycle, R.drawable.ic_action_delete, 1),
        def(101, R.string.vip_text_1, R.drawable.ic_menu_auto, 14),
        def(102, R.string.sms_title2, R.drawable.ic_sms, 3),
        def(103, R.string.auto_draft, R.drawable.ic_draft, 11),
        def(200, R.string.menu_setting, R.drawable.ic_menu_setting, 5),
        def(201, R.string.detail_select_type_title_speeding, R.drawable.ic_food_wucan, 4),
        def(202, R.string.detail_select_type_title_income, R.drawable.ic_credit_card_outline, 4),
        def(203, R.string.detail_tag, R.drawable.ic_tag_outline, 8),
        def(204, R.string.auto_widget_member, R.drawable.ic_member_outline, 6),
        def(205, R.string.detail_shop_title, R.drawable.ic_storefront_outline, 5),
        def(206, R.string.detail_filter_currency, R.drawable.ic_currency_usd, 13),
        def(ID_NEW_ENTRY, R.string.new_detail_label, R.drawable.ic_action_add, 10),
        // 报表组：原版 t3/e|f|g（支出 301/303/305/307/309/311/316、收入 302/304/306/308/310/312/317、
        // 结余 313/314/315），另加原版 t3/a type8 的账户总览 300。
        def(300, R.string.account_chart_label, R.drawable.ic_chart_pie, 2),
        def(301, R.string.chart_type_speeding_item, R.drawable.ic_chart_outline, 9),
        def(302, R.string.chart_type_income, R.drawable.ic_chart_outline, 8),
        def(303, R.string.chart_type_speeding, R.drawable.ic_chart_outline, 9),
        def(304, R.string.chart_type_income_big, R.drawable.ic_chart_outline, 8),
        def(305, R.string.chart_type_speeding_tag, R.drawable.ic_chart_outline, 9),
        def(306, R.string.chart_type_income_tag, R.drawable.ic_chart_outline, 8),
        def(307, R.string.chart_type_speeding_member, R.drawable.ic_chart_outline, 9),
        def(308, R.string.chart_type_income_member, R.drawable.ic_chart_outline, 8),
        def(309, R.string.chart_type_speeding_shop, R.drawable.ic_chart_outline, 9),
        def(310, R.string.chart_type_income_shop, R.drawable.ic_chart_outline, 8),
        def(311, R.string.chart_type_speeding_account, R.drawable.ic_chart_outline, 9),
        def(312, R.string.chart_type_income_account, R.drawable.ic_chart_outline, 8),
        def(313, R.string.chart_type_balance_day, R.drawable.ic_action_chart_line, 2),
        def(314, R.string.chart_type_balance, R.drawable.ic_action_chart_line, 2),
        def(315, R.string.chart_type_balance_year, R.drawable.ic_action_chart_line, 2),
        def(316, R.string.chart_type_speeding_month, R.drawable.ic_chart_outline, 9),
        def(317, R.string.chart_type_income_month, R.drawable.ic_chart_outline, 8),
        // 兼容早期版本存下的 400/401/402（已不在分组里展示，仅让旧配置仍能打开）
        def(ID_EXPENSE_REPORT_LEGACY, R.string.chart_type_speeding, R.drawable.ic_chart_outline, 9),
        def(ID_INCOME_REPORT_LEGACY, R.string.chart_type_income, R.drawable.ic_chart_pie, 8),
        def(ID_BALANCE_REPORT_LEGACY, R.string.chart_type_balance, R.drawable.ic_action_chart_line, 2)
    )

    /** 分组（原版 QuickEntryActivity.updateView 里的四个分组，模板组由页面动态拼）。 */
    data class Group(@StringRes val titleRes: Int, val ids: List<Int>)

    fun groups(): List<Group> = listOf(
        Group(
            R.string.quick_entry_title1,
            listOf(0, 1, 2, 3, 4, 5, 6, 7, 9, 10, 11)
        ),
        Group(R.string.vip_text_1, listOf(101, 102, 103)),
        Group(R.string.menu_setting, listOf(200, 201, 202, 203, 204, 205, 206)),
        Group(
            R.string.menu_chart,
            // 原版 QuickEntryActivity.updateView 的报表组固定顺序
            listOf(
                300, 301, 303, 305, 307, 309, 311, 316,
                302, 304, 306, 308, 310, 312, 317,
                313, 314, 315
            )
        )
    )

    fun find(id: Int): QuickEntryDef? = DEFS.firstOrNull { it.id == id }

    fun name(context: Context, id: Int): String {
        val def = find(id) ?: return context.getString(R.string.quick_entry_title1)
        // 原版 t3/e：收入小类入口按「收入大类」开关显示 小类收入 / 类别收入
        if (id == 302) return ChartType.INCOME_ITEM.titleOf(context)
        return context.getString(def.nameRes)
    }

    // ---- 打开 ----

    fun open(context: Context, id: Int) {
        when (id) {
            0 -> DetailCalendarActivity.start(context)
            1 -> DetailListActivity.start(context)
            2 -> BudgetActivity.start(context)
            // 原版 t3/a type 11（默认分支）：用模板记一笔 → DetailCreateStarter.startToCreateNew(..., true)
            3 -> startIntent(
                context,
                Intent(context, DetailCreateActivity::class.java)
                    .putExtra(dev.shoreninth.rine.core.AppShortcuts.EXTRA_INIT_TEMPLATE, true)
            )
            4 -> CycleListActivity.start(context)
            5 -> PreActivity.start(context, 0)
            6 -> PreActivity.start(context, 1)
            7 -> startIntent(context, Intent(context, BxActivity::class.java))
            // 语音记账：与首页/日历/明细页「长按记账按钮」同一入口
            8 -> dev.shoreninth.rine.voice.VoiceEntryActivity.start(context)
            9 -> TransferEntry.openImport(context)
            10 -> TransferEntry.openExport(context)
            11 -> RecycleActivity.start(context)
            101 -> AutoSettingActivity.start(context)
            102 -> SmsActivity.start(context)
            103 -> AutoDraftActivity.start(context)
            200 -> startIntent(context, Intent(context, SettingActivity::class.java))
            201 -> CategoryManageActivity.start(context, 0)
            202 -> CategoryManageActivity.start(context, 1)
            203 -> startIntent(context, TagManageActivity.create(context))
            204 -> startIntent(context, MemberManageActivity.create(context))
            205 -> startIntent(context, ShopManageActivity.create(context))
            206 -> CurrencyManageActivity.start(context)
            ID_NEW_ENTRY -> DetailCreateActivity.start(context)
            // 原版 t3/a type 8：账户总览（account_chart_label）
            300 -> AccountChartActivity.start(context)
            301 -> openChart(context, ChartType.SPEEDING_ITEM)
            302 -> openChart(context, ChartType.INCOME_ITEM)
            303 -> openChart(context, ChartType.SPEEDING_TYPE)
            304 -> openChart(context, ChartType.INCOME_TYPE)
            305 -> openChart(context, ChartType.SPEEDING_TAG)
            306 -> openChart(context, ChartType.INCOME_TAG)
            307 -> openChart(context, ChartType.SPEEDING_MEMBER)
            308 -> openChart(context, ChartType.INCOME_MEMBER)
            309 -> openChart(context, ChartType.SPEEDING_SHOP)
            310 -> openChart(context, ChartType.INCOME_SHOP)
            311 -> openChart(context, ChartType.SPEEDING_ACCOUNT)
            312 -> openChart(context, ChartType.INCOME_ACCOUNT)
            313 -> openChart(context, ChartType.BALANCE_DAY)
            314 -> openChart(context, ChartType.BALANCE)
            315 -> openChart(context, ChartType.BALANCE_YEAR)
            316 -> openChart(context, ChartType.SPEEDING_MONTH)
            317 -> openChart(context, ChartType.INCOME_MONTH)
            ID_EXPENSE_REPORT_LEGACY -> openChart(context, ChartType.SPEEDING_TYPE)
            ID_INCOME_REPORT_LEGACY -> openChart(context, ChartType.INCOME_ITEM)
            ID_BALANCE_REPORT_LEGACY -> openChart(context, ChartType.BALANCE)
            // 原版 main/entry/d.java 默认分支 t3.a(context, 0)：打开快捷入口编辑页
            else -> QuickEntryActivity.start(context)
        }
    }

    /** 报表入口：按原版类型打开当前月份的图表明细（含动态标题与聚合维度）。 */
    private fun openChart(context: Context, type: ChartType) {
        val calendar = Calendar.getInstance()
        ChartListActivity.start(
            context,
            type.titleOf(context),
            type.detailType,
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            dimension = type.dimensionFor(context)
        )
    }

    private fun startIntent(context: Context, intent: Intent) {
        if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.e("QuickEntryDefs", "start failed: ${intent.component}", e)
        }
    }

    private fun toast(context: Context, message: CharSequence) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    private fun def(id: Int, @StringRes nameRes: Int, @DrawableRes iconRes: Int, tint: Int) =
        QuickEntryDef(
            id = id,
            nameRes = nameRes,
            iconRes = iconRes,
            tintRes = tintColor(tint),
            onTintRes = onTintColor(tint)
        )

    /** 颜色资源 type_1..type_14 不能在运行时按索引拼出来，这里用 when 映射（编号见调用处）。 */
    private fun tintColor(index: Int): Int = when (index) {
        1 -> R.color.type_1
        2 -> R.color.type_2
        3 -> R.color.type_3
        4 -> R.color.type_4
        5 -> R.color.type_5
        6 -> R.color.type_6
        7 -> R.color.type_7
        8 -> R.color.type_8
        9 -> R.color.type_9
        10 -> R.color.type_10
        11 -> R.color.type_11
        12 -> R.color.type_12
        13 -> R.color.type_13
        else -> R.color.type_14
    }

    /** 前景色 on_type_1..on_type_14（与原版 t3.c.b() 一致）。 */
    private fun onTintColor(index: Int): Int = when (index) {
        1 -> R.color.on_type_1
        2 -> R.color.on_type_2
        3 -> R.color.on_type_3
        4 -> R.color.on_type_4
        5 -> R.color.on_type_5
        6 -> R.color.on_type_6
        7 -> R.color.on_type_7
        8 -> R.color.on_type_8
        9 -> R.color.on_type_9
        10 -> R.color.on_type_10
        11 -> R.color.on_type_11
        12 -> R.color.on_type_12
        13 -> R.color.on_type_13
        else -> R.color.on_type_14
    }
}
