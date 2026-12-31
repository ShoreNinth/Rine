package dev.shoreninth.rine.setting

import android.content.Intent
import android.os.Bundle
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.databinding.ChartSettingActivityBinding
import dev.shoreninth.rine.extra.ChartHomeSettingActivity
import dev.shoreninth.rine.widget.DayPickerDialog

/**
 * 报表与统计（原版 com.cxincx.xxjz.setting.SettingChartActivity，布局 chart_setting_activity.xml）。
 *
 * 原版 initView：自定义报表首页入口 + 每月起始日 / 每周起始日两个条目列表；
 * 报表首页改动后返回当前页会刷新两项文案（原版 EventBus，这里 onResume 同步）。
 */
class ChartSettingActivity : XxSettingActivity() {

    private lateinit var binding: ChartSettingActivityBinding
    private val settings by lazy { Settings.get(this) }

    override fun initContentView() {
        binding = ChartSettingActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        // 原版设置页不动 chart_click_tip（grep setting/ChartSettingActivity.java 无命中）：
        // 气泡只由「首次点击支出报表卡片」关闭，见 chart/ChartFragment.dismissChartTip()
        toolbar.title = getString(R.string.setting_chart)

        // 原版 layoutChart -> ChartHomeSettingActivity
        binding.layoutChart.setOnClickListener {
            startActivity(Intent(this, ChartHomeSettingActivity::class.java))
        }

        updateMonthStart()
        binding.tvMonthStart.setOnClickListener {
            DayPickerDialog.show(this, null, 28) { which, _ ->
                settings.monthStartDay = which + 1
                updateMonthStart()
            }
        }

        val weekNames = resources.getStringArray(R.array.week_arr)
        binding.tvWeekStart.setText(weekNames[SettingOptions.weekStartIndex(settings.weekStartDay)])
        binding.tvWeekStart.setOnClickListener {
            SettingNav.listArray(this, R.array.week_arr) { which ->
                settings.weekStartDay = SettingOptions.weekStartDayFromIndex(which)
                binding.tvWeekStart.setText(weekNames[which])
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) {
            updateMonthStart()
            val weekNames = resources.getStringArray(R.array.week_arr)
            binding.tvWeekStart.setText(weekNames[SettingOptions.weekStartIndex(settings.weekStartDay)])
        }
    }

    private fun updateMonthStart() {
        binding.tvMonthStart.setText(
            getString(R.string.setting_month_start_day, settings.monthStartDay)
        )
    }
}
