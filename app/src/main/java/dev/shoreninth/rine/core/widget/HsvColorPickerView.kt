package dev.shoreninth.rine.core.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import dev.shoreninth.rine.core.util.UiUtils

/**
 * HSV 取色板：上方为「饱和度 / 明度」方块，下方为色相条。
 * 原版标签自定义颜色用第三方 com.flask.colorpicker 的花色色轮（TagEditActivity.d.java），
 * 这里用等价的 HSV 交互自绘，避免引入外部依赖；取值仍是 ARGB int（TagEntity.color > 8）。
 */
class HsvColorPickerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiUtils.dp(context, 2f).toFloat()
        color = Color.WHITE
    }
    private val ringShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiUtils.dp(context, 3f).toFloat()
        color = 0x66000000
    }
    private val hueMarkerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiUtils.dp(context, 3f).toFloat()
        color = Color.WHITE
    }

    private val squareRect = RectF()
    private val hueRect = RectF()

    private var hue = 0f
    private var saturation = 1f
    private var value = 1f

    private val padding = UiUtils.dp(context, 4f)
    private val hueBarHeight = UiUtils.dp(context, 26f)
    private val gap = UiUtils.dp(context, 16f)

    init {
        // 多段色相渐变只在这块小画布上做软件合成，避免图形驱动对渐变的兼容问题。
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    /** 颜色变化回调（拖动或手动输入时触发）。 */
    var onColorChanged: ((Int) -> Unit)? = null

    /** 当前选中的颜色。 */
    var color: Int
        get() = Color.HSVToColor(floatArrayOf(hue, saturation, value))
        set(value) = setColorSilently(value)

    fun setColorSilently(argb: Int) {
        val hsv = FloatArray(3)
        Color.colorToHSV(argb, hsv)
        hue = hsv[0]
        saturation = hsv[1]
        value = hsv[2]
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val desired = (width * 0.74f).toInt() + hueBarHeight + gap + padding * 2
        setMeasuredDimension(
            resolveSize(width, widthMeasureSpec),
            resolveSize(desired, heightMeasureSpec)
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val left = padding.toFloat()
        val right = (w - padding).toFloat()
        val bottom = (h - padding).toFloat()
        hueRect.set(left, bottom - hueBarHeight, right, bottom)
        squareRect.set(left, padding.toFloat(), right, bottom - hueBarHeight - gap)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawSquare(canvas)
        drawHueBar(canvas)
        drawIndicators(canvas)
    }

    private fun drawSquare(canvas: Canvas) {
        val hueColor = Color.HSVToColor(floatArrayOf(hue, 1f, 1f))
        fill.shader = LinearGradient(
            squareRect.left, squareRect.top, squareRect.right, squareRect.top,
            Color.WHITE, hueColor, Shader.TileMode.CLAMP
        )
        canvas.drawRect(squareRect, fill)
        fill.shader = LinearGradient(
            squareRect.left, squareRect.top, squareRect.left, squareRect.bottom,
            Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP
        )
        canvas.drawRect(squareRect, fill)
        fill.shader = null
    }

    private fun drawHueBar(canvas: Canvas) {
        fill.shader = LinearGradient(
            hueRect.left, hueRect.top, hueRect.right, hueRect.top,
            intArrayOf(
                Color.RED, Color.YELLOW, Color.GREEN,
                Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(hueRect, fill)
        fill.shader = null
    }

    private fun drawIndicators(canvas: Canvas) {
        val cx = squareRect.left + saturation * squareRect.width()
        val cy = squareRect.top + (1f - value) * squareRect.height()
        val radius = UiUtils.dp(context, 7f).toFloat()
        canvas.drawCircle(cx, cy, radius, ringShadowPaint)
        canvas.drawCircle(cx, cy, radius, ringPaint)

        val hx = hueRect.left + hue / 360f * hueRect.width()
        val half = UiUtils.dp(context, 4f)
        canvas.drawLine(hx, hueRect.top - half, hx, hueRect.bottom + half, hueMarkerPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!updateFromTouch(event.x, event.y)) return false
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> updateFromTouch(event.x, event.y)
            MotionEvent.ACTION_UP -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (updateFromTouch(event.x, event.y)) performClick()
            }
            MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun updateFromTouch(x: Float, y: Float): Boolean {
        val slop = UiUtils.dp(context, 12f)
        return when {
            squareRect.contains(x, y) -> {
                saturation = ((x - squareRect.left) / squareRect.width()).coerceIn(0f, 1f)
                value = (1f - (y - squareRect.top) / squareRect.height()).coerceIn(0f, 1f)
                notifyChanged()
                true
            }
            y >= hueRect.top - slop && y <= hueRect.bottom + slop && x in hueRect.left..hueRect.right -> {
                hue = ((x - hueRect.left) / hueRect.width()).coerceIn(0f, 1f) * 360f
                notifyChanged()
                true
            }
            else -> false
        }
    }

    private fun notifyChanged() {
        invalidate()
        onColorChanged?.invoke(color)
    }
}
