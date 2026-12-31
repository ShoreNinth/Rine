package dev.shoreninth.rine.widget

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.util.AttributeSet
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.res.ResourcesCompat
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.widget.WidgetConfig

/**
 * 金额专用 TextView（原版 com.cxincx.xxjz.widget.AmountTextView）。
 *
 * 1. 统一使用应用内金额字体（`font` / 细体 `font_light`，由 app:lightFont 控制）；
 * 2. 把 "1,234.56" 这类金额转成读屏友好的描述（负号读"负"、点读"点"）。
 */
open class AmountTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatTextView(context, attrs, defStyleAttr) {

    init {
        var lightFont = false
        if (attrs != null) {
            val a = context.obtainStyledAttributes(attrs, intArrayOf(R.attr.lightFont))
            lightFont = a.getBoolean(0, false)
            a.recycle()
        }
        typeface = when {
            // 原版 x9.d.c：设置里切换成"系统字体"
            WidgetConfig.useSystemFont -> Typeface.DEFAULT
            lightFont -> sCustomLightFont
            else -> sCustomFont
        }
    }

    private fun amountDescription(text: CharSequence?): String? {
        if (TextUtils.isEmpty(text)) return null
        val value = text.toString().replace(",", "")
        return when {
            value.startsWith("-") -> "负" + value.substring(1)
            value.startsWith(".") -> "点" + value.substring(1)
            else -> value
        }
    }

    override fun setText(text: CharSequence?, type: TextView.BufferType?) {
        super.setText(text, type)
        contentDescription = amountDescription(text)
    }

    companion object {
        private var sCustomFont: Typeface? = null
        private var sCustomLightFont: Typeface? = null

        /** Application 启动时调用一次（原版在 BaseApplication 中初始化）。 */
        @JvmStatic
        fun initFont(context: Context) {
            sCustomFont = try {
                ResourcesCompat.getFont(context, R.font.font) ?: Typeface.DEFAULT
            } catch (e: Exception) {
                Typeface.DEFAULT
            }
            sCustomLightFont = try {
                ResourcesCompat.getFont(context, R.font.font_light) ?: Typeface.DEFAULT
            } catch (e: Exception) {
                Typeface.DEFAULT
            }
        }

        /** 金额常规字体；未初始化时返回 null（等同系统默认字体）。 */
        @JvmStatic
        fun getFont(): Typeface? = if (WidgetConfig.useSystemFont) Typeface.DEFAULT else sCustomFont

        /** 金额细体（app:lightFont="true"）。 */
        @JvmStatic
        fun getLightFont(): Typeface? =
            if (WidgetConfig.useSystemFont) Typeface.DEFAULT else sCustomLightFont
    }
}
