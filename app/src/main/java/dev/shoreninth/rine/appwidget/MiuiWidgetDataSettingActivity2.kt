package dev.shoreninth.rine.appwidget

import android.os.Bundle
import android.view.View
import dev.shoreninth.rine.R

/**
 * MIUI 小部件 2 的数据设置页（原版 setting/MiuiWidgetDataSettingActivity2）。
 *
 * 与 [MiuiWidgetDataSettingActivity] 的差异：第三栏数据项与账本提示重新显示。
 */
class MiuiWidgetDataSettingActivity2 : MiuiWidgetDataSettingActivity() {

    override fun initView(savedInstanceState: Bundle?) {
        super.initView(savedInstanceState)
        toolbar.title = getString(R.string.setting_miui_widget_title)
        binding.tvType3.visibility = View.VISIBLE
        binding.tvBookTip.visibility = View.VISIBLE
    }
}
