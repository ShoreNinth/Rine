package dev.shoreninth.rine.setting

import android.content.Intent
import android.os.Bundle
import android.view.View
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.databinding.SettingBillActivityBinding

/**
 * 记账设置（原版 com.cxincx.xxjz.setting.SettingCreateActivity，布局 setting_bill_activity.xml）。
 *
 * 原版 initView：长按记账按钮 / 记账按钮位置 两个条目列表，记账 / 报销 / 关联 / 币种 四个入口，
 * 语音备注开关；币种管理在「多币种」关闭时整行隐藏。
 */
class CreateSettingActivity : XxSettingActivity() {

    private lateinit var binding: SettingBillActivityBinding
    private val settings by lazy { Settings.get(this) }

    override fun initContentView() {
        binding = SettingBillActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.setting_create_title)

        updateLongClickText()
        binding.layoutLongClick.setOnClickListener {
            // 原版 d.k：直接列出 setting_long_click，选中即保存索引（-1 表示未设置）
            SettingNav.listArray(this, R.array.setting_long_click) { which ->
                settings.longClickAction = which
                updateLongClickText()
            }
        }

        val fabNames = resources.getStringArray(R.array.fab_position)
        binding.layoutFabPosition.setText(fabNames[settings.fabPosition.coerceIn(0, fabNames.size - 1)])
        binding.layoutFabPosition.setOnClickListener {
            SettingNav.listArray(this, R.array.fab_position) { which ->
                settings.fabPosition = which
                binding.layoutFabPosition.setText(fabNames[which])
            }
        }

        binding.tvDetailCreate.setOnClickListener {
            startActivity(Intent(this, DetailSettingActivity::class.java))
        }
        binding.layoutBx.setOnClickListener {
            startActivity(Intent(this, BxSettingActivity::class.java))
        }
        binding.layoutLink.setOnClickListener {
            startActivity(Intent(this, LinkSettingActivity::class.java))
        }
        binding.tvCurrency.setOnClickListener {
            SettingNav.open(this, "dev.shoreninth.rine.misc.CurrencyManageActivity")
        }
        // 原版：tvCurrency.setVisibility(x9.d.O ? 8 : 0)
        binding.tvCurrency.visibility = if (settings.showCurrency) View.VISIBLE else View.GONE

        binding.layoutRemark.setCheckedWithoutAnim(settings.voiceRemark)
        binding.layoutRemark.setOnCheckedChangeListener { _, checked ->
            settings.voiceRemark = checked
        }
    }

    private fun updateLongClickText() {
        val action = settings.longClickAction
        if (action < 0) {
            binding.layoutLongClick.setText(R.string.no_set)
            return
        }
        val names = resources.getStringArray(R.array.setting_long_click)
        binding.layoutLongClick.setText(names[action.coerceIn(0, names.size - 1)])
    }
}
