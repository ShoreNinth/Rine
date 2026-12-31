package dev.shoreninth.rine.appwidget

import android.os.Bundle
import android.view.View
import dev.shoreninth.rine.R

/**
 * MIUI 小部件 1 的数据设置页（原版 setting/MiuiWidgetDataSettingActivity）。
 *
 * 与 [AppWidgetDataSettingActivity] 的差异：隐藏顶部预览、安卓组件的专属设置、第三栏数据项。
 */
open class MiuiWidgetDataSettingActivity : AppWidgetDataSettingActivity() {

    override fun initView(savedInstanceState: Bundle?) {
        super.initView(savedInstanceState)
        toolbar.title = getString(R.string.setting_miui_widget_title)
        binding.layoutPreview.visibility = View.GONE
        binding.layoutNormal.visibility = View.GONE
        binding.tvType3.visibility = View.GONE
    }
}
