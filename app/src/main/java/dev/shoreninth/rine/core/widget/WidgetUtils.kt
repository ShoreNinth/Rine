package dev.shoreninth.rine.core.widget

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors

/**
 * 控件通用工具方法。
 *
 * 对应原版工程里散落在 `f1.b`（尺寸换算）、`q2.c`（主题取色）、`q2.j`（复合图标 / 圆角 / 边距）、
 * `f6.e`（解析主题属性色）中的公开方法，只保留控件层实际用到的部分。
 */
object WidgetUtils {

    /** dp 转 px（原版 f1.b.j：四舍五入）。 */
    fun dp(context: Context, value: Float): Int =
        (value * context.applicationContext.resources.displayMetrics.density + 0.5f).toInt()

    fun dp(view: View, value: Float): Int = dp(view.context, value)

    /** 解析主题属性对应的颜色（原版 f6.e.b）。 */
    @ColorInt
    fun themeColor(
        context: Context,
        @AttrRes attr: Int,
        @ColorInt defaultColor: Int = Color.BLACK
    ): Int = MaterialColors.getColor(context, attr, defaultColor)

    // ---- 常用主题色，与原版 q2.c 一一对应 ----

    @ColorInt
    fun colorOnSurface(context: Context): Int =
        themeColor(context, com.google.android.material.R.attr.colorOnSurface)

    @ColorInt
    fun colorOnSurfaceVariant(context: Context): Int =
        themeColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant)

    @ColorInt
    fun colorOutline(context: Context): Int =
        themeColor(context, com.google.android.material.R.attr.colorOutline)

    @ColorInt
    fun colorPrimary(context: Context): Int =
        themeColor(context, androidx.appcompat.R.attr.colorPrimary)

    /** 卡片 / 列表容器背景（原版 q2.c.h）。 */
    @ColorInt
    fun colorSurfaceContainerLow(context: Context): Int =
        themeColor(context, com.google.android.material.R.attr.colorSurfaceContainerLow)

    @ColorInt
    fun colorSurfaceContainer(context: Context): Int =
        themeColor(context, com.google.android.material.R.attr.colorSurfaceContainer)

    @ColorInt
    fun colorOnPrimary(context: Context): Int =
        themeColor(context, com.google.android.material.R.attr.colorOnPrimary)

    @ColorInt
    fun colorSecondaryContainer(context: Context): Int =
        themeColor(context, com.google.android.material.R.attr.colorSecondaryContainer)

    @ColorInt
    fun colorOnSecondaryContainer(context: Context): Int =
        themeColor(context, com.google.android.material.R.attr.colorOnSecondaryContainer)

    @ColorInt
    fun colorTertiaryContainer(context: Context): Int =
        themeColor(context, com.google.android.material.R.attr.colorTertiaryContainer)

    @ColorInt
    fun colorOnTertiaryContainer(context: Context): Int =
        themeColor(context, com.google.android.material.R.attr.colorOnTertiaryContainer)

    // ---- Drawable ----

    /** 取 Drawable 并着色（原版 q2.j.a）。 */
    fun tintedDrawable(context: Context, @DrawableRes res: Int, @ColorInt tint: Int): Drawable? {
        val drawable = ContextCompat.getDrawable(context, res) ?: return null
        val wrapped = DrawableCompat.wrap(drawable.mutate())
        DrawableCompat.setTint(wrapped, tint)
        return wrapped
    }

    /** 将着色后的图标放到 TextView 右侧（原版 q2.j.e）。 */
    fun setCompoundDrawableEnd(textView: TextView, @DrawableRes res: Int, @ColorInt tint: Int) {
        val drawable = tintedDrawable(textView.context, res, tint) ?: return
        drawable.setBounds(0, 0, drawable.minimumWidth, drawable.minimumHeight)
        textView.setCompoundDrawables(null, null, drawable, null)
    }

    /** 将着色后的图标放到 TextView 左侧（原版 q2.j.d）。 */
    fun setCompoundDrawableStart(textView: TextView, @DrawableRes res: Int, @ColorInt tint: Int) {
        val drawable = tintedDrawable(textView.context, res, tint) ?: return
        drawable.setBounds(0, 0, drawable.minimumWidth, drawable.minimumHeight)
        textView.setCompoundDrawables(drawable, null, null, null)
    }

    /** 四角独立圆角（原版 q2.j.c）。 */
    fun setCornerRadii(
        card: MaterialCardView,
        topLeft: Float,
        topRight: Float,
        bottomRight: Float,
        bottomLeft: Float
    ) {
        card.shapeAppearanceModel = card.shapeAppearanceModel.toBuilder()
            .setTopLeftCornerSize(topLeft)
            .setTopRightCornerSize(topRight)
            .setBottomRightCornerSize(bottomRight)
            .setBottomLeftCornerSize(bottomLeft)
            .build()
    }

    // ---- 边距 / 尺寸（原版 q2.j.h / i / k / m / n） ----

    fun setRightMargin(view: View, px: Int) {
        val lp = view.layoutParams as ViewGroup.MarginLayoutParams
        if (lp.rightMargin != px) {
            lp.rightMargin = px
            view.layoutParams = lp
        }
    }

    fun setLeftMargin(view: View, px: Int) {
        val lp = view.layoutParams as ViewGroup.MarginLayoutParams
        if (lp.leftMargin != px) {
            lp.leftMargin = px
            view.layoutParams = lp
        }
    }

    fun setBottomMargin(view: View, px: Int) {
        val lp = view.layoutParams as ViewGroup.MarginLayoutParams
        if (lp.bottomMargin != px) {
            lp.bottomMargin = px
            view.layoutParams = lp
        }
    }

    fun setHeight(view: View, px: Int) {
        val lp = view.layoutParams
        if (lp.height != px) {
            lp.height = px
            view.layoutParams = lp
        }
    }

    fun setSize(view: View, width: Int, height: Int) {
        val lp = view.layoutParams
        if (lp.width == width && lp.height == height) return
        lp.width = width
        lp.height = height
        view.layoutParams = lp
    }

    /** ?attr/selectableItemBackground 对应的 drawable 资源。 */
    @DrawableRes
    fun selectableItemBackground(context: Context): Int {
        val a = context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
        val res = a.getResourceId(0, 0)
        a.recycle()
        return res
    }

    /** ?attr/selectableItemBackgroundBorderless 对应的 drawable 资源。 */
    @DrawableRes
    fun selectableItemBackgroundBorderless(context: Context): Int {
        val a = context.obtainStyledAttributes(
            intArrayOf(android.R.attr.selectableItemBackgroundBorderless)
        )
        val res = a.getResourceId(0, 0)
        a.recycle()
        return res
    }
}
