package dev.shoreninth.rine.setting

import android.content.Intent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.extra.ChartHomeSettingActivity
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SmallTitle
import dev.shoreninth.rine.widget.DayPickerDialog

/**
 * 报表与统计（原版 com.cxincx.xxjz.setting.SettingChartActivity，布局 chart_setting_activity.xml）。
 *
 * 原版 initView：自定义报表首页入口 + 每月起始日 / 每周起始日两个条目列表；
 * 报表首页改动后返回当前页会刷新两项文案（原版 EventBus，这里 onStart 同步）。
 */
class ChartSettingActivity : LedgerPage() {

    private val settings by lazy { Settings.get(this) }
    private var monthStart by mutableStateOf(1)
    private var weekStartIndex by mutableStateOf(0)

    override fun onStart() {
        super.onStart()
        syncValues()
    }

    @Composable
    override fun Content() {
        val weekNames = resources.getStringArray(R.array.week_arr)
        val colors = MaterialTheme.colorScheme
        Page(getString(R.string.setting_chart)) {
            item {
                SmallTitle("报表")
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    // 原版 layoutChart -> ChartHomeSettingActivity
                    ArrowPreference(
                        title = getString(R.string.setting_chart_home),
                        onClick = { startActivity(Intent(this@ChartSettingActivity, ChartHomeSettingActivity::class.java)) }
                    )
                }
            }
            item {
                SmallTitle("统计")
                LedgerCard(Modifier.padding(horizontal = 12.dp)) {
                    ArrowPreference(
                        title = getString(R.string.setting_month_start),
                        summary = getString(R.string.setting_month_start_sub),
                        endActions = {
                            Text(
                                getString(R.string.setting_month_start_day, monthStart),
                                Modifier.padding(end = 6.dp),
                                color = colors.onSurfaceVariant
                            )
                        },
                        onClick = {
                            DayPickerDialog.show(this@ChartSettingActivity, null, 28) { which, _ ->
                                settings.monthStartDay = which + 1
                                monthStart = settings.monthStartDay
                            }
                        }
                    )
                    ArrowPreference(
                        title = getString(R.string.setting_week_start),
                        summary = getString(R.string.setting_week_start_sub),
                        endActions = {
                            Text(
                                weekNames[weekStartIndex],
                                Modifier.padding(end = 6.dp),
                                color = colors.onSurfaceVariant
                            )
                        },
                        onClick = {
                            SettingNav.listArray(this@ChartSettingActivity, R.array.week_arr) { which ->
                                settings.weekStartDay = SettingOptions.weekStartDayFromIndex(which)
                                weekStartIndex = which
                            }
                        }
                    )
                }
            }
        }
    }

    /** 报表首页设置可能改动起始日，返回本页时同步（原版 onResume 兜底）。 */
    private fun syncValues() {
        monthStart = settings.monthStartDay
        weekStartIndex = SettingOptions.weekStartIndex(settings.weekStartDay)
    }
}
