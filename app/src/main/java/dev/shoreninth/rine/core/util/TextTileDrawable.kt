package dev.shoreninth.rine.core.util

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable

/**
 * 纯色底 + 居中文字的方块 Drawable，复刻原版 `q1.b`（「示例图片」占位块）。
 *
 * 原版是 ShapeDrawable 子类、无 intrinsic 尺寸，靠 ImageView 的 CENTER_CROP 铺满；
 * 这里直接声明 [tileSize] 作为 intrinsic 尺寸，绘制范围就是 View 的 bounds，行为等价且更可控。
 */
class TextTileDrawable(
    private val backgroundColor: Int,
    private val text: String,
    private val textColor: Int,
    private val textSize: Float,
    private val tileSize: Int
) : Drawable() {

    private val paint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.FILL
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }

    override fun getIntrinsicWidth(): Int = tileSize

    override fun getIntrinsicHeight(): Int = tileSize

    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        if (bounds.isEmpty) return
        paint.color = backgroundColor
        paint.alpha = 255
        canvas.drawRect(
            bounds.left.toFloat(),
            bounds.top.toFloat(),
            bounds.right.toFloat(),
            bounds.bottom.toFloat(),
            paint
        )
        paint.color = textColor
        paint.textSize = textSize
        canvas.drawText(
            text,
            bounds.exactCenterX(),
            bounds.exactCenterY() - (paint.ascent() + paint.descent()) / 2f,
            paint
        )
    }
}
