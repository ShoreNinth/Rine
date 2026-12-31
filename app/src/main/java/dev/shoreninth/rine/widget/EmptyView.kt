package dev.shoreninth.rine.widget

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.StringRes
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.widget.WidgetUtils

/** Shared illustration for empty lists. Each page supplies its own message. */
class EmptyView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {
    private val message = TextView(context, null, 0, R.style.Text_EmptyTip)

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        val size = WidgetUtils.dp(context, 144f)
        addView(ImageView(context).apply {
            setImageResource(R.drawable.oentap_empty)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LayoutParams(size, size))

        val attributes = context.obtainStyledAttributes(attrs, R.styleable.EmptyView, defStyleAttr, 0)
        try {
            message.text = attributes.getText(R.styleable.EmptyView_text) ?: context.getText(R.string.home_empty_tip)
        } finally {
            attributes.recycle()
        }
        message.gravity = Gravity.CENTER
        addView(message, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = WidgetUtils.dp(context, 10f)
            marginStart = WidgetUtils.dp(context, 24f)
            marginEnd = marginStart
        })
    }

    fun setText(@StringRes resId: Int) {
        message.setText(resId)
    }
}
