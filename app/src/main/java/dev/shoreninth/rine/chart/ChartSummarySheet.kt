package dev.shoreninth.rine.chart

import android.content.Context
import android.text.TextUtils
import android.view.View
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.ChartSummaryEntity
import dev.shoreninth.rine.databinding.ChartSummaryDialogBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 报表小结弹窗（原版 chart.ChartSummaryDialog，整屏底部弹窗）。
 *
 * 原版行为（ChartSummaryDialog.java:initView / c4.a.java case4）：
 * - 标题 = chart_summary_title（「%s 小结」，%s 是报表标题 yyyy-MM）；
 * - 正文为空：光标进输入框，副标题显示「当前日期 yyyy-MM-dd」；
 * - 正文非空且 time > 0：副标题显示「编辑于 yyyy-MM-dd HH:mm」；
 * - 正文非空但 time = 0：不显示副标题；
 * - 保存：value = 输入内容 trim、time = 当前时间，落库后回调刷新页面。
 */
class ChartSummarySheet(
    context: Context,
    private val entity: ChartSummaryEntity
) : BottomSheetDialog(context) {

    private val binding = ChartSummaryDialogBinding.inflate(layoutInflater)

    /** 点「保存」时回调（正文已 trim，此时弹窗已关闭）。 */
    var onSave: ((String) -> Unit)? = null

    init {
        setContentView(binding.root)
        binding.toolbar.title = context.getString(R.string.chart_summary_title, entity.key.orEmpty())
        binding.toolbar.setNavigationOnClickListener { dismiss() }
        binding.btnSave.setOnClickListener {
            val text = binding.edtValue.text.toString().trim()
            onSave?.invoke(text)
            dismiss()
        }
        binding.edtValue.setText(entity.value.orEmpty())
        bindTime()
        if (TextUtils.isEmpty(entity.value)) {
            binding.edtValue.requestFocus()
            binding.edtValue.post { showKeyboard() }
        }
        applyFullHeight()
    }

    /**
     * 原版 isDefaultMatchParentHeight() = true：整屏高度。
     *
     * 必须等弹窗显示之后再改 design_bottom_sheet 的高度，否则 setContentView 之后的
     * post 还没拿到已挂载的容器，高度会被 BottomSheet 的 wrap_content 覆盖成半屏。
     * 与 BookSelectSheet / BaseBottomSheetDialog 的 onStart 做法一致。
     */
    private fun applyFullHeight() {
        setOnShowListener {
            val bottomSheet = findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?: return@setOnShowListener
            val screenHeight = context.resources.displayMetrics.heightPixels
            bottomSheet.layoutParams.height = screenHeight
            val behavior = BottomSheetBehavior.from(bottomSheet)
            behavior.skipCollapsed = true
            behavior.peekHeight = screenHeight
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            bottomSheet.requestLayout()
        }
    }

    private fun bindTime() {
        if (TextUtils.isEmpty(entity.value)) {
            binding.tvTime.visibility = View.VISIBLE
            binding.tvTime.text = context.getString(
                R.string.chart_summary_subtitle_create,
                format("yyyy-MM-dd", System.currentTimeMillis())
            )
        } else if (entity.time > 0L) {
            binding.tvTime.visibility = View.VISIBLE
            binding.tvTime.text = context.getString(
                R.string.chart_summary_subtitle,
                format("yyyy-MM-dd HH:mm", entity.time)
            )
        } else {
            binding.tvTime.visibility = View.GONE
        }
    }

    private fun showKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE)
            as? android.view.inputmethod.InputMethodManager ?: return
        imm.showSoftInput(binding.edtValue, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
    }

    private fun format(pattern: String, time: Long): String =
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(time))

    companion object {
        /** 打开小结弹窗；[onSave] 在用户点保存时回调（正文已 trim）。 */
        fun show(context: Context, entity: ChartSummaryEntity, onSave: (String) -> Unit): ChartSummarySheet {
            val sheet = ChartSummarySheet(context, entity)
            sheet.onSave = onSave
            sheet.show()
            return sheet
        }
    }
}
