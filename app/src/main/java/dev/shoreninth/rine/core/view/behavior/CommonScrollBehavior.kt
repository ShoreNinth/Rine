package dev.shoreninth.rine.core.view.behavior

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.coordinatorlayout.widget.CoordinatorLayout
import com.google.android.material.appbar.AppBarLayout

/**
 * 通用滚动行为：AppBar 折叠时联动（原版 com.cxincx.base.view.behavior.CommonScrollBehavior）。
 */
open class CommonScrollBehavior @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : CoordinatorLayout.Behavior<View>(context, attrs) {

    override fun layoutDependsOn(parent: CoordinatorLayout, child: View, dependency: View): Boolean =
        dependency is AppBarLayout

    override fun onDependentViewChanged(parent: CoordinatorLayout, child: View, dependency: View): Boolean {
        if (dependency is AppBarLayout) {
            val offset = dependency.bottom - dependency.totalScrollRange
            child.translationY = offset.coerceAtMost(0).toFloat()
            return true
        }
        return false
    }
}
