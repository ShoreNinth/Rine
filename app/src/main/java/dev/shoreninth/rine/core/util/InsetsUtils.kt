package dev.shoreninth.rine.core.util

import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/** 状态栏 / 导航栏内边距工具。 */
object InsetsUtils {

    fun setStatusBarPadding(view: View) {
        val originalTop = view.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            v.updatePadding(top = originalTop + top)
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    fun setNavigationBarPadding(view: View) {
        val originalBottom = view.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.updatePadding(bottom = originalBottom + bottom)
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    /**
     * 原版 `u2.b.a(px, view)`：marginBottom = 导航栏高度 + px。
     *
     * 绝对值覆盖，多次调用不会累加（原版即如此）。
     */
    fun setNavigationBarMargin(view: View, basePx: Int) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            val params = v.layoutParams
            if (params is ViewGroup.MarginLayoutParams) {
                params.bottomMargin = basePx + bottom
                v.layoutParams = params
            }
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }
}
