package dev.shoreninth.rine.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.util.AmountUtils
import kotlin.math.abs
import kotlin.math.round

private const val KEY_FEE_OTHER = "handling_fee_dialog_type"
private const val KEY_FEE_TAB = "transfer_index"
private const val KEY_FEE_RATE1 = "handling_fee_dialog_rate1"
private const val KEY_FEE_RATE2 = "handling_fee_dialog_rate2"
private const val KEY_INTEREST_PRINCIPAL = "interest_dialog_type"

private fun round2(value: Double) = round(value * 100.0) / 100.0

/** 手续费为正，补贴为负。按实收金额计算时，原始输入始终是转出金额。 */
internal fun Context.pickTransferFee(amount: Double, fee: Double, included: Boolean, save: (Double, Boolean) -> Unit) {
    val prefs = getSharedPreferences("detail_create", Context.MODE_PRIVATE)
    val initialMode = when {
        fee < 0 -> 1
        fee > 0 -> 0
        else -> prefs.getInt(KEY_FEE_TAB, 0).coerceIn(0, 1)
    }
    showLedgerPicker { close ->
        var mode by remember { mutableIntStateOf(initialMode) }
        var received by remember { mutableStateOf(prefs.getBoolean(KEY_FEE_OTHER, false)) }
        var include by remember { mutableStateOf(included) }
        var percent by remember { mutableStateOf(false) }
        var fixed by remember { mutableStateOf(if (fee == 0.0) "" else AmountUtils.trim(abs(fee))) }
        var credit by remember { mutableStateOf(if (fee == 0.0) "" else AmountUtils.trim((amount - fee).coerceAtLeast(0.0))) }
        val rateKey = if (mode == 0) KEY_FEE_RATE1 else KEY_FEE_RATE2
        var rate by remember(rateKey) { mutableStateOf(prefs.getString(rateKey, "").orEmpty()) }
        val input = when {
            received -> credit
            percent -> rate
            else -> fixed
        }
        val raw = if (input.isEmpty()) 0.0 else input.toDoubleOrNull()
        val value = raw ?: 0.0
        val delta = when {
            received -> amount - value
            percent -> round2(value / 100.0 * amount)
            else -> value
        }
        val signed = round2(if (received || mode == 0) delta else -delta)
        val extra = include && !received
        val sentAmount = if (extra) amount + signed else amount
        val netAmount = if (extra) amount else amount - signed
        val error = when {
            raw == null || !signed.isFinite() -> "请输入有效金额"
            netAmount <= .005 -> getString(R.string.detail_create_handling_fee_error)
            sentAmount <= .005 -> getString(R.string.detail_create_handling_fee_error2)
            else -> null
        }
        PickerPanel("转账差额", close) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LedgerSegments(listOf("手续费", "补贴", "到账金额"), if (received) 2 else mode) { selected ->
                    received = selected == 2
                    if (!received) mode = selected
                    prefs.edit().putBoolean(KEY_FEE_OTHER, received).putInt(KEY_FEE_TAB, mode).apply()
                }
                if (!received) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PickerChip("按金额", !percent, Modifier.weight(1f)) { percent = false }
                        PickerChip("按费率", percent, Modifier.weight(1f)) { percent = true }
                    }
                }
                val label = when {
                    received -> "到账金额"
                    percent -> "费率（%）"
                    mode == 0 -> "手续费"
                    else -> "补贴"
                }
                MoneyField(label, input, 13) { next ->
                    when {
                        received -> credit = next
                        percent -> rate = next
                        else -> fixed = next
                    }
                }
                if (!received) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PickerChip("固定到账金额", include, Modifier.weight(1f)) { include = true }
                        PickerChip("固定转出金额", !include, Modifier.weight(1f)) { include = false }
                    }
                }
                val kind = if (signed < 0) "补贴" else "手续费"
                val summary = "转出 " + AmountUtils.trim(sentAmount) + "，到账 " + AmountUtils.trim(netAmount) +
                    "，" + kind + " " + AmountUtils.trim(abs(signed))
                LedgerNotice(error ?: summary, error = error != null)
            }
            PickerConfirm {
                if (error == null) {
                    if (!received && percent) prefs.edit().putString(rateKey, rate).apply()
                    close()
                    save(signed, extra)
                }
            }
        }
    }
}

internal fun Context.pickInterest(amount: Double, initial: Double, save: (Double) -> Unit) {
    val prefs = getSharedPreferences("detail_create", Context.MODE_PRIVATE)
    showLedgerPicker { close ->
        var byPrincipal by remember { mutableStateOf(prefs.getBoolean(KEY_INTEREST_PRINCIPAL, false)) }
        var input by remember {
            val current = if (byPrincipal) (amount - initial).coerceAtLeast(0.0) else initial
            mutableStateOf(if (initial > 0) AmountUtils.trim(current) else "")
        }
        val value = if (input.isEmpty() && !byPrincipal) 0.0 else input.toDoubleOrNull()
        val interest = round2(if (byPrincipal) amount - (value ?: 0.0) else value ?: 0.0)
        val error = when {
            value == null -> "请输入有效金额"
            interest < 0 -> "本金不能超过交易总额"
            interest > amount -> getString(R.string.detail_create_interest_error)
            else -> null
        }
        PickerPanel("还款利息", close) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LedgerSegments(listOf("输入利息", "输入本金"), if (byPrincipal) 1 else 0) { index ->
                    byPrincipal = index == 1
                    prefs.edit().putBoolean(KEY_INTEREST_PRINCIPAL, byPrincipal).apply()
                    input = ""
                }
                MoneyField(if (byPrincipal) "本金" else "利息", input, 13) { input = it }
                LedgerNotice(error ?: getString(R.string.detail_create_interest3, AmountUtils.trim(interest),
                    AmountUtils.trim(amount), AmountUtils.trim(amount - interest)), error = error != null)
            }
            PickerConfirm { if (error == null) { close(); save(interest) } }
        }
    }
}
