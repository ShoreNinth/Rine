package dev.shoreninth.rine.core.base

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import dev.shoreninth.rine.R

/**
 * 带顶部 AppBar 的标准页面外壳（对应原版 XxActivity + base_activity_with_topbar.xml）。
 */
abstract class XxActivity : BaseActivity() {

    lateinit var rootView: CoordinatorLayout
    lateinit var contentLayout: FrameLayout
    lateinit var toolbar: MaterialToolbar
    lateinit var appBarLayout: AppBarLayout

    /** AppBar 滚动提升的目标视图，默认取内容根视图。 */
    protected open fun getAppBarLiftTargetView(view: View?): View? = view

    override fun setContentView(view: View?) {
        if (view == null) return
        val shell = View.inflate(this, R.layout.base_activity_with_topbar, null) as CoordinatorLayout
        rootView = shell
        contentLayout = shell.findViewById(R.id.base_content_layout)
        toolbar = shell.findViewById(R.id.toolbar)
        appBarLayout = shell.findViewById(R.id.app_bar_layout)
        contentLayout.addView(view, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        super.setContentView(shell)
        setupToolbar(toolbar)
        // 外壳的 AppBarLayout 带 fitsSystemWindows，内容区已经在状态栏下方；
        // 再对内容视图加一次 statusBars 内边距会重复计算（多出约 128px），原版没有这层。
        val target = getAppBarLiftTargetView(view)
        if (target == null) {
            appBarLayout.setLiftable(false)
        } else if (target is NestedScrollView || target is RecyclerView) {
            appBarLayout.setLiftOnScrollTargetView(target)
        }
    }

    override fun setContentView(layoutResID: Int) {
        setContentView(LayoutInflater.from(this).inflate(layoutResID, null))
    }
}