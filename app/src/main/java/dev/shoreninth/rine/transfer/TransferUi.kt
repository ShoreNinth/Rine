package dev.shoreninth.rine.transfer

import dev.shoreninth.rine.ui.chooseOne
import dev.shoreninth.rine.ui.chooseMany
import android.content.Context
import android.view.View
import android.widget.Toast
import dev.shoreninth.rine.ui.DatePanel
import dev.shoreninth.rine.ui.DatePart
import dev.shoreninth.rine.ui.showLedgerPicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dev.shoreninth.rine.core.util.DateUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 导入 / 导出 / 备份共用的界面小工具（日期选择、账本选择、提示）。 */
object TransferUi {

    fun toast(context: Context?, message: CharSequence?) {
        if (context == null || message.isNullOrEmpty()) return
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun pickDay(context: Context, title: String, selection: Long, onPick: (Long) -> Unit) {
        context.showLedgerPicker { close ->
            DatePanel(selection, DatePart.DATE, close, title = title) {
                close()
                onPick(DateUtils.dayStart(it))
            }
        }
    }

    fun dayEnd(localMillis: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = DateUtils.dayStart(localMillis)
        cal.add(Calendar.DAY_OF_MONTH, 1)
        return cal.timeInMillis
    }

    fun dateText(time: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(time))

    /** 日期 + 时分：yyyy-MM-dd HH:mm */
    fun dateTimeText(time: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(time))

    /** 单选对话框。 */
    fun singleChoice(
        context: Context,
        title: CharSequence,
        items: Array<CharSequence>,
        checkedIndex: Int,
        onPick: (Int) -> Unit
    ) {
        if (items.isEmpty()) return
        context.chooseOne(title, items.toList(), checkedIndex, onPick)
    }

    /**
     * 纯列表选择（原版 `dialog.d.k`：MaterialAlertDialogBuilder.setItems，无标题、无取消按钮）。
     * 用于「账单图片」「数据项」这类原版直接 setItems 的弹窗。
     */
    fun listPick(context: Context, items: List<String>, onPick: (Int) -> Unit) {
        if (items.isEmpty()) return
        context.chooseOne("请选择", items, -1, onPick)
    }

    /** 多选对话框（导出字段）。 */
    fun multiChoice(
        context: Context,
        title: CharSequence,
        items: Array<CharSequence>,
        checked: BooleanArray,
        onDone: (BooleanArray) -> Unit
    ) {
        context.chooseMany(title, items.toList(), checked, onDone)
    }

    fun show(view: View?, visible: Boolean) {
        view?.visibility = if (visible) View.VISIBLE else View.GONE
    }
}
