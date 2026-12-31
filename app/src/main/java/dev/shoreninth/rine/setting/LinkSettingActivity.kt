package dev.shoreninth.rine.setting

import android.os.Bundle
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.databinding.SettingLinkActivityBinding

/**
 * 关联设置（原版 com.cxincx.xxjz.setting.LinkSettingActivity，布局 setting_link_activity.xml）。
 *
 * 原版只有一个开关：优先查看关联明细（x9.d.g0 / AppConfig click_detail_to_link）。
 */
class LinkSettingActivity : XxSettingActivity() {

    private lateinit var binding: SettingLinkActivityBinding
    private val settings by lazy { Settings.get(this) }

    override fun initContentView() {
        binding = SettingLinkActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.setting_link)

        binding.layoutLink.setCheckedWithoutAnim(settings.linkPriority)
        binding.layoutLink.setOnCheckedChangeListener { _, checked ->
            settings.linkPriority = checked
        }
    }
}
