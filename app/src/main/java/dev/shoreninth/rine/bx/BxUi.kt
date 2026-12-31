package dev.shoreninth.rine.bx

import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.chooseOne
import dev.shoreninth.rine.ui.showLedgerPicker
import dev.shoreninth.rine.ui.AmountPanel
import android.content.Context
import android.widget.Toast
import dev.shoreninth.rine.ui.DatePart
import dev.shoreninth.rine.ui.pickLedgerDate
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.AccountEntity
import java.util.Calendar

/**
 * 报销 / 预收预支页面共用的小工具：账户选择、金额输入、日期 / 时间选择、提示。
 *
 */
object BxUi {


    fun toast(context: Context, message: CharSequence?) {
        if (message.isNullOrEmpty()) return
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun toast(context: Context, resId: Int) {
        Toast.makeText(context, resId, Toast.LENGTH_SHORT).show()
    }

    /** 单选账户（对应原版账户选择对话框）。 */
    fun showAccountPicker(
        context: Context,
        accounts: List<AccountEntity>,
        selectedId: Long,
        titleRes: Int,
        onPick: (AccountEntity) -> Unit
    ) {
        if (accounts.isEmpty()) {
            toast(context, R.string.account_empty_tip)
            return
        }
        val checked = accounts.indexOfFirst { it.id == selectedId }
        context.chooseOne(context.getText(titleRes), accounts.map { it.name }, checked) { onPick(accounts[it]) }
    }

    fun showAmountInput(context: Context, titleRes: Int, initial: Double, onPick: (Double) -> Unit) {
        context.showLedgerPicker { close ->
            AmountPanel(context.getString(titleRes), initial, close, allowZero = false, save = onPick)
        }
    }

    fun pickDate(context: Context, initial: Long, onPick: (Long) -> Unit) =
        context.pickLedgerDate(initial, onPick = onPick)

    fun pickTime(context: Context, initial: Long, onPick: (Long) -> Unit) =
        context.pickLedgerDate(initial, DatePart.TIME, onPick)

    /** 日期 + 时分合并成时间戳。 */
    fun combine(dateTime: Long, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            timeInMillis = dateTime
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    /** 二次确认（对齐原版 DialogHelper）。 */
    fun confirm(
        context: Context,
        titleRes: Int,
        messageRes: Int,
        positiveRes: Int = R.string.action_confirm,
        onConfirm: () -> Unit
    ) {
        confirm(context, titleRes, context.getString(messageRes), positiveRes, onConfirm)
    }

    /** 二次确认（带格式化文案）。 */
    fun confirm(
        context: Context,
        titleRes: Int,
        message: CharSequence,
        positiveRes: Int = R.string.action_confirm,
        onConfirm: () -> Unit
    ) {
        context.showLedgerMessage(context.getText(titleRes), message, context.getText(positiveRes), onConfirm = onConfirm)
    }
}
