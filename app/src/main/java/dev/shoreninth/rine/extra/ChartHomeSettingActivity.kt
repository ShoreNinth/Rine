package dev.shoreninth.rine.extra

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.materialswitch.MaterialSwitch
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.core.widget.WidgetUtils
import dev.shoreninth.rine.databinding.HomeOrderItemBinding

/**
 * 自定义报表首页（原版 setting/ChartHomeSettingActivity）。
 *
 * 原版复用 setting_chart_activity.xml 里的 layout_summary / layout_tag / layout_shop + rv_list；
 * 新工程的 setting_chart_activity.xml 已被「报表与统计」页占用（只有 layout_chart / tv_month_start /
 * tv_week_start），因此本页改为用代码搭同样的结构（三个开关 + 可拖动排序的卡片顺序列表）。
 *
 * 开关口径与原版一致：
 * - 报表小结 → Settings.chartSummary；
 * - 「无标签」/「无商家」→ 开关打开表示显示，落库时写 Settings.chartTagEmpty / chartShopEmpty，
 *   同时同步 ChartListActivity 读取的 flag_hide_tag_none / flag_hide_shop_none（取反）。
 *
 * 卡片顺序：存 ExtraPrefs.chartHomeOrder（原版存 ConfigEntity.chartData.list 顺序）。
 */
class ChartHomeSettingActivity : XxSettingActivity() {

    private lateinit var orderAdapter: OrderAdapter
    private val prefs by lazy { ExtraPrefs(this) }
    private val settings by lazy { Settings.get(this) }

    override fun initContentView() {
        setContentView(buildContent())
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.setting_chart_home)
    }

    // ---------------- 用代码搭建与原版一致的设置结构 ----------------

    private fun buildContent(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        column.addView(
            switchRow(
                R.string.chart_summary,
                true,
                settings.chartSummary
            ) { settings.chartSummary = it }
        )
        column.addView(
            switchRow(
                R.string.setting_chart_tag,
                false,
                settings.chartTagEmpty
            ) { checked -> applyTagSwitch(checked) }
        )
        column.addView(
            switchRow(
                R.string.setting_chart_shop,
                false,
                settings.chartShopEmpty
            ) { checked -> applyShopSwitch(checked) }
        )

        column.addView(categoryText(R.string.chart_order_setting))

        orderAdapter = OrderAdapter()
        val recyclerView = RecyclerView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = extraDp(context, 16f)
                rightMargin = extraDp(context, 16f)
                topMargin = extraDp(context, 8f)
            }
            layoutManager = LinearLayoutManager(context)
            adapter = orderAdapter
        }
        ExtraDrag.attach(recyclerView) { from, to -> orderAdapter.move(from, to) }
        column.addView(recyclerView)

        layoutInflater.inflate(R.layout.account_sort_tip, column, true)
        return column
    }

    private fun applyTagSwitch(checked: Boolean) {
        settings.chartTagEmpty = checked
        settings.setFlag(FLAG_HIDE_TAG_NONE, !checked)
    }

    private fun applyShopSwitch(checked: Boolean) {
        settings.chartShopEmpty = checked
        settings.setFlag(FLAG_HIDE_SHOP_NONE, !checked)
    }

    private fun categoryText(resId: Int): TextView =
        TextView(this, null, 0, R.style.Text_Category).apply {
            setText(resId)
            setPadding(extraDp(context, 16f), extraDp(context, 12f), extraDp(context, 16f), extraDp(context, 4f))
        }

    /** 设置行：标题（可带副标题）+ 右侧开关。 */
    private fun switchRow(
        titleRes: Int,
        hasSubTitle: Boolean,
        checked: Boolean,
        onChange: (Boolean) -> Unit
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = resources.getDimensionPixelSize(R.dimen.setting_item_height)
            setPadding(extraDp(context, 16f), extraDp(context, 8f), extraDp(context, 16f), extraDp(context, 8f))
            setBackgroundResource(WidgetUtils.selectableItemBackground(context))
        }

        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(TextView(this, null, 0, R.style.Text_SettingItemTitle).apply { setText(titleRes) })
        if (hasSubTitle) {
            column.addView(
                TextView(this, null, 0, R.style.Text_SettingItemSubTitle).apply {
                    text = SUBTITLE_SUMMARY
                    setPadding(0, extraDp(context, 4f), 0, 0)
                }
            )
        }
        row.addView(
            column,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )

        val switch = MaterialSwitch(this).apply { isChecked = checked }
        switch.setOnCheckedChangeListener { _, value -> onChange(value) }
        row.addView(switch, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { leftMargin = extraDp(this@ChartHomeSettingActivity, 24f) })
        row.setOnClickListener { switch.isChecked = !switch.isChecked }
        return row
    }

    /** 卡片顺序列表（home_order_item.xml）：原版这里排的是报表首页四张卡片。 */
    private inner class OrderAdapter : RecyclerView.Adapter<OrderAdapter.Holder>() {

        /** 0=支出 1=收入 2=结余 3=小结（对应 ChartFragment 四张卡片）。 */
        private val titles = intArrayOf(R.string.speeding, R.string.income, R.string.balance, R.string.chart_summary)
        private val items: MutableList<Int> = prefs.chartCardOrder().toMutableList()

        inner class Holder(val binding: HomeOrderItemBinding) :
            RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(HomeOrderItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.binding.tvName.setText(titles[items[position]])
        }

        fun move(from: Int, to: Int) {
            if (from == to) return
            if (from !in items.indices || to !in items.indices) return
            val item = items.removeAt(from)
            items.add(to, item)
            prefs.setChartCardOrder(items)
        }
    }

    companion object {
        /** 原版 setting_chart_activity.xml 里写死的副标题（本工程没对应字符串资源）。 */
        private const val SUBTITLE_SUMMARY = "记录月度、年度的收支总结与心得"

        private const val FLAG_HIDE_TAG_NONE = "hide_tag_none"
        private const val FLAG_HIDE_SHOP_NONE = "hide_shop_none"

        fun start(context: Context) {
            val intent = Intent(context, ChartHomeSettingActivity::class.java)
            if (context !is android.app.Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
