package dev.shoreninth.rine.extra

import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.LedgerAction
import dev.shoreninth.rine.ui.showLedgerActions
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import dev.shoreninth.rine.R

/**
 * 帮助与反馈（原版 setting/HelpActivity，继承 CommonWebViewActivity）。
 *
 * 默认打开 assets/support/index.html（内置帮助手册）；
 * 菜单 activity_menu_help 的「反馈」弹反馈渠道弹窗（微信公众号 / 酷安社区）。
 */
class HelpActivity : CommonWebViewActivity() {


    override fun initView(savedInstanceState: Bundle?) {
        super.initView(savedInstanceState)
        // 让手册中的搜索框能获取输入焦点，避免键盘事件停留在工具栏上。
        binding.webView.isFocusableInTouchMode = true
        binding.webView.requestFocus()
    }

    override fun inflateExtraMenu(menu: Menu) {
        menuInflater.inflate(R.menu.activity_menu_help, menu)
    }

    override fun onHistoryChanged() {
        super.onHistoryChanged()
        // 原版 onCloseBtnUpdate：能后退（显示关闭按钮）时把「反馈」收进溢出菜单
        val feedback = toolbar.menu.findItem(R.id.action_feedback) ?: return
        val asAction = if (menuClose?.isVisible == true) MenuItem.SHOW_AS_ACTION_NEVER
        else MenuItem.SHOW_AS_ACTION_ALWAYS
        feedback.setShowAsAction(asAction)
    }

    override fun onExtraMenuItem(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_feedback) {
            showFeedbackDialog()
            return true
        }
        return false
    }

    override fun displayTitle(raw: String): String {
        val suffix = TITLE_SUFFIX
        return raw.substringAfter(suffix)
    }

    private fun showFeedbackDialog() {
        showLedgerActions(getString(R.string.setting_feedback_title), listOf(
            LedgerAction(getString(R.string.setting_feedback_wx), R.drawable.ic_ui_chat) {
                showLedgerMessage(getText(R.string.setting_feedback_wx), getText(R.string.setting_feedback_wx_info))
            },
            LedgerAction(getString(R.string.setting_feedback_coolapk), R.drawable.ic_ui_globe) {
                showLedgerMessage(getText(R.string.setting_feedback_coolapk_no_install_title),
                    getText(R.string.setting_feedback_coolapk_no_install_msg))
            }
        ))
    }

    companion object {
        private const val TITLE_SUFFIX = " · "
        /** 从侧栏和关于页打开一点记的使用帮助。 */
        fun start(context: Context) {
            val intent = Intent(context, LedgerHelpActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        /** 指定帮助页（原版 HelpActivity.start(ctx, url)，url 形如 file:///android_asset/support/common/14.html）。 */
        fun start(context: Context, url: String) {
            val intent = Intent(context, HelpActivity::class.java)
                .putExtra(EXTRA_URL, url)
            if (context !is android.app.Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }

        fun create(context: Context, url: String): Intent =
            Intent(context, HelpActivity::class.java).putExtra(EXTRA_URL, url)
    }
}
