package dev.shoreninth.rine.extra

import android.os.Bundle
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.databinding.DetailRemarkSettingActivityBinding

/**
 * 备注设置（原版 detail/setting/DetailRemarkSettingActivity，布局 detail_remark_setting_activity.xml）。
 *
 * 三项开关 + 「常用备注管理」入口：
 * - layout_remark_link：显示历史备注
 * - layout_remark_link_empty：仅输入后显示历史备注
 * - layout_remark_common：显示常用备注
 * - tv_manage → [RemarkManageActivity]
 */
class RemarkSettingActivity : XxSettingActivity() {

    private lateinit var binding: DetailRemarkSettingActivityBinding

    override fun initContentView() {
        binding = DetailRemarkSettingActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.setting_remark_setting)

        val prefs = ExtraPrefs(this)
        binding.layoutRemarkLink.setCheckedWithoutAnim(prefs.remarkLink)
        binding.layoutRemarkLink.setOnCheckedChangeListener { _, checked ->
            prefs.remarkLink = checked
        }

        binding.layoutRemarkLinkEmpty.setCheckedWithoutAnim(prefs.remarkLinkEmpty)
        binding.layoutRemarkLinkEmpty.setOnCheckedChangeListener { _, checked ->
            prefs.remarkLinkEmpty = checked
        }

        binding.layoutRemarkCommon.setCheckedWithoutAnim(prefs.remarkCommon)
        binding.layoutRemarkCommon.setOnCheckedChangeListener { _, checked ->
            prefs.remarkCommon = checked
        }

        binding.tvManage.setOnClickListener { RemarkManageActivity.start(this) }
    }

    companion object {
        /** 静态入口（供设置页/记账页调用）。 */
        fun start(context: android.content.Context) {
            val intent = android.content.Intent(context, RemarkSettingActivity::class.java)
            if (context !is android.app.Activity) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
