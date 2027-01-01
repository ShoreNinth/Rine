package dev.shoreninth.rine.widget

import dev.shoreninth.rine.ui.showLedgerMessage
import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.widget.WidgetUtils

/**
 * "?" 图标 + 点击弹说明的提示控件（原版 com.cxincx.xxjz.widget.CommonTipView）。
 *
 * 属性：app:tip_text（内容）、app:tip_title（标题）
 */
open class CommonTipView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatImageView(context, attrs, defStyleAttr) {

    private var tipTitle: String? = null
    private var tipContent: String? = null

    init {
        if (attrs != null) {
            val a = context.obtainStyledAttributes(attrs, intArrayOf(R.attr.tip_text, R.attr.tip_title))
            val text = a.getString(0)
            val title = a.getString(1)
            a.recycle()
            setTips(title, text)
        }
        val padding = WidgetUtils.dp(context, 8f)
        setPadding(padding, padding, padding, padding)
        setImageResource(R.drawable.ic_ui_help)
        setBackgroundResource(WidgetUtils.selectableItemBackgroundBorderless(context))
    }

    fun setTips(text: String?) {
        setTips(null, text)
    }

    fun setTips(title: String?, text: String?) {
        tipTitle = title
        tipContent = text
        setOnClickListener { showTipsDialog() }
    }

    private fun showTipsDialog() {
        context.showLedgerMessage(tipTitle, tipContent, context.getText(R.string.tip_confirm))
    }
}
