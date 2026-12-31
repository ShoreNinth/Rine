package dev.shoreninth.rine.misc

import android.content.Context
import android.graphics.Matrix
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.appcompat.widget.AppCompatImageView

/**
 * 图片查看用的缩放大图控件（替代原版的 PhotoView 库）：
 * 双击放大/还原、双指缩放（1x~4x）、放大后拖动平移，缩放后阻止 ViewPager 翻页。
 */
class PhotoZoomView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatImageView(context, attrs, defStyleAttr) {

    private val baseMatrix = Matrix()
    private val suppMatrix = Matrix()

    private var baseReady = false
    private var lastX = 0f
    private var lastY = 0f

    /** 单击（区分双击）回调：原版 detail/q0.java 用单击切换沉浸显示。 */
    var onSingleTap: (() -> Unit)? = null

    /** 长按回调：原版 detail/p0.java 长按弹「分享」。 */
    var onLongPress: (() -> Unit)? = null

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean = true

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                zoomBy(detector.scaleFactor, detector.focusX, detector.focusY)
                return true
            }
        }
    )

    private val tapDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onDoubleTap(e: MotionEvent): Boolean {
                zoomTo(if (currentScale() > 1.05f) 1f else 2.5f, e.x, e.y)
                return true
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                onSingleTap?.invoke()
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                onLongPress?.invoke()
            }
        }
    )

    init {
        scaleType = ScaleType.MATRIX
        isClickable = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        setupBaseMatrix()
    }

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        post { setupBaseMatrix() }
    }

    override fun setImageBitmap(bm: android.graphics.Bitmap?) {
        super.setImageBitmap(bm)
        post { setupBaseMatrix() }
    }

    private fun setupBaseMatrix() {
        val drawable = drawable ?: return
        val drawableWidth = drawable.intrinsicWidth
        val drawableHeight = drawable.intrinsicHeight
        if (drawableWidth <= 0 || drawableHeight <= 0 || width <= 0 || height <= 0) return
        val scale = minOf(width.toFloat() / drawableWidth, height.toFloat() / drawableHeight)
        baseMatrix.reset()
        baseMatrix.postScale(scale, scale)
        baseMatrix.postTranslate(
            (width - drawableWidth * scale) / 2f,
            (height - drawableHeight * scale) / 2f
        )
        suppMatrix.reset()
        baseReady = true
        applyMatrix()
    }

    private fun applyMatrix() {
        val combined = Matrix()
        combined.setConcat(suppMatrix, baseMatrix)
        imageMatrix = combined
    }

    private fun currentScale(): Float {
        val values = FloatArray(9)
        suppMatrix.getValues(values)
        return values[Matrix.MSCALE_X]
    }

    private fun zoomBy(factor: Float, focusX: Float, focusY: Float) {
        if (!baseReady) return
        val current = currentScale()
        val target = (current * factor).coerceIn(1f, 4f)
        if (target == current) return
        val actual = target / current
        suppMatrix.postScale(actual, actual, focusX, focusY)
        clampAndApply()
    }

    private fun zoomTo(target: Float, focusX: Float, focusY: Float) {
        if (!baseReady) return
        val current = currentScale()
        if (current <= 0f) return
        val actual = target.coerceIn(1f, 4f) / current
        if (actual == 1f) return
        suppMatrix.postScale(actual, actual, focusX, focusY)
        clampAndApply()
    }

    /** 缩放/拖动后把图片限制在可视区域内；小于视图时居中。 */
    private fun clampAndApply() {
        if (!baseReady) return
        val drawable = drawable ?: return
        val drawableWidth = drawable.intrinsicWidth.toFloat()
        val drawableHeight = drawable.intrinsicHeight.toFloat()
        if (drawableWidth <= 0f || drawableHeight <= 0f) return

        val combined = Matrix()
        combined.setConcat(suppMatrix, baseMatrix)
        val values = FloatArray(9)
        combined.getValues(values)
        val scale = values[Matrix.MSCALE_X]
        val contentWidth = drawableWidth * scale
        val contentHeight = drawableHeight * scale

        val dx = if (contentWidth <= width) {
            (width - contentWidth) / 2f - values[Matrix.MTRANS_X]
        } else {
            val minX = width - contentWidth
            when {
                values[Matrix.MTRANS_X] > 0f -> -values[Matrix.MTRANS_X]
                values[Matrix.MTRANS_X] < minX -> minX - values[Matrix.MTRANS_X]
                else -> 0f
            }
        }
        val dy = if (contentHeight <= height) {
            (height - contentHeight) / 2f - values[Matrix.MTRANS_Y]
        } else {
            val minY = height - contentHeight
            when {
                values[Matrix.MTRANS_Y] > 0f -> -values[Matrix.MTRANS_Y]
                values[Matrix.MTRANS_Y] < minY -> minY - values[Matrix.MTRANS_Y]
                else -> 0f
            }
        }
        if (dx != 0f || dy != 0f) suppMatrix.postTranslate(dx, dy)
        applyMatrix()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        tapDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                parent?.requestDisallowInterceptTouchEvent(currentScale() > 1.01f)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!scaleDetector.isInProgress && currentScale() > 1.01f) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    if (dx != 0f || dy != 0f) {
                        suppMatrix.postTranslate(dx, dy)
                        clampAndApply()
                    }
                }
                lastX = event.x
                lastY = event.y
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }
}
