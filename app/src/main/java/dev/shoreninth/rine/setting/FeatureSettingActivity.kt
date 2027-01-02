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
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SwitchPreference

/**
 * 功能开关（原版 com.cxincx.xxjz.setting.FeatureSettingActivity，布局 setting_feature_activity.xml）。
 *
 * 原版 initView 的 8 个开关与判定：
 * 角色 / 商家 / 标签 / 币种 / 优惠 —— 勾选 = 功能开启（对应 hide_x 取反）；
 * 预算 —— !hide_budget；多账本 —— !hide_book；收入大类 —— 直接取开关值。
 * 原版这几个开关带 VIP 校验（o1.a.w），免费版没有会员体系，这里直接生效。
 */
class FeatureSettingActivity : LedgerPage() {

    private val settings by lazy { Settings.get(this) }

    @Composable
    override fun Content() {
        // 本地状态驱动开关动画，落库在 onCheckedChange 内
        var showBudget by remember { mutableStateOf(settings.showBudget) }
        var showTag by remember { mutableStateOf(settings.showTag) }
        var showMember by remember { mutableStateOf(settings.showMember) }
        var showShop by remember { mutableStateOf(settings.showShop) }
        var showBook by remember { mutableStateOf(!settings.hideBookBar) }
        var showCurrency by remember { mutableStateOf(settings.showCurrency) }
        var showPreferential by remember { mutableStateOf(settings.showPreferential) }
        var showIncomeBig by remember { mutableStateOf(settings.showIncomeBig) }

        Page(getString(R.string.setting_feature)) {
            item {
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(top = 4.dp)) {
                    SwitchPreference(
                        checked = showBudget,
                        onCheckedChange = { showBudget = it; settings.showBudget = it },
                        title = getString(R.string.budget_label)
                    )
                    SwitchPreference(
                        checked = showTag,
                        onCheckedChange = { showTag = it; settings.showTag = it },
                        title = getString(R.string.detail_tag)
                    )
                    SwitchPreference(
                        checked = showMember,
                        onCheckedChange = { showMember = it; settings.showMember = it },
                        title = getString(R.string.auto_widget_member)
                    )
                    SwitchPreference(
                        checked = showShop,
                        onCheckedChange = { showShop = it; settings.showShop = it },
                        title = getString(R.string.detail_shop_title)
                    )
                    // 多账本：勾选 = 显示账本切换（原版 !x9.d.I）。showBook 在搜索筛选里按「隐藏」语义使用，同步写入
                    SwitchPreference(
                        checked = showBook,
                        onCheckedChange = { checked ->
                            showBook = checked
                            settings.hideBookBar = !checked
                            settings.showBook = !checked
                        },
                        title = getString(R.string.vip_text_book)
                    )
                    SwitchPreference(
                        checked = showCurrency,
                        onCheckedChange = { showCurrency = it; settings.showCurrency = it },
                        title = getString(R.string.currency_title)
                    )
                    SwitchPreference(
                        checked = showPreferential,
                        onCheckedChange = { showPreferential = it; settings.showPreferential = it },
                        title = getString(R.string.detail_create_preferential_title3)
                    )
                    SwitchPreference(
                        checked = showIncomeBig,
                        onCheckedChange = { showIncomeBig = it; settings.showIncomeBig = it },
                        title = getString(R.string.detail_select_big_type_title_income)
                    )
                }
            }
        }
    }
}
