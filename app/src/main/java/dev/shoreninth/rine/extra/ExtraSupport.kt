package dev.shoreninth.rine.extra

import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.inputLedgerText
import dev.shoreninth.rine.ui.showLedgerPicker
import dev.shoreninth.rine.ui.NumberInputPanel
import androidx.compose.ui.text.input.KeyboardType
import dev.shoreninth.rine.ui.pickLedgerDate
import android.content.Context
import android.widget.Toast
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.UiUtils

/**
 * extra 包（明细 / 预算 / 图表补充页与通用页面）共用的界面小工具。
 *
 * 原版这些能力来自 com.cxincx.xxjz.widget.dialog.d / q2.j / f1.b，
 * 新工程里其他模块已经各自实现了一份，这里只保留 extra 页面用到的部分。
 */

internal fun extraToast(context: Context?, text: CharSequence?) {
    if (context == null || text.isNullOrEmpty()) return
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

internal fun extraToast(context: Context?, resId: Int) {
    if (context == null || resId == 0) return
    Toast.makeText(context, resId, Toast.LENGTH_SHORT).show()
}

/** 当前账本 id；未初始化时退回内置账本 1（与原版 q.c() 的兜底一致）。 */
internal fun extraBookId(context: Context): Long =
    Settings.get(context).currentBookId.takeIf { it > 0L } ?: 1L

internal fun extraDp(context: Context, value: Float): Int = UiUtils.dp(context, value)

/** 单按钮说明弹窗（原版 widget.dialog.d.u）。 */
internal fun extraMessage(context: Context, title: CharSequence?, message: CharSequence?) {
    context.showLedgerMessage(title, message)
}

internal fun extraConfirm(context: Context, title: CharSequence?, message: CharSequence?, onConfirm: () -> Unit) {
    context.showLedgerMessage(title, message, onConfirm = onConfirm)
}

internal fun extraInputText(
    context: Context,
    title: CharSequence?,
    initial: String?,
    hint: CharSequence?,
    onResult: (String) -> Unit
) {
    context.inputLedgerText(title, initial, hint, save = onResult)
}

internal fun extraInputAmount(
    context: Context,
    title: CharSequence?,
    initial: Double,
    allowNegative: Boolean,
    onResult: (Double) -> Unit
) {
    context.showLedgerPicker { close ->
        NumberInputPanel(title?.toString() ?: "金额", if (initial == 0.0) "" else AmountUtils.trim(initial), close,
            hint = "0.00", keyboard = if (allowNegative) KeyboardType.Text else KeyboardType.Decimal,
            error = "请输入有效金额", parse = { text ->
                text.toDoubleOrNull()?.takeIf { it.isFinite() && (allowNegative || it >= 0.0) }
            }, save = onResult)
    }
}

internal fun extraPickDate(context: Context, initial: Long, onPick: (Long) -> Unit) {
    context.pickLedgerDate(initial) { onPick(dev.shoreninth.rine.core.util.DateUtils.dayStart(it)) }
}

/** 长按拖动排序（ItemTouchHelper，仅上下移动）。 */
internal object ExtraDrag {

    fun attach(
        recyclerView: RecyclerView,
        canDrag: (Int) -> Boolean = { true },
        onMove: (from: Int, to: Int) -> Unit
    ) {
        val callback = object : ItemTouchHelper.Callback() {
            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                val position = viewHolder.bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION || !canDrag(position)) return 0
                return makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION || from == to) {
                    return false
                }
                if (!canDrag(from) || !canDrag(to)) return false
                onMove(from, to)
                recyclerView.adapter?.notifyItemMoved(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun isLongPressDragEnabled(): Boolean = true

            override fun isItemViewSwipeEnabled(): Boolean = false
        }
        ItemTouchHelper(callback).attachToRecyclerView(recyclerView)
    }
}

/** LongArray 判等（原版 utils.a.f 用于比较选择结果）。 */
internal fun extraArraysEqual(first: LongArray?, second: LongArray?): Boolean {
    if (first == null && second == null) return true
    if (first == null || second == null) return false
    if (first.size != second.size) return false
    val a = first.sortedArray()
    val b = second.sortedArray()
    return a.contentEquals(b)
}

/** LongArray → 逗号串（日志/存储用）。 */
internal fun extraJoinIds(ids: LongArray?): String =
    ids?.toList()?.joinToString(",") ?: ""

/** IntArray? ↔ LongArray? 互转（原版 k0.a.i）。 */
internal fun IntArray?.toLongArrayOrNull(): LongArray? =
    this?.map { it.toLong() }?.toLongArray()

internal fun LongArray?.toIntArrayOrNull(): IntArray? =
    this?.map { it.toInt() }?.toIntArray()
