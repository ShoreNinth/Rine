package dev.shoreninth.rine.setting

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.ConfigEntity
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SwitchPreference
import kotlinx.coroutines.launch

/**
 * 报销设置（原版 com.cxincx.xxjz.setting.BxSettingActivity，布局 setting_bx_activity.xml）。
 *
 * 原版两个开关都写账本级 ConfigEntity（bxNotInclude / bxNotShow 取反），
 * 这里同时写 Settings 与 config 表：Settings 供界面即时读取，config 表与原版字段对齐。
 */
class BxSettingActivity : LedgerPage() {

    private val settings by lazy { Settings.get(this) }
    private val database by lazy { AppDatabase.get(this) }

    @Composable
    override fun Content() {
        var bxShow by remember { mutableStateOf(settings.bxShow) }
        var bxInclude by remember { mutableStateOf(settings.bxInclude) }
        Page(getString(R.string.setting_bx)) {
            item {
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(top = 4.dp)) {
                    // 账户首页显示「待报销」：勾选 = !bxNotShow
                    SwitchPreference(
                        checked = bxShow,
                        onCheckedChange = { checked ->
                            bxShow = checked
                            settings.bxShow = checked
                            saveConfig(bxNotShow = !checked)
                        },
                        title = getString(R.string.setting_bx_show)
                    )
                    // 待报销计入净资产：勾选 = !bxNotInclude
                    SwitchPreference(
                        checked = bxInclude,
                        onCheckedChange = { checked ->
                            bxInclude = checked
                            settings.bxInclude = checked
                            saveConfig(bxNotInclude = !checked)
                        },
                        title = getString(R.string.setting_bx_include)
                    )
                }
            }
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
