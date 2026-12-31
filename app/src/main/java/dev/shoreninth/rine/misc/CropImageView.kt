package dev.shoreninth.rine.misc

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 轻量裁剪视图：图片 fit-center 显示，裁剪框可拖动、四角可拉伸。
 *
 * 之所以自研：工程内嵌的 UCrop 资源残缺，补齐后裁剪页能开但按钮无响应，
 * 换个受控的实现比继续调试它更划算。功能上覆盖「选一块区域裁出来」这个核心诉求。
 */
class CropImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var bitmap: Bitmap? = null

    /** 图片在视图中的绘制矩形（fit-center）。 */
    private val imageRect = RectF()

    /** 裁剪框（视图坐标）。 */
    private val cropRect = RectF()

    private val maskPaint = Paint().apply { color = 0xB3000000.toInt() }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66FFFFFF
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }

    private val minSize = 60f
    private val handleRadius = 22f

    private var mode = MODE_NONE
    private var lastX = 0f
    private var lastY = 0f

    fun setBitmap(value: Bitmap) {
        bitmap = value
        // 原实现只 requestLayout，但视图已经完成测量时 onSizeChanged 不会再触发，
        // 导致异步解码返回后 imageRect/cropRect 一直为空、裁剪输出 null。
        if (width > 0 && height > 0) {
            layoutImage()
        } else {
            requestLayout()
        }
        invalidate()
    }

    /** 输出裁剪区域（原图坐标）。 */
    fun cropToBitmap(): Bitmap? {
        val source = bitmap ?: return null
        if (imageRect.isEmpty || cropRect.isEmpty) return null
        val scale = source.width / imageRect.width()
        val left = ((cropRect.left - imageRect.left) * scale).toInt().coerceIn(0, source.width - 1)
        val top = ((cropRect.top - imageRect.top) * scale).toInt().coerceIn(0, source.height - 1)
        val right = ((cropRect.right - imageRect.left) * scale).toInt().coerceIn(left + 1, source.width)
        val bottom = ((cropRect.bottom - imageRect.top) * scale).toInt().coerceIn(top + 1, source.height)
        return runCatching { Bitmap.createBitmap(source, left, top, right - left, bottom - top) }
            .getOrNull()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutImage()
    }

    private fun layoutImage() {
        val source = bitmap ?: return
        if (width == 0 || height == 0) return
        val scale = min(width.toFloat() / source.width, height.toFloat() / source.height)
        val w = source.width * scale
        val h = source.height * scale
        val left = (width - w) / 2f
        val top = (height - h) / 2f
        imageRect.set(left, top, left + w, top + h)
        // 裁剪框默认留 10% 边距
        val insetX = w * 0.1f
        val insetY = h * 0.1f
        cropRect.set(left + insetX, top + insetY, left + w - insetX, top + h - insetY)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val source = bitmap ?: return

        val matrix = Matrix()
        matrix.setRectToRect(
            RectF(0f, 0f, source.width.toFloat(), source.height.toFloat()),
            imageRect,
            Matrix.ScaleToFit.FILL
        )
        canvas.drawBitmap(source, matrix, null)

        // 遮罩：整屏减去裁剪框
        canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), cropRect.top)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), maskPaint)
        canvas.restore()
        canvas.save()
        canvas.clipRect(0f, cropRect.bottom, width.toFloat(), height.toFloat())
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), maskPaint)
        canvas.restore()
        canvas.save()
        canvas.clipRect(0f, cropRect.top, cropRect.left, cropRect.bottom)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), maskPaint)
        canvas.restore()
        canvas.save()
        canvas.clipRect(cropRect.right, cropRect.top, width.toFloat(), cropRect.bottom)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), maskPaint)
        canvas.restore()

        // 边框 + 三分线
        canvas.drawRect(cropRect, borderPaint)
        val thirdW = cropRect.width() / 3f
        val thirdH = cropRect.height() / 3f
        for (i in 1..2) {
            canvas.drawLine(cropRect.left + thirdW * i, cropRect.top, cropRect.left + thirdW * i, cropRect.bottom, gridPaint)
            canvas.drawLine(cropRect.left, cropRect.top + thirdH * i, cropRect.right, cropRect.top + thirdH * i, gridPaint)
        }

        // 四角手柄
        drawHandle(canvas, cropRect.left, cropRect.top)
        drawHandle(canvas, cropRect.right, cropRect.top)
        drawHandle(canvas, cropRect.left, cropRect.bottom)
        drawHandle(canvas, cropRect.right, cropRect.bottom)
    }

    private fun drawHandle(canvas: Canvas, x: Float, y: Float) {
        canvas.drawCircle(x, y, handleRadius / 2f, handlePaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (bitmap == null) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                mode = detectMode(event.x, event.y)
                return mode != MODE_NONE
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastX
                val dy = event.y - lastY
                lastX = event.x
                lastY = event.y
                when (mode) {
                    MODE_DRAG -> moveCrop(dx, dy)
                    MODE_LEFT_TOP -> resize(dx, dy, 0f, 0f)
                    MODE_RIGHT_TOP -> resize(0f, dy, dx, 0f)
                    MODE_LEFT_BOTTOM -> resize(dx, 0f, 0f, dy)
                    MODE_RIGHT_BOTTOM -> resize(0f, 0f, dx, dy)
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                mode = MODE_NONE
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun detectMode(x: Float, y: Float): Int {
        val touch = handleRadius * 1.6f
        if (abs(x - cropRect.left) < touch && abs(y - cropRect.top) < touch) return MODE_LEFT_TOP
        if (abs(x - cropRect.right) < touch && abs(y - cropRect.top) < touch) return MODE_RIGHT_TOP
        if (abs(x - cropRect.left) < touch && abs(y - cropRect.bottom) < touch) return MODE_LEFT_BOTTOM
        if (abs(x - cropRect.right) < touch && abs(y - cropRect.bottom) < touch) return MODE_RIGHT_BOTTOM
        if (cropRect.contains(x, y)) return MODE_DRAG
        return MODE_NONE
    }

    private fun moveCrop(dx: Float, dy: Float) {
        val newLeft = (cropRect.left + dx).coerceIn(imageRect.left, imageRect.right - cropRect.width())
        val newTop = (cropRect.top + dy).coerceIn(imageRect.top, imageRect.bottom - cropRect.height())
        cropRect.offsetTo(newLeft, newTop)
    }

    /** 只允许在图片范围内拉伸，且不小于 minSize。 */
    private fun resize(dxLeft: Float, dyTop: Float, dxRight: Float, dyBottom: Float) {
        val left = (cropRect.left + dxLeft).coerceIn(imageRect.left, cropRect.right - minSize)
        val top = (cropRect.top + dyTop).coerceIn(imageRect.top, cropRect.bottom - minSize)
        val right = (cropRect.right + dxRight).coerceIn(cropRect.left + minSize, imageRect.right)
        val bottom = (cropRect.bottom + dyBottom).coerceIn(cropRect.top + minSize, imageRect.bottom)
        cropRect.set(left, top, right, bottom)
        // 保证不越界（移动另一边时可能挤出去）
        cropRect.left = max(cropRect.left, imageRect.left)
        cropRect.top = max(cropRect.top, imageRect.top)
        cropRect.right = min(cropRect.right, imageRect.right)
        cropRect.bottom = min(cropRect.bottom, imageRect.bottom)
    }

    companion object {
        private const val MODE_NONE = 0
        private const val MODE_DRAG = 1
        private const val MODE_LEFT_TOP = 2
        private const val MODE_RIGHT_TOP = 3
        private const val MODE_LEFT_BOTTOM = 4
        private const val MODE_RIGHT_BOTTOM = 5
    }
}
