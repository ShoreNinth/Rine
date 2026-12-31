package dev.shoreninth.rine.widget.keyboard

import android.content.Context
import android.content.res.ColorStateList
import com.google.android.material.bottomsheet.BottomSheetDialog
import dev.shoreninth.rine.R
import dev.shoreninth.rine.databinding.WidgetKeyboardDialogBinding

/**
 * 金额键盘弹窗（原版 widget/keyboard/KeyboardDialog + widget_keyboard_dialog.xml）。
 *
 * 原版是 BaseBottomSheetDialog，这里用 BottomSheetDialog 等价实现：
 * - supportNegative = true 时左下功能键是「+/-」（type=1），false 时是「清空」（type=2）
 * - showBalanceEdit 打开顶部「同时修改账户余额」勾选行，并显示原金额
 */
class KeyboardDialog(context: Context) : BottomSheetDialog(context) {

    private val binding: WidgetKeyboardDialogBinding =
        WidgetKeyboardDialogBinding.inflate(layoutInflater)

    private var supportNegative = true
    private var showBalanceEdit = false
    private var balanceEditCheck = false
    private var oldAmount = 0.0
    private var initValue: String? = null
    private var onConfirm: ((Boolean, Boolean) -> Unit)? = null
    private var onTextChange: ((String) -> Unit)? = null

    init {
        setContentView(binding.root)
        binding.keyboard.setBtnSaveText(R.string.action_confirm)
        binding.keyboard.setKbOnConfirmListener(object : OnKbConfirmListener {
            override fun onConfirm(recreate: Boolean, fromCalculator: Boolean) {
                onConfirm?.invoke(recreate, fromCalculator)
                dismiss()
            }
        })
    }

    override fun show() {
        applyConfig()
        super.show()
    }

    private fun applyConfig() {
        binding.keyboard.setType(if (supportNegative) 1 else 2)
        binding.keyboard.setInitValue(initValue)
        binding.keyboard.setKbOnTextChangeListener(object : OnKbTextChangeListener {
            override fun onTextChange(value: String) {
                onTextChange?.invoke(value)
            }
        })
        if (showBalanceEdit) {
            binding.ckbLayout.visibility = android.view.View.VISIBLE
            binding.ckb.isChecked = balanceEditCheck
            binding.tvOldAmount.text = "(原金额 " + dev.shoreninth.rine.core.util.AmountUtils.display(oldAmount, false) + ")"
        } else {
            binding.ckbLayout.visibility = android.view.View.GONE
        }
    }

    /** 键盘当前金额（两位小数）。 */
    fun getValue(): String = binding.keyboard.getValue()

    /** 是否勾选「同时修改账户余额」。 */
    fun isBalanceEditChecked(): Boolean = showBalanceEdit && binding.ckb.isChecked

    fun setSupportNegative(enable: Boolean) {
        supportNegative = enable
    }

    fun setInitValue(value: String?) {
        initValue = value
    }

    fun setInitValue(value: Double) {
        initValue = dev.shoreninth.rine.core.util.AmountUtils.plain(value)
    }

    fun setKbOnConfirmListener(listener: ((Boolean, Boolean) -> Unit)?) {
        onConfirm = listener
    }

    fun setKbOnTextChangeListener(listener: ((String) -> Unit)?) {
        onTextChange = listener
    }

    fun setShowBalanceEdit(show: Boolean, checked: Boolean, old: Double) {
        showBalanceEdit = show
        balanceEditCheck = checked
        oldAmount = old
    }
}
