package dev.shoreninth.rine.detail.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import com.haibin.calendarview.Calendar
import com.haibin.calendarview.MonthView
import dev.shoreninth.rine.core.widget.WidgetUtils
import dev.shoreninth.rine.widget.AmountTextView

/**
 * 明细页日历的月份格子（原版 com.cxincx.xxjz.detail.widget.DetailCalendarMonthView）。
 *
 * 在原版 MonthView 的绘制基础上加了这些视觉元素：
 * - 每个日期一格都画一个圆角背景（?colorSurfaceContainer）；
 * - 日期下方的农历 / 记账标记（scheme），"bg" 类型的 scheme 只用作格子背景色；
 * - 选中格画描边（默认主题主色，日历热力图模式下用 scheme 色）；
 * - 右上角显示金额之类的标记文字。
 *
 * 原版的农历开关接的是 `x9.d.d0`、热力图模式接的是 `x9.l.o()`（AppConfig 的 calendar_heat_map）；
 * 本工程分别读取 Settings.calendarLunar / Settings.calendarHeatMap（默认农历开、热力图关）。
 */
class DetailCalendarMonthView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : MonthView(context) {

    /** 沿用原版绘制用到的 6 支画笔与 2 支自建画笔（原版内部类 b）。 */
    private val paints = MonthPaintCache(
        context = context,
        borderPaint = i,
        cornerTextPaint = j,
        lunarPaint = f,
        dayPaint = b,
        currentDayPaint = l,
        sourcePaint = e
    )

    /** 原版内部类 b：缓存画笔、格子的内边距（2dp）与圆角（8dp）。 */
    private class MonthPaintCache(
        val context: Context,
        val borderPaint: Paint,
        val cornerTextPaint: Paint,
        val lunarPaint: Paint,
        val dayPaint: Paint,
        val currentDayPaint: Paint,
        val sourcePaint: Paint
    ) {
        /** 格子内边距 2dp。 */
        val padding: Int = WidgetUtils.dp(context, 2f)

        /** 格子圆角 8dp。 */
        val radius: Int = WidgetUtils.dp(context, 8f)

        /** 格子背景。 */
        val backgroundPaint = Paint()

        /** 日期下方的标记文字（农历 / 记账标记）。 */
        val schemePaint = Paint()
    }

    override fun b() {
        paints.cornerTextPaint.textSize = WidgetUtils.dp(context, 9f).toFloat()
        paints.borderPaint.style = Paint.Style.STROKE
        // 原版 f1.b.i(1.8f)：不做取整的 dp 换算
        paints.borderPaint.strokeWidth = 1.8f * context.resources.displayMetrics.density
        paints.backgroundPaint.isAntiAlias = true
        paints.backgroundPaint.style = Paint.Style.FILL
        paints.schemePaint.isAntiAlias = true
        paints.schemePaint.textAlign = Paint.Align.CENTER
        paints.schemePaint.textSize = paints.sourcePaint.textSize
        paints.schemePaint.typeface = AmountTextView.getFont()
    }

    override fun h(canvas: Canvas, calendar: Calendar, x: Int, y: Int) {
        // 原版空实现
    }

    override fun i(canvas: Canvas, x: Int, y: Int) {
        // 原版空实现
    }

    override fun j(
        canvas: Canvas,
        calendar: Calendar,
        x: Int,
        y: Int,
        hasScheme: Boolean,
        selected: Boolean
    ) {
        val baseline = r
        val cellW = q
        val cellH = p
        val centerX = cellW / 2.0f + x
        val top = y.toFloat()
        val pad = paints.padding
        val padF = pad.toFloat()
        val schemeY = baseline + top + padF
        val backgroundPaint = paints.backgroundPaint
        val radius = paints.radius.toFloat()
        val schemes = calendar.schemes ?: emptyList()
        val hasSchemes = hasScheme && schemes.isNotEmpty()

        // 1. 格子背景：第一个 scheme 是 "bg" 时用它的颜色铺底，否则用主题容器色
        var backgroundDrawn = false
        var startScheme = 0
        if (hasSchemes && schemes[0].scheme == SCHEME_BACKGROUND) {
            if (schemes[0].shcemeColor != 0) {
                backgroundPaint.color = schemes[0].shcemeColor
                canvas.drawRoundRect(
                    (x + pad).toFloat(),
                    (y + pad).toFloat(),
                    (x + cellW - pad).toFloat(),
                    (y + cellH - pad).toFloat(),
                    radius,
                    radius,
                    backgroundPaint
                )
                backgroundDrawn = true
            }
            startScheme = 1
        }
        if (!backgroundDrawn) {
            backgroundPaint.color = WidgetUtils.colorSurfaceContainer(context)
            canvas.drawRoundRect(
                (x + pad).toFloat(),
                (y + pad).toFloat(),
                (x + cellW - pad).toFloat(),
                (y + cellH - pad).toFloat(),
                radius,
                radius,
                backgroundPaint
            )
        }

        // 2. 日期下方的标记文字（最多两行）
        val schemePaint = paints.schemePaint
        var schemeTextDrawn = false
        if (hasSchemes && schemes.size == startScheme + 1) {
            schemePaint.color = schemes[startScheme].shcemeColor
            canvas.drawText(schemes[startScheme].scheme, centerX, schemeY, schemePaint)
            schemeTextDrawn = true
        } else if (hasSchemes && schemes.size > startScheme + 1) {
            schemePaint.color = schemes[startScheme].shcemeColor
            canvas.drawText(schemes[startScheme].scheme, centerX, schemeY, schemePaint)
            val fontMetrics = paints.sourcePaint.fontMetrics
            val lineHeight = fontMetrics.descent - fontMetrics.ascent
            schemePaint.color = schemes[startScheme + 1].shcemeColor
            canvas.drawText(schemes[startScheme + 1].scheme, centerX, schemeY + lineHeight, schemePaint)
            schemeTextDrawn = true
        }

        // 3. 选中格的描边
        if (selected) {
            paints.borderPaint.color =
                if (dev.shoreninth.rine.core.Settings.get(context).calendarHeatMap == 0 || !schemeTextDrawn) {
                    WidgetUtils.colorPrimary(context)
                } else {
                    schemePaint.color
                }
            canvas.drawRoundRect(
                (x + pad).toFloat(),
                (y + pad).toFloat(),
                (x + cellW - pad).toFloat(),
                (y + cellH - pad).toFloat(),
                radius,
                radius,
                paints.borderPaint
            )
        }

        // 4. 右上角的标记文字（calendar.getScheme()，"#" 表示不显示）
        if (hasScheme) {
            val cornerPaint = paints.cornerTextPaint
            cornerPaint.color = calendar.schemeColor
            val lineHeight = cornerPaint.fontMetrics.let { it.descent - it.ascent }
            val scheme = calendar.scheme
            if (!scheme.isNullOrEmpty() && scheme != SCHEME_HIDDEN) {
                canvas.drawText(
                    scheme,
                    (x + cellW) - cornerPaint.measureText(scheme) - padF,
                    y + pad + lineHeight + padF,
                    cornerPaint
                )
            }
        }

        // 5. 日期数字
        val dayY = top - cellH / 5.0f + baseline
        val day = calendar.day.toString()
        canvas.drawText(
            day,
            centerX,
            dayY,
            if (calendar.isCurrentDay) paints.currentDayPaint else paints.dayPaint
        )

        // 6. 农历（标记文字没占位时显示）
        if (!schemeTextDrawn && dev.shoreninth.rine.core.Settings.get(context).calendarLunar) {
            canvas.drawText(calendar.lunar ?: "", centerX, schemeY, paints.lunarPaint)
        }
    }

    private companion object {
        const val SCHEME_BACKGROUND = "bg"
        const val SCHEME_HIDDEN = "#"

        // 农历开关与热力图口径已改为读 Settings.get(context).calendarLunar / .calendarHeatMap
        // （原版 x9.d.d0 / x9.l.o()），不再使用常量。
    }
}
