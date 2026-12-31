package dev.shoreninth.rine.widget

import android.content.Context
import android.view.View
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialog
import dev.shoreninth.rine.databinding.BaseDayPickerDialogBinding

/**
 * 日期数字选择弹窗（原版 com.cxincx.base.widget.DayPickerDialog）。
 *
 * 底部 5 列数字网格，默认 1..28；点击数字回调 0 基下标与数字本身。
 */
class DayPickerDialog(context: Context) : BottomSheetDialog(context) {

    private val binding: BaseDayPickerDialogBinding =
        BaseDayPickerDialogBinding.inflate(layoutInflater)
    private var count = 28
    private var title: String? = null
    private var listener: ((index: Int, day: Int) -> Unit)? = null

    init {
        setContentView(binding.root)
        val childCount = binding.layout.childCount
        for (i in 0 until childCount) {
            val child = binding.layout.getChildAt(i)
            if (i >= count) {
                child.visibility = View.GONE
            } else {
                child.setOnClickListener { view ->
                    val day = (view as TextView).text.toString().toIntOrNull() ?: 0
                    if (day > 0) listener?.invoke(day - 1, day)
                    dismiss()
                }
            }
        }
        // 标题为空时保留布局自带的「请选择日期」，与原版 DayPickerDialog 一致
        if (!title.isNullOrEmpty()) binding.tvTitle.text = title
    }

    fun setCount(value: Int) {
        count = value
        val childCount = binding.layout.childCount
        for (i in 0 until childCount) {
            binding.layout.getChildAt(i).visibility = if (i >= count) View.GONE else View.VISIBLE
        }
    }

    fun setTitle(value: String?) {
        title = value
        if (value != null) {
            binding.tvTitle.visibility = View.VISIBLE
            binding.tvTitle.text = value
        }
    }

    fun setListener(value: (index: Int, day: Int) -> Unit) {
        listener = value
    }

    companion object {
        fun show(context: Context, title: String? = null, count: Int = 28, listener: (index: Int, day: Int) -> Unit) {
            val dialog = DayPickerDialog(context)
            dialog.setCount(count)
            dialog.setTitle(title)
            dialog.setListener(listener)
            dialog.show()
        }
    }
}
