package dev.shoreninth.rine.core.util

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.entity.DetailEntity

/**
 * 分类图标的「彩色圆底 + 着色图标」，复刻原版 `l3.b.c/d/i` + `q2.j.a`：
 *
 * - 底色与图标色由 `(detailType, bx, isNotInclude, tint)` 决定：
 *   报销中 / 不计入 的明细退化成中性主题色；否则按 tint（1~14 色板序号）或支出红/收入绿；
 * - `bg_circle` 是 oval，配合 ImageView 正方形布局得到圆形，再被 tint 染色；
 * - 矢量图标本身是黑色填充，必须用 `setTint` 覆盖，否则显示为黑色单色图标。
 *
 * `roundCategoryIcon`（原版 `icon_round_type`）**不参与**这里——它只影响自定义图片图标的 CircleCrop。
 */
object CategoryCircleIcon {

    private val TYPE_BG = intArrayOf(
        R.color.type_1, R.color.type_2, R.color.type_3, R.color.type_4, R.color.type_5,
        R.color.type_6, R.color.type_7, R.color.type_8, R.color.type_9, R.color.type_10,
        R.color.type_11, R.color.type_12, R.color.type_13, R.color.type_14
    )

    private val TYPE_ON = intArrayOf(
        R.color.on_type_1, R.color.on_type_2, R.color.on_type_3, R.color.on_type_4, R.color.on_type_5,
        R.color.on_type_6, R.color.on_type_7, R.color.on_type_8, R.color.on_type_9, R.color.on_type_10,
        R.color.on_type_11, R.color.on_type_12, R.color.on_type_13, R.color.on_type_14
    )

    /** 原版 `l3.b.c`：圆底填充色。 */
    fun circleColor(context: Context, detailType: Int, bx: Int, isNotInclude: Boolean, tint: Int): Int {
        if (bx == DetailEntity.BX_NONE && !isNotInclude) {
            if (tint in 1..TYPE_BG.size) {
                return ContextCompat.getColor(context, TYPE_BG[tint - 1])
            }
            val redFirst = Settings.get(context).amountColorRed
            when (detailType) {
                DetailEntity.TYPE_SPEEDING ->
                    return ContextCompat.getColor(context, if (redFirst) R.color.icon_bg_red else R.color.icon_bg_green)
                DetailEntity.TYPE_INCOME ->
                    return ContextCompat.getColor(context, if (redFirst) R.color.icon_bg_green else R.color.icon_bg_red)
            }
        }
        return MaterialColors.getColor(context, R.attr.colorSurfaceVariant, Color.BLACK)
    }

    /** 原版 `l3.b.d`：图标着色（`q2.c.e` 兜底 colorOnSurfaceVariant）。 */
    fun iconColor(context: Context, detailType: Int, bx: Int, isNotInclude: Boolean, tint: Int): Int {
        if (bx == DetailEntity.BX_NONE && !isNotInclude) {
            if (tint in 1..TYPE_ON.size) {
                return ContextCompat.getColor(context, TYPE_ON[tint - 1])
            }
            val redFirst = Settings.get(context).amountColorRed
            when (detailType) {
                DetailEntity.TYPE_SPEEDING ->
                    return ContextCompat.getColor(context, if (redFirst) R.color.icon_type_red else R.color.icon_type_green)
                DetailEntity.TYPE_INCOME ->
                    return ContextCompat.getColor(context, if (redFirst) R.color.icon_type_green else R.color.icon_type_red)
            }
        }
        return MaterialColors.getColor(context, R.attr.colorOnSurfaceVariant, Color.BLACK)
    }

    /** 原版 `q2.j.a`：取 drawable + mutate + setTint。 */
    fun tinted(context: Context, resId: Int, color: Int): Drawable? {
        val base = ContextCompat.getDrawable(context, resId) ?: return null
        val wrapped = DrawableCompat.wrap(base.mutate())
        DrawableCompat.setTint(wrapped, color)
        return wrapped
    }

    /**
     * 字符串图标版本：图片路径走 [CategoryIconBinder] 铺满（无圆底、无 tint），
     * 内置 key/分类名仍走 [CategoryIcon.ofSubItem] 的彩色圆底。
     */
    fun apply(
        imageView: ImageView,
        icon: String?,
        detailType: Int,
        bx: Int,
        isNotInclude: Boolean,
        tint: Int = 0
    ) {
        if (CategoryIconBinder.isImage(icon)) {
            CategoryIconBinder.bind(imageView, icon)
            return
        }
        apply(imageView, CategoryIcon.ofSubItem(icon), detailType, bx, isNotInclude, tint)
    }

    /**
     * 原版 `l3.b.i`：一次设好 padding、着色图标前景、彩色圆底。
     *
     * @param tint 二级分类的 tint 字段（0 = 默认按收支配色，1~14 = 色板序号）
     */
    fun apply(
        imageView: ImageView,
        iconRes: Int,
        detailType: Int,
        bx: Int,
        isNotInclude: Boolean,
        tint: Int = 0
    ) {
        val context = imageView.context
        val pad = context.resources.getDimensionPixelOffset(R.dimen.icon_padding)
        imageView.setPadding(pad, pad, pad, pad)
        imageView.clipToOutline = false
        imageView.outlineProvider = null
        imageView.setImageDrawable(tinted(context, iconRes, iconColor(context, detailType, bx, isNotInclude, tint)))
        imageView.background = tinted(context, R.drawable.bg_circle, circleColor(context, detailType, bx, isNotInclude, tint))
    }
}
