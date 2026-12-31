package dev.shoreninth.rine.setting

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.ConfigEntity
import dev.shoreninth.rine.databinding.SettingBxActivityBinding
import kotlinx.coroutines.launch

/**
 * 报销设置（原版 com.cxincx.xxjz.setting.BxSettingActivity，布局 setting_bx_activity.xml）。
 *
 * 原版两个开关都写账本级 ConfigEntity（bxNotInclude / bxNotShow 取反），
 * 这里同时写 Settings 与 config 表：Settings 供界面即时读取，config 表与原版字段对齐。
 */
class BxSettingActivity : XxSettingActivity() {

    private lateinit var binding: SettingBxActivityBinding
    private val settings by lazy { Settings.get(this) }
    private val database by lazy { AppDatabase.get(this) }

    override fun initContentView() {
        binding = SettingBxActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.setting_bx)

        // 账户首页显示「待报销」：勾选 = !bxNotShow
        binding.layoutBxShow.setCheckedWithoutAnim(settings.bxShow)
        binding.layoutBxShow.setOnCheckedChangeListener { _, checked ->
            settings.bxShow = checked
            saveConfig(bxNotShow = !checked)
        }

        // 待报销计入净资产：勾选 = !bxNotInclude
        binding.layoutBx.setCheckedWithoutAnim(settings.bxInclude)
        binding.layoutBx.setOnCheckedChangeListener { _, checked ->
            settings.bxInclude = checked
            saveConfig(bxNotInclude = !checked)
        }
    }

    private fun saveConfig(bxNotInclude: Boolean? = null, bxNotShow: Boolean? = null) {
        lifecycleScope.launch {
            val dao = database.configDao()
            val config = dao.get() ?: ConfigEntity()
            if (bxNotInclude != null) config.bxNotInclude = bxNotInclude
            if (bxNotShow != null) config.bxNotShow = bxNotShow
            dao.save(config)
            // 「待报销计入净资产」会改变组件里的总资产/净资产，改完立刻重绘
            runCatching { dev.shoreninth.rine.appwidget.AppWidgetRefresher.refresh(this@BxSettingActivity) }
        }
    }
}
