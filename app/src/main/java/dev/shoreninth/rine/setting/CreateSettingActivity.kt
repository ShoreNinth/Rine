package dev.shoreninth.rine.setting

import android.content.Intent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.widthIn
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SmallTitle
import dev.shoreninth.rine.ui.SwitchPreference

/**
 * 记账设置（原版 com.cxincx.xxjz.setting.SettingCreateActivity，布局 setting_bill_activity.xml）。
 *
 * 原版 initView：长按记账按钮 / 记账按钮位置 两个条目列表，记账 / 报销 / 关联 / 币种 四个入口，
 * 语音备注开关；币种管理在「多币种」关闭时整行隐藏。
 */
class CreateSettingActivity : LedgerPage() {

    private val settings by lazy { Settings.get(this) }
    private var longClickAction by mutableStateOf(-1)
    private var voiceRemark by mutableStateOf(false)

    override fun onStart() {
        super.onStart()
        longClickAction = settings.longClickAction
        voiceRemark = settings.voiceRemark
    }

    @Composable
    override fun Content() {
        val colors = MaterialTheme.colorScheme
        val longClickNames = resources.getStringArray(R.array.setting_long_click)
        val fabNames = resources.getStringArray(R.array.fab_position)
        var fabPosition by remember { mutableStateOf(settings.fabPosition) }
        fun longClickText(): String = if (longClickAction < 0) {
            getString(R.string.no_set)
        } else {
            longClickNames[longClickAction.coerceIn(0, longClickNames.size - 1)]
        }

        Page(getString(R.string.setting_create_title)) {
            item {
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(top = 4.dp)) {
                    // 原版 d.k：直接列出 setting_long_click，选中即保存索引（-1 表示未设置）
                    ArrowPreference(
                        title = getString(R.string.setting_long_click),
                        endActions = {
                            Text(longClickText(), Modifier.padding(end = 6.dp),
                                color = colors.onSurfaceVariant, fontSize = 14.sp)
                        },
                        onClick = {
                            SettingNav.listArray(this@CreateSettingActivity, R.array.setting_long_click) { which ->
                                settings.longClickAction = which
                                longClickAction = which
                            }
                        }
                    )
                    ArrowPreference(
                        title = getString(R.string.setting_fab_position),
                        endActions = {
                            Text(fabNames[fabPosition.coerceIn(0, fabNames.size - 1)],
                                Modifier.padding(end = 6.dp),
                                color = colors.onSurfaceVariant, fontSize = 14.sp)
                        },
                        onClick = {
                            SettingNav.listArray(this@CreateSettingActivity, R.array.fab_position) { which ->
                                fabPosition = which
                                settings.fabPosition = which
                            }
                        }
                    )
                }
            }
            item {
                SmallTitle("记账")
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    ArrowPreference(
                        title = getString(R.string.setting_create_title2),
                        summary = "记账选项、数字键盘、地理位置",
                        onClick = { startActivity(Intent(this@CreateSettingActivity, DetailSettingActivity::class.java)) }
                    )
                    ArrowPreference(
                        title = getString(R.string.setting_bx),
                        onClick = { startActivity(Intent(this@CreateSettingActivity, BxSettingActivity::class.java)) }
                    )
                    ArrowPreference(
                        title = getString(R.string.setting_link),
                        onClick = { startActivity(Intent(this@CreateSettingActivity, LinkSettingActivity::class.java)) }
                    )
                    // 原版：tvCurrency.setVisibility(x9.d.O ? 8 : 0)
                    if (settings.showCurrency) {
                        ArrowPreference(
                            title = getString(R.string.currency_label),
                            onClick = { SettingNav.open(this@CreateSettingActivity,
                                "dev.shoreninth.rine.misc.CurrencyManageActivity") }
                        )
                    }
                }
            }
            item {
                SmallTitle("语音")
                LedgerCard(Modifier.padding(horizontal = 12.dp)) {
                    SwitchPreference(
                        checked = voiceRemark,
                        onCheckedChange = {
                            voiceRemark = it
                            settings.voiceRemark = it
                        },
                        title = getString(R.string.setting_voice_remark)
                    )
                }
            }
        }
    }
}
