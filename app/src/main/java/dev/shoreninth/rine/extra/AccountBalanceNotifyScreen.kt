package dev.shoreninth.rine.extra

import android.content.res.Configuration
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.ui.LedgerTheme

/** 余额提醒页面不可变 UI 状态。 */
@Immutable
data class AccountBalanceNotifyUiState(
    val enabled: Boolean = false,
    val isCredit: Boolean = false,
    val isGreater: Boolean = false,
    val amount: Double = 0.0,
    val accountName: String = "",
    val amountCompact: Boolean = false,
    val useSystemFont: Boolean = false
)

/** 余额提醒 Compose UI 测试标记。 */
object AccountBalanceNotifyTestTags {
    const val ROOT = "account_balance_notify_root"
    const val SWITCH_ROW = "account_balance_notify_switch_row"
    const val SETTINGS_CONTAINER = "account_balance_notify_settings"
    const val PREVIEW_CARD = "account_balance_notify_preview"
    const val TYPE_ROW = "account_balance_notify_type_row"
    const val AMOUNT_ROW = "account_balance_notify_amount_row"
    const val SAVE_BUTTON = "account_balance_notify_save_button"
}

/** 余额提醒无状态内容区域（对应原 `account_balance_notify_activity.xml`）。 */
@Composable
fun AccountBalanceNotifyContent(
    state: AccountBalanceNotifyUiState,
    onEnabledChange: (Boolean) -> Unit,
    onChooseType: () -> Unit,
    onInputAmount: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val useDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && Settings.get(context).dynamicTheme
    val colorScheme = if (useDynamic) {
        MaterialTheme.colorScheme
    } else {
        MaterialTheme.colorScheme.copy(
            primary = colorResource(R.color.md_theme_primary),
            onPrimary = colorResource(R.color.md_theme_onPrimary),
            primaryContainer = colorResource(R.color.md_theme_primaryContainer),
            onPrimaryContainer = colorResource(R.color.md_theme_onPrimaryContainer),
            surface = colorResource(R.color.md_theme_surface),
            onSurface = colorResource(R.color.md_theme_onSurface),
            surfaceVariant = colorResource(R.color.md_theme_surfaceVariant),
            onSurfaceVariant = colorResource(R.color.md_theme_onSurfaceVariant),
            surfaceContainerLow = colorResource(R.color.md_theme_surfaceContainerLow),
            surfaceContainerHighest = colorResource(R.color.md_theme_surfaceContainerHighest),
            outline = colorResource(R.color.md_theme_outline),
            outlineVariant = colorResource(R.color.md_theme_outlineVariant)
        )
    }

    val subTitleRes = if (state.isCredit) {
        R.string.account_balance_open_sub_credit
    } else {
        R.string.account_balance_open_sub
    }

    MaterialTheme(colorScheme = colorScheme) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .testTag(AccountBalanceNotifyTestTags.ROOT)
        ) {
            BalanceNotifySwitchRow(
                title = stringResource(R.string.account_balance_open),
                subTitle = stringResource(subTitleRes),
                checked = state.enabled,
                onCheckedChange = onEnabledChange,
                modifier = Modifier.testTag(AccountBalanceNotifyTestTags.SWITCH_ROW)
            )

            if (state.enabled) {
                val directionText = stringResource(
                    if (state.isGreater) R.string.account_balance_greater else R.string.account_balance_less
                )
                val conditionText = directionText + AmountUtils.display(state.amount, state.amountCompact)
                val previewRes = if (state.isCredit) {
                    R.string.account_balance_preview_credit
                } else {
                    R.string.account_balance_preview
                }
                val previewText = stringResource(previewRes, state.accountName, conditionText)
                val amountText = AmountUtils.trim(state.amount)
                val customAmountFont = remember { FontFamily(Font(R.font.font)) }
                val amountFontFamily = if (state.useSystemFont) FontFamily.Default else customAmountFont

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(AccountBalanceNotifyTestTags.SETTINGS_CONTAINER)
                ) {
                    BalanceNotifyPreviewCard(
                        text = previewText,
                        modifier = Modifier.testTag(AccountBalanceNotifyTestTags.PREVIEW_CARD)
                    )

                    BalanceNotifyValueRow(
                        title = stringResource(R.string.account_balance_type),
                        value = directionText,
                        iconRes = R.drawable.ic_arrow_up_down,
                        onClick = onChooseType,
                        modifier = Modifier.testTag(AccountBalanceNotifyTestTags.TYPE_ROW)
                    )

                    BalanceNotifyValueRow(
                        title = stringResource(R.string.account_balance_amount),
                        value = amountText,
                        iconRes = R.drawable.ic_arrow_right,
                        valueFontFamily = amountFontFamily,
                        onClick = onInputAmount,
                        modifier = Modifier.testTag(AccountBalanceNotifyTestTags.AMOUNT_ROW)
                    )
                }
            }

            Button(
                onClick = onSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 16.dp, end = 16.dp)
                    .testTag(AccountBalanceNotifyTestTags.SAVE_BUTTON)
            ) {
                Text(text = stringResource(R.string.action_save))
            }
        }
    }
}

@Composable
private fun BalanceNotifySwitchRow(
    title: String,
    subTitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = dimensionResource(R.dimen.setting_item_height))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subTitle,
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.padding(start = 24.dp)
        )
    }
}

@Composable
private fun BalanceNotifyPreviewCard(
    text: String,
    modifier: Modifier = Modifier
) {
    val cardRadius = dimensionResource(R.dimen.card_radius).coerceAtLeast(0.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .heightIn(min = dimensionResource(R.dimen.item_height)),
        shape = RoundedCornerShape(cardRadius),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_circle_small),
                contentDescription = null,
                modifier = Modifier.size(7.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    lineHeight = TextUnit.Unspecified,
                    platformStyle = PlatformTextStyle(includeFontPadding = true)
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun BalanceNotifyValueRow(
    title: String,
    value: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    valueFontFamily: FontFamily? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = dimensionResource(R.dimen.setting_item_height))
            .clickable(onClick = onClick)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = valueFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AccountBalanceNotifyDisabledPreview() {
    LedgerTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            AccountBalanceNotifyContent(
                state = AccountBalanceNotifyUiState(
                    enabled = false,
                    accountName = "招商银行"
                ),
                onEnabledChange = {},
                onChooseType = {},
                onInputAmount = {},
                onSave = {}
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AccountBalanceNotifyNormalEnabledPreview() {
    LedgerTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            AccountBalanceNotifyContent(
                state = AccountBalanceNotifyUiState(
                    enabled = true,
                    isCredit = false,
                    isGreater = false,
                    amount = 1000.0,
                    accountName = "招商银行",
                    amountCompact = false
                ),
                onEnabledChange = {},
                onChooseType = {},
                onInputAmount = {},
                onSave = {}
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AccountBalanceNotifyCreditEnabledPreview() {
    LedgerTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            AccountBalanceNotifyContent(
                state = AccountBalanceNotifyUiState(
                    enabled = true,
                    isCredit = true,
                    isGreater = true,
                    amount = 5000.0,
                    accountName = "招商信用卡",
                    amountCompact = false
                ),
                onEnabledChange = {},
                onChooseType = {},
                onInputAmount = {},
                onSave = {}
            )
        }
    }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AccountBalanceNotifyDarkPreview() {
    LedgerTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            AccountBalanceNotifyContent(
                state = AccountBalanceNotifyUiState(
                    enabled = true,
                    isCredit = false,
                    isGreater = false,
                    amount = 1000.0,
                    accountName = "招商银行",
                    amountCompact = false
                ),
                onEnabledChange = {},
                onChooseType = {},
                onInputAmount = {},
                onSave = {}
            )
        }
    }
}
