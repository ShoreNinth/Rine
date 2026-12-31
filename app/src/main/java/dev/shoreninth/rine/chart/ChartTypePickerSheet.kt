package dev.shoreninth.rine.chart

import android.content.Context
import android.view.View
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import dev.shoreninth.rine.databinding.ChartTypePickerFragmentBinding
import dev.shoreninth.rine.extra.AccountChartActivity

/**
 * 报表类型选择弹窗（原版 chart.ChartTypePickerDialog）。
 *
 * 点图表页左上角标题弹出，按钮分「支出」「收入」两栏，当前类型高亮；
 * 选中后由调用方原地换标题并重新聚合（原版 ChartListActivity.showTypePicker，
 * 回调里 setType + loadData，不重开页面）。
 *
 * 弹窗内容与原版 ChartTypePickerDialog 一致：支出六个维度 + 逐月支出、收入六个维度 + 逐月收入、
 * 收支差（日/月/年）以及「资产报表」入口（复用已有的 [AccountChartActivity]）。
 * 逐月类型在图表明细页走另一套折线口径（[ChartListActivity] 的 loadEveryMonth）。
 */
class ChartTypePickerSheet(
    context: Context,
    current: ChartType?,
    /** 入口类型：0 通用 / 1 支出入口 / 2 收入入口 / 3 结余入口（原版 getChartPickerDialogType）。 */
    private val pickerType: Int = 0
) : BottomSheetDialog(context) {

    private val binding = ChartTypePickerFragmentBinding.inflate(layoutInflater)

    /** 选中某个类型时回调（此时弹窗已 dismissed）。 */
    var onSelected: ((ChartType) -> Unit)? = null

    init {
        setContentView(binding.root)
        hideUnsupported()
        hideBySettings(context)
        bindButtons(current)
        binding.chartTypeAccountChart.setOnClickListener {
            dismiss()
            AccountChartActivity.start(context)
        }
    }

    private fun bindButtons(current: ChartType?) {
        val buttons = mapOf(
            binding.chartTypeSpeedingItem to ChartType.SPEEDING_ITEM,
            binding.chartTypeSpeeding to ChartType.SPEEDING_TYPE,
            binding.chartTypeSpeedingTag to ChartType.SPEEDING_TAG,
            binding.chartTypeSpeedingMember to ChartType.SPEEDING_MEMBER,
            binding.chartTypeSpeedingShop to ChartType.SPEEDING_SHOP,
            binding.chartTypeSpeedingAccount to ChartType.SPEEDING_ACCOUNT,
            binding.chartTypeIncome to ChartType.INCOME_ITEM,
            binding.chartTypeIncomeBig to ChartType.INCOME_TYPE,
            binding.chartTypeIncomeTag to ChartType.INCOME_TAG,
            binding.chartTypeIncomeMember to ChartType.INCOME_MEMBER,
            binding.chartTypeIncomeShop to ChartType.INCOME_SHOP,
            binding.chartTypeIncomeAccount to ChartType.INCOME_ACCOUNT,
            binding.chartTypeSpeedingMonth to ChartType.SPEEDING_MONTH,
            binding.chartTypeIncomeMonth to ChartType.INCOME_MONTH,
            binding.chartTypeBalanceDay to ChartType.BALANCE_DAY,
            binding.chartTypeBalance to ChartType.BALANCE,
            binding.chartTypeBalanceYear to ChartType.BALANCE_YEAR
        )
        buttons.forEach { (button: MaterialButton, type: ChartType) ->
            button.isChecked = type == current
            button.setOnClickListener {
                dismiss()
                onSelected?.invoke(type)
            }
        }
    }

    /**
     * 原版 ChartTypePickerDialog.java:108-140：按「功能开关」隐藏对应按钮
     * （隐藏标签/角色/商家时两栏的按钮都去掉；关闭「收入大类」时去掉「收入大类」）。
     */
    private fun hideBySettings(context: Context) {
        val settings = dev.shoreninth.rine.core.Settings.get(context)
        if (settings.hideTag) {
            listOf(binding.chartTypeSpeedingTag, binding.chartTypeIncomeTag)
                .forEach { it.visibility = View.GONE }
        }
        if (settings.hideMember) {
            listOf(binding.chartTypeSpeedingMember, binding.chartTypeIncomeMember)
                .forEach { it.visibility = View.GONE }
        }
        if (settings.hideShop) {
            listOf(binding.chartTypeSpeedingShop, binding.chartTypeIncomeShop)
                .forEach { it.visibility = View.GONE }
        }
        if (!settings.showIncomeBig) {
            binding.chartTypeIncomeBig.visibility = View.GONE
        } else {
            // 原版 ChartTypePickerDialog.java:108-110：开启「收入大类」时首个收入按钮改文案为「小类收入」。
            binding.chartTypeIncome.setText(dev.shoreninth.rine.R.string.chart_type_income_item)
        }
    }

    /**
     * 原版 ChartTypePickerDialog.initView 尾部：mType 1 → removeBalance + removeIncome；
     * 2 → removeBalance + removeSpeeding；3 → 只 removeBalance。
     * （原版 getChartPickerDialogType：from==4→3，from==2→1，from==3→2，其余 0）
     */
    private fun hideUnsupported() {
        when (pickerType) {
            1 -> {
                hideBalance()
                hideIncome()
            }

            2 -> {
                hideBalance()
                hideSpeeding()
            }

            3 -> hideBalance()
        }
    }

    /** 原版 removeBalance：收支差整栏 + 两个逐月按钮 + 资产报表入口。 */
    private fun hideBalance() {
        listOf(
            binding.titleBalance,
            binding.chartTypeBalance,
            binding.chartTypeBalanceDay,
            binding.chartTypeBalanceYear,
            binding.chartTypeSpeedingMonth,
            binding.chartTypeIncomeMonth,
            binding.chartTypeAccountChart
        ).forEach { it.visibility = View.GONE }
    }

    /** 原版 removeIncome：去掉收入整栏（含标题与逐月收入）。 */
    private fun hideIncome() {
        listOf(
            binding.titleIncome,
            binding.chartTypeIncome,
            binding.chartTypeIncomeBig,
            binding.chartTypeIncomeTag,
            binding.chartTypeIncomeMember,
            binding.chartTypeIncomeShop,
            binding.chartTypeIncomeAccount,
            binding.chartTypeIncomeMonth
        ).forEach { it.visibility = View.GONE }
    }

    /** 原版 removeSpeeding：去掉支出整栏（含标题与逐月支出）。 */
    private fun hideSpeeding() {
        listOf(
            binding.titleSpeeding,
            binding.chartTypeSpeeding,
            binding.chartTypeSpeedingItem,
            binding.chartTypeSpeedingTag,
            binding.chartTypeSpeedingMember,
            binding.chartTypeSpeedingShop,
            binding.chartTypeSpeedingAccount,
            binding.chartTypeSpeedingMonth
        ).forEach { it.visibility = View.GONE }
    }
}
