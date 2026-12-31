package dev.shoreninth.rine.core.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.graphics.drawable.ColorDrawable
import android.util.AttributeSet
import com.google.android.material.card.MaterialCardView
import dev.shoreninth.rine.R

/**
 * 四角独立圆角的 MaterialCardView（原版 com.cxincx.base.widget.RadiusCardView）。
 *
 * 属性：app:rcv_topLeftRadius / rcv_topRightRadius / rcv_bottomRightRadius / rcv_bottomLeftRadius
 */
open class RadiusCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = com.google.android.material.R.attr.materialCardViewElevatedStyle
) : MaterialCardView(context, attrs, defStyleAttr) {

    private val path = Path()
    private val tlRadius: Float
    private val trRadius: Float
    private val brRadius: Float
    private val blRadius: Float

    init {
        setRadius(0f)
        val a = context.obtainStyledAttributes(
            attrs,
            intArrayOf(
                R.attr.rcv_topLeftRadius,
                R.attr.rcv_topRightRadius,
                R.attr.rcv_bottomRightRadius,
                R.attr.rcv_bottomLeftRadius
            )
        )
        tlRadius = a.getDimension(0, 0f)
        trRadius = a.getDimension(1, 0f)
        brRadius = a.getDimension(2, 0f)
        blRadius = a.getDimension(3, 0f)
        a.recycle()
        background = ColorDrawable()
    }

    private fun currentRectF(): RectF {
        val rect = Rect()
        getDrawingRect(rect)
        return RectF(rect)
    }

    @Suppress("DEPRECATION")
    override fun onDraw(canvas: Canvas) {
        val rectF = currentRectF()
        path.reset()
        path.addRoundRect(
            rectF,
            floatArrayOf(tlRadius, tlRadius, trRadius, trRadius, brRadius, brRadius, blRadius, blRadius),
            Path.Direction.CW
        )
        canvas.clipPath(path, Region.Op.INTERSECT)
        super.onDraw(canvas)
    }
}
