package dev.shoreninth.rine.setting

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.widget.WidgetConfig
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.LedgerNotice
import dev.shoreninth.rine.ui.SwitchPreference

/**
 * 关联设置（原版 com.cxincx.xxjz.setting.LinkSettingActivity，布局 setting_link_activity.xml）。
 *
 * 原版只有一个开关：优先查看关联明细（x9.d.g0 / AppConfig click_detail_to_link）；
 * 顶部一条可关闭的说明横幅（config_key = setting_link_tip，关闭后不再显示）。
 */
class LinkSettingActivity : LedgerPage() {

    private val settings by lazy { Settings.get(this) }
    private var tipVisible by mutableStateOf(false)

    override fun onStart() {
        super.onStart()
        tipVisible = !WidgetConfig.isTipDismissed(this, TIP_KEY)
    }

    @Composable
    override fun Content() {
        var linkPriority by remember { mutableStateOf(settings.linkPriority) }
        Page(getString(R.string.setting_link)) {
            item {
                if (tipVisible) {
                    LedgerNotice(
                        message = "长按明细 - 批量操作 - 关联，可将多笔明细关联在一起",
                        modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp),
                        onDismiss = {
                            WidgetConfig.setTipDismissed(this@LinkSettingActivity, TIP_KEY)
                            tipVisible = false
                        }
                    )
                }
            }
            item {
                LedgerCard(Modifier.padding(horizontal = 12.dp)) {
                    SwitchPreference(
                        checked = linkPriority,
                        onCheckedChange = {
                            linkPriority = it
                            settings.linkPriority = it
                        },
                        title = "优先查看关联明细",
                        summary = "在明细列表中点击带有关联标记的明细时，优先进入关联界面查看相关明细"
                    )
                }
            }
        }
    }

    private companion object {
        /** 原版 setting_link_activity.xml 的 config_key。 */
        private const val TIP_KEY = "setting_link_tip"
    }
}
