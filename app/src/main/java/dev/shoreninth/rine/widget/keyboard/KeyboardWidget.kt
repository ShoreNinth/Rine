package dev.shoreninth.rine.widget.keyboard

import android.animation.ValueAnimator
import android.content.Context
import android.text.TextUtils
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import com.google.android.material.button.MaterialButton
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.UiUtils
import dev.shoreninth.rine.databinding.WidgetKeyboardBinding
import java.math.BigDecimal
import java.math.RoundingMode

/** 键盘确认回调：recreate=「再记」，fromCalculator=计算器求值确认。 */
interface OnKbConfirmListener {
    fun onConfirm(recreate: Boolean, fromCalculator: Boolean)
}

/** 键盘金额变化回调：value 为两位小数字符串（空为 "0.00"，负号为 "-"）。 */
interface OnKbTextChangeListener {
    fun onTextChange(value: String)
}

/**
 * 金额键盘（原版 KeyboardWidget）。
 * 4×3 数字网格 + 退格/功能键/保存键，可选运算符列（计算器）。
 * 输入规则：最多 2 位小数、整数最多 10 位、前导 0 归一、负号仅 type==1 可用。
 */
class KeyboardWidget @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr), View.OnClickListener {

    private val binding: WidgetKeyboardBinding =
        WidgetKeyboardBinding.inflate(LayoutInflater.from(context), this, false)

    private var textChangeListener: OnKbTextChangeListener? = null
    private var confirmListener: OnKbConfirmListener? = null

    /** 当前金额字符串 */
    private var value = "0"

    /** 初始值（用于显示回退） */
    private var initValue: String? = null

    /** 0=支出/收入/借贷(再记) 1=正负切换 2=清空 3=删除 */
    private var type = 0

    /** 默认是否展开运算符列 */
    private var showOperator = false

    /** 计算模式 */
    private var calculating = false
    private var lastSaveText: String? = null
    private var lastRecreateText: String? = null

    init {
        // 原版键盘构造读 keyboard_show_calculate，这里沿用设置页写的 flag key
        showOperator = Settings.get(context).flag("keyboard_show_calculator")
        if (Settings.get(context).flag("keyboard_large")) {
            binding.keyboardLayoutKeyboard.layoutParams = binding.keyboardLayoutKeyboard.layoutParams.apply {
                height = UiUtils.dp(context, 256f)
            }
            val calcLp = binding.keyboardLayoutCalculate.layoutParams
            calcLp.width = UiUtils.dp(context, 56f)
            binding.keyboardLayoutCalculate.layoutParams = calcLp
        }
        addView(binding.root)

        if (Settings.get(context).flag("keyboard_reverse")) {
            binding.btn00.text = "7"; binding.btn01.text = "8"; binding.btn02.text = "9"
            binding.btn10.text = "4"; binding.btn11.text = "5"; binding.btn12.text = "6"
            binding.btn20.text = "1"; binding.btn21.text = "2"; binding.btn22.text = "3"
        }
        binding.keyboardTvDisplay.visibility = View.GONE
        binding.keyboardTvDisplay.alpha = 0f

        listOf(
            binding.btn00, binding.btn01, binding.btn02,
            binding.btn10, binding.btn11, binding.btn12,
            binding.btn20, binding.btn21, binding.btn22,
            binding.btnZero, binding.btnDecimal,
            binding.keyboardBtnSaveAndRecreate, binding.keyboardBtnSave,
            binding.keyboardBtnClear, binding.btnCalculate,
            binding.btnCalculate1, binding.btnCalculate2, binding.btnCalculate3, binding.btnCalculate4
        ).forEach { it.setOnClickListener(this) }

        binding.keyboardBtnClear.setOnLongClickListener {
            // 原版 setting/d case2：非计算模式清金额，计算模式清空表达式
            if (calculating) setDisplay("") else setAmount("0")
            true
        }
        // 原版 KeyboardWidget 构造末尾 a()：设置开启时默认展开运算符列（不进计算模式）
        applyOperatorVisibility(showOperator, false)
    }

    // ---------------- 对外 API ----------------

    fun getValue(): String = if ("0" == value && !initValue.isNullOrEmpty()) initValue!! else value

    fun setValue(text: String?) {
        this.value = text ?: "0"
        if (!calculating) return
        val current = binding.keyboardTvDisplay.text?.toString() ?: return
        if (current.isEmpty()) return
        val last = current[current.length - 1]
        if (!isOperator(last)) return
        setDisplay(text + last)
    }

    fun setInitValue(text: String?) {
        initValue = text
    }

    fun setType(newType: Int) {
        type = newType
        when (newType) {
            1 -> {
                binding.keyboardBtnSaveAndRecreate.visibility = View.VISIBLE
                binding.keyboardBtnSaveAndRecreate.text = "+/-"
                binding.keyboardBtnSaveAndRecreate.textSize = 20f
            }
            2 -> {
                binding.keyboardBtnSaveAndRecreate.visibility = View.VISIBLE
                binding.keyboardBtnSaveAndRecreate.setText(R.string.action_clear)
                binding.keyboardBtnSaveAndRecreate.textSize = 14f
            }
            3 -> {
                binding.keyboardBtnSaveAndRecreate.visibility = View.VISIBLE
                binding.keyboardBtnSaveAndRecreate.setText(R.string.action_delete)
                binding.keyboardBtnSaveAndRecreate.setTextColor(
                    context.getColor(R.color.md_theme_error)
                )
                binding.keyboardBtnSaveAndRecreate.textSize = 14f
            }
            else -> {
                binding.keyboardBtnSaveAndRecreate.visibility = View.VISIBLE
                binding.keyboardBtnSaveAndRecreate.setText(R.string.action_save_restart)
                binding.keyboardBtnSaveAndRecreate.textSize = 14f
            }
        }
    }

    fun setKbOnConfirmListener(listener: OnKbConfirmListener?) {
        confirmListener = listener
    }

    fun setKbOnTextChangeListener(listener: OnKbTextChangeListener?) {
        textChangeListener = listener
    }

    fun setShowOperatorByDefault(show: Boolean) {
        if (showOperator != show) {
            showOperator = show
            applyOperatorVisibility(show, false)
        }
    }

    fun setBtnSaveText(resId: Int) {
        binding.keyboardBtnSave.setText(resId)
    }

    // ---------------- 内部逻辑 ----------------

    private fun applyOperatorVisibility(show: Boolean, animate: Boolean) {
        val calc = binding.keyboardLayoutCalculate
        val width = UiUtils.dp(context, if (Settings.get(context).flag("keyboard_large")) 56f else 48f)
        if (!show) {
            calc.visibility = View.GONE
            (calc.layoutParams as LinearLayout.LayoutParams).width = 0
            calc.layoutParams = calc.layoutParams
            return
        }
        calc.visibility = View.VISIBLE
        if (!animate) {
            (calc.layoutParams as LinearLayout.LayoutParams).width = width
            calc.layoutParams = calc.layoutParams
            calc.alpha = 1f
            return
        }
        ValueAnimator.ofInt(0, width).apply {
            duration = 200
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { anim ->
                val lp = calc.layoutParams as LinearLayout.LayoutParams
                lp.width = anim.animatedValue as Int
                calc.layoutParams = lp
            }
        }.start()
        calc.alpha = 0f
        calc.animate().alpha(1f).setDuration(200)
            .setInterpolator(AccelerateDecelerateInterpolator()).start()
    }

    private fun setDisplay(text: String) {
        binding.keyboardTvDisplay.text = text
    }

    /** 设置金额并回调（原版 j(String)）。 */
    private fun setAmount(text: String) {
        value = text
        initValue = null
        val listener = textChangeListener ?: return
        val formatted = when {
            text.isEmpty() -> "0.00"
            text == "-" -> "-"
            else -> {
                val negZero = text.startsWith("-") &&
                    text.substring(1).let { it.isNotEmpty() && it.matches(Regex("^(0+\\.?0*|\\.0+)$")) }
                if (negZero) "-0.00"
                else try {
                    BigDecimal(text).setScale(2, RoundingMode.HALF_UP).toString()
                } catch (e: Exception) {
                    text
                }
            }
        }
        listener.onTextChange(formatted)
    }

    /** 按键输入（原版 f(char)）。 */
    private fun input(c: Char) {
        android.util.Log.d("KB", "input char=" + c + " calculating=" + calculating + " value=" + value)
        if (calculating) {
            var current = binding.keyboardTvDisplay.text?.toString() ?: ""
            if (c == '.') {
                if (current.isEmpty()) current = "0"
                else if (current[current.length - 1] == '.') return
            }
            val next = when {
                !isOperator(c) -> current + c
                current.isEmpty() -> "0"
                else -> {
                    val last = current[current.length - 1]
                    if (isOperator(last)) {
                        if (last == c) return
                        current.dropLast(1) + c
                    } else current + c
                }
            }
            setDisplay(next)
            return
        }

        var candidate = when {
            value == "-" -> if (c == '.') "-0." else value + c
            value.length == 1 && value == "0" -> if (c == '.') "0." else c.toString()
            else -> value + c
        }
        if (candidate.matches(Regex("^(\\-?)[0-9]*\\.?[0-9]{0,2}$|^\\-$"))) {
            if (candidate != "-") {
                var intPart = if (candidate.contains(".")) candidate.substring(0, candidate.indexOf('.')) else candidate
                if (intPart.startsWith("-")) intPart = intPart.substring(1)
                if (intPart.isNotEmpty() && intPart.length > 10) return
            }
            setAmount(candidate)
        }
    }

    private fun isOperator(c: Char): Boolean = c == '+' || c == '-' || c == '×' || c == '÷'

    /** 退格 */
    private fun backspace() {
        if (calculating) {
            val current = binding.keyboardTvDisplay.text?.toString() ?: return
            if (current.isEmpty()) return
            var next = current.dropLast(1)
            if (next.endsWith(".")) next = next.dropLast(1)
            setDisplay(next)
            return
        }
        val current = if ("0" == value && !initValue.isNullOrEmpty()) {
            AmountUtils.trim(parseDouble(initValue!!))
        } else value
        if (current == "0" || current == "-") {
            setAmount("0")
            return
        }
        if (current.isEmpty()) return
        var next = current.dropLast(1)
        if (next.endsWith(".")) next = next.dropLast(1)
        setAmount(if (next.isEmpty()) "0" else next)
    }

    /** 计算模式：把当前值/初始值写入显示区。 */
    private fun enterCalculator() {
        if (calculating) return
        calculating = true
        lastSaveText = binding.keyboardBtnSave.text?.toString()
        lastRecreateText = binding.keyboardBtnSaveAndRecreate.text?.toString()
        binding.keyboardBtnSave.setIconResource(R.drawable.ic_action_save)
        binding.keyboardBtnSaveAndRecreate.setIconResource(R.drawable.ic_cal_equal)
        binding.keyboardBtnSave.text = ""
        binding.keyboardBtnSaveAndRecreate.text = ""
        binding.keyboardBtnSave.contentDescription = "确定"
        binding.keyboardBtnSaveAndRecreate.contentDescription = "等于"

        val seed = if ("0" == value && !initValue.isNullOrEmpty()) initValue!! else value
        setDisplay(if (seed.isEmpty() || seed == "0") "" else seed)
        binding.keyboardTvDisplay.visibility = View.VISIBLE

        ValueAnimator.ofInt(0, UiUtils.dp(context, 44f)).apply {
            duration = 200
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { anim ->
                val lp = binding.keyboardTvDisplay.layoutParams
                lp.height = anim.animatedValue as Int
                binding.keyboardTvDisplay.layoutParams = lp
            }
        }.start()
        binding.keyboardTvDisplay.alpha = 0f
        binding.keyboardTvDisplay.animate().alpha(1f).setDuration(200)
            .setInterpolator(AccelerateDecelerateInterpolator()).start()
    }

    /** 退出计算模式。 */
    private fun exitCalculator() {
        if (!calculating) return
        calculating = false
        binding.keyboardBtnSave.setIcon(null)
        binding.keyboardBtnSaveAndRecreate.setIcon(null)
        binding.keyboardBtnSave.text = lastSaveText
        binding.keyboardBtnSaveAndRecreate.text = lastRecreateText
        binding.keyboardBtnSave.contentDescription = null
        binding.keyboardBtnSaveAndRecreate.contentDescription = null
        ValueAnimator.ofInt(binding.keyboardTvDisplay.height, 0).apply {
            duration = 200
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { anim ->
                val lp = binding.keyboardTvDisplay.layoutParams
                lp.height = anim.animatedValue as Int
                binding.keyboardTvDisplay.layoutParams = lp
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    binding.keyboardTvDisplay.visibility = View.GONE
                }
            })
        }.start()
        binding.keyboardTvDisplay.animate().alpha(0f).setDuration(200)
            .setInterpolator(AccelerateDecelerateInterpolator()).start()
    }

    /** 确认（原版 b(boolean)）。 */
    private fun confirm(saveResult: Boolean) {
        try {
            val expr = binding.keyboardTvDisplay.text?.toString() ?: ""
            if (expr.isEmpty()) {
                if (saveResult) {
                    setAmount("0")
                    exitCalculator()
                    applyOperatorVisibility(showOperator, true)
                    notifyConfirm()
                }
                return
            }
            var result = evalExpression(expr)
            if (!saveResult) {
                setDisplay(AmountUtils.trim(result))
                return
            }
            if (type != 1 && result < 0) {
                Toast.makeText(context, R.string.common_error_amount_negative, Toast.LENGTH_SHORT).show()
                return
            }
            if (Math.abs(result) > 9.99999999999E9) {
                Toast.makeText(context, R.string.common_error_amount_max, Toast.LENGTH_SHORT).show()
                return
            }
            setAmount(AmountUtils.trim(result))
            exitCalculator()
            applyOperatorVisibility(showOperator, true)
            notifyConfirm()
        } catch (e: Exception) {
            Toast.makeText(context, R.string.calculate_error, Toast.LENGTH_SHORT).show()
        }
    }

    /** 原版 c(double)：type != 0 时计算器求值确认也要回调（原版 dVar.a(false, false)）。 */
    private fun notifyConfirm() {
        if (type == 0) return
        confirmListener?.onConfirm(false, false)
    }

    override fun onClick(view: View) {
        android.util.Log.d("KB", "click id=" + view.id + " tag=" + view.tag + " text=" + (view as? android.widget.TextView)?.text)
        if (Settings.get(context).flag("keyboard_haptic")) UiUtils.haptic(view)

        when (view.id) {
            R.id.keyboard_btn_clear -> backspace()
            R.id.keyboard_btn_save -> {
                if (calculating) confirm(true) else confirmListener?.onConfirm(false, false)
            }
            R.id.btn_calculate -> {
                if (!showOperator) {
                    if (calculating) {
                        exitCalculator(); applyOperatorVisibility(false, true)
                    } else {
                        enterCalculator(); applyOperatorVisibility(true, true)
                    }
                } else {
                    val operatorVisible = binding.keyboardLayoutCalculate.visibility == View.VISIBLE
                    if (calculating) {
                        exitCalculator(); applyOperatorVisibility(false, true)
                    } else if (operatorVisible) {
                        applyOperatorVisibility(false, true)
                    } else {
                        enterCalculator(); applyOperatorVisibility(true, true)
                    }
                }
            }
            R.id.btn_calculate_1, R.id.btn_calculate_2, R.id.btn_calculate_3, R.id.btn_calculate_4 -> {
                val op = (view.tag as? String)?.firstOrNull() ?: return
                if (calculating) {
                    input(op)
                    return
                }
                if (binding.keyboardLayoutCalculate.visibility != View.VISIBLE) {
                    applyOperatorVisibility(true, true)
                }
                enterCalculator()
                var base = value
                if ("0" == base && !initValue.isNullOrEmpty()) {
                    base = AmountUtils.trim(parseDouble(initValue!!))
                }
                setDisplay(base + op)
            }
            R.id.keyboard_btn_save_and_recreate -> when {
                calculating -> confirm(false)
                type == 2 -> setAmount("0")
                type == 1 -> {
                    val v = value
                    when {
                        "0" == v -> setAmount("-")
                        "-" == v -> setAmount("0")
                        v.startsWith("-") -> setAmount(v.substring(1))
                        else -> setAmount("-$v")
                    }
                }
                else -> confirmListener?.onConfirm(true, false)
            }
            else -> {
                val text = (view as MaterialButton).text?.toString().orEmpty()
                if (text.isNotEmpty()) input(text[0])
            }
        }
    }

    // ---------------- 表达式求值（+ - × ÷） ----------------

    private fun evalExpression(expr: String): Double {
        val normalized = expr.replace("×", "*").replace("÷", "/")
        val parser = ExpressionParser(normalized)
        return parser.parse()
    }

    private fun parseDouble(text: String): Double = try {
        text.toDouble()
    } catch (e: Exception) {
        0.0
    }

    /** 简单四则运算解析器（支持小数与一元负号）。 */
    private class ExpressionParser(private val s: String) {
        private var pos = 0

        fun parse(): Double {
            val v = expr()
            if (pos < s.length) throw IllegalArgumentException("bad expr")
            return v
        }

        private fun expr(): Double {
            var v = term()
            while (pos < s.length) {
                when (s[pos]) {
                    '+' -> { pos++; v += term() }
                    '-' -> { pos++; v -= term() }
                    else -> return v
                }
            }
            return v
        }

        private fun term(): Double {
            var v = factor()
            while (pos < s.length) {
                when (s[pos]) {
                    '*' -> { pos++; v *= factor() }
                    '/' -> { pos++; v /= factor() }
                    else -> return v
                }
            }
            return v
        }

        private fun factor(): Double {
            var sign = 1.0
            while (pos < s.length && (s[pos] == '-' || s[pos] == '+')) {
                if (s[pos] == '-') sign = -sign
                pos++
            }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            if (start == pos) throw IllegalArgumentException("number expected")
            return sign * s.substring(start, pos).toDouble()
        }
    }
}