package dev.shoreninth.rine.setting

import android.os.Bundle
import android.view.View
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.databinding.SettingFontScaleActivityBinding

/**
 * 字体大小（原版 com.cxincx.xxjz.setting.SettingFontScaleActivity，布局 setting_font_scale_activity.xml）。
 *
 * 滑块 9 ~ 13 对应 0.9f ~ 1.3f；示例文字按比例缩放并显示档位名（小号/标准/大号/超大/特大）。
 * 原版在 onBackPressedCompat / onStop 里落库，这里同样两处都保存，拖动时也实时保存，
 * 未返回就退出应用也不会丢。
 */
class FontScaleActivity : XxActivity() {

    private lateinit var binding: SettingFontScaleActivityBinding
    private val settings by lazy { Settings.get(this) }

    override fun initContentView() {
        binding = SettingFontScaleActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun getAppBarLiftTargetView(view: View?): View? = null

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.setting_font_scale)

        binding.slider.valueFrom = 9f
        binding.slider.valueTo = 13f
        binding.slider.stepSize = 1f
        binding.slider.value = SettingOptions.fontScaleSlider(settings.fontScale).toFloat()
        updateView(settings.fontScale)

        binding.slider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                val scale = SettingOptions.fontScaleValue(value.toInt())
                updateView(scale)
                settings.fontScale = scale
            }
        }
    }

    private fun updateView(scale: Float) {
        binding.tv1.textSize = 16f * scale
        binding.tv2.textSize = 14f * scale
        binding.tv3.textSize = 11f * scale
        binding.tvValue.textSize = 18f * scale
        binding.tvValue.text = SettingOptions.fontScaleName(scale)
    }

    override fun onBackPressedCompat(): Boolean {
        save()
        return false
    }

    override fun onStop() {
        super.onStop()
        save()
    }

    private fun save() {
        if (::binding.isInitialized) {
            settings.fontScale = SettingOptions.fontScaleValue(binding.slider.value.toInt())
        }
    }
}
