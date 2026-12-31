package dev.shoreninth.rine.core.base

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.widget.NestedScrollView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.util.InsetsUtils

/**
 * 设置类页面外壳（对应原版 XxSettingActivity + base_setting_activity.xml）：
 * 内容放进 NestedScrollView，可选底部「取消/保存」按钮栏。
 */
abstract class XxSettingActivity : BaseActivity() {

    lateinit var rootView: CoordinatorLayout
    lateinit var toolbar: MaterialToolbar
    lateinit var scrollView: NestedScrollView
    lateinit var bottomBar: View
    lateinit var btnCancel: MaterialButton
    lateinit var btnSave: MaterialButton

    protected open val useBottomBar: Boolean = false

    override fun setContentView(layoutResID: Int) {
        setContentView(LayoutInflater.from(this).inflate(layoutResID, null))
    }

    override fun setContentView(view: View?) {
        if (view == null) return
        val shell = View.inflate(this, R.layout.base_setting_activity, null) as CoordinatorLayout
        rootView = shell
        toolbar = shell.findViewById(R.id.toolbar)
        scrollView = shell.findViewById(R.id.scroll_view)
        bottomBar = shell.findViewById(R.id.bottom_bar)
        btnCancel = shell.findViewById(R.id.btn_cancel)
        btnSave = shell.findViewById(R.id.btn_save)
        scrollView.addView(view, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        super.setContentView(shell)
        setupToolbar(toolbar)
        if (useBottomBar) {
            bottomBar.visibility = View.VISIBLE
            InsetsUtils.setNavigationBarPadding(bottomBar)
        }
        // 不再给 scrollView 补状态栏 padding：外层 AppBarLayout 已 fitsSystemWindows=true，
        // 这里再加一次会让整页内容下移一个状态栏高度（实测账户编辑页基本行从 y=550 掉到 678，差 128px）
    }

    /** 底部按钮栏是否可用：默认隐藏取消按钮、显示保存按钮。 */
    protected fun setupBottomBar(saveTextRes: Int = R.string.action_save, onSave: () -> Unit) {
        bottomBar.visibility = View.VISIBLE
        btnCancel.visibility = View.GONE
        btnSave.setText(saveTextRes)
        btnSave.setOnClickListener { onSave() }
        InsetsUtils.setNavigationBarPadding(bottomBar)
    }
}
