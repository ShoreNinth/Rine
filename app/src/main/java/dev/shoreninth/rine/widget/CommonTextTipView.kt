package dev.shoreninth.rine.widget

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.AttributeSet
import android.view.View
import androidx.compose.runtime.*
import androidx.compose.ui.platform.AbstractComposeView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.widget.WidgetConfig
import dev.shoreninth.rine.ui.LedgerNotice
import dev.shoreninth.rine.ui.LedgerTheme
import dev.shoreninth.rine.ui.showLedgerMessage

/** XML 页面和 Compose 页面共享同一套横幅，保留已有的提示开关和点击回调。 */
open class CommonTextTipView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AbstractComposeView(context, attrs, defStyleAttr) {
    private var message by mutableStateOf("")
    private var dismissible by mutableStateOf(false)
    private var configName: String? = null
    private var closeListener: OnClickListener? = OnClickListener { hide() }
    private val icon: Int
    var error by mutableStateOf(this is CommonErrorTipView)
    private var canOpen by mutableStateOf(false)

    init {
        val style = context.obtainStyledAttributes(attrs, R.styleable.CommonTextTipView)
        val help = style.getBoolean(R.styleable.CommonTextTipView_help_enter, false)
        icon = style.getResourceId(R.styleable.CommonTextTipView_tip_icon,
            if (help) R.drawable.ic_ui_help else R.drawable.ic_ui_info)
        val key = style.getString(R.styleable.CommonTextTipView_config_key)
        message = style.getString(R.styleable.CommonTextTipView_text_tip_text).orEmpty()
        dismissible = !help && style.getBoolean(R.styleable.CommonTextTipView_text_tip_cancelable, true)
        style.recycle()
        if (error) {
            val warning = context.obtainStyledAttributes(attrs, R.styleable.CommonErrorTipView)
            message = warning.getString(R.styleable.CommonErrorTipView_error_tip_text).orEmpty()
            dismissible = warning.getBoolean(R.styleable.CommonErrorTipView_error_tip_cancelable, true)
            warning.recycle()
        }
        if (!key.isNullOrEmpty() && !isInEditMode) autoVisibility(key)
        // 自动记账悬浮窗也使用此控件，只有 Activity 可以承载说明弹层。
        if (!error && (dismissible || help) && generateSequence(context) { (it as? ContextWrapper)?.baseContext }
                .any { it is Activity }) {
            setOnClickListener { showTipDialog() }
        }
    }

    override fun setOnClickListener(listener: OnClickListener?) {
        super.setOnClickListener(listener)
        canOpen = listener != null
    }

    @Composable
    override fun Content() {
        LedgerTheme {
            LedgerNotice(message, icon = icon, error = error,
                onOpen = if (canOpen) ({ performClick() }) else null,
                onDismiss = if (dismissible) ({ closeListener?.onClick(this) }) else null)
        }
    }

    fun showTipDialog() {
        context.showLedgerMessage(context.getText(R.string.tip), message, context.getText(R.string.tip_confirm),
            other = if (dismissible) context.getText(R.string.not_tip) else null, onOther = ::hide)
    }

    fun autoVisibility(configKey: String) {
        configName = configKey
        visibility = if (WidgetConfig.isTipDismissed(context, configKey)) View.GONE else View.VISIBLE
    }

    fun hide() {
        configName?.let { WidgetConfig.setTipDismissed(context, it) }
        visibility = View.GONE
    }

    fun removeCloseButton() { dismissible = false }
    fun showCloseButton() { dismissible = true }
    fun setOnClickCloseButtonListener(listener: OnClickListener?) { closeListener = listener }
    fun setText(text: CharSequence?) { message = text?.toString().orEmpty() }
    fun setText(resId: Int) = setText(context.getText(resId))
}
