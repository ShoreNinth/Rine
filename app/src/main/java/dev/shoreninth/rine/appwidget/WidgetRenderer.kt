package dev.shoreninth.rine.appwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.util.UiUtils
import dev.shoreninth.rine.extra.ExtraBookCover
import java.util.Calendar

/** 四种小组件的身份（对应原版 4 个 AppWidgetProvider 与 4 份 res/xml 配置）。 */
enum class WidgetKind(
    val provider: Class<*>,
    val isMiui: Boolean,
    /** MIUI 小部件的编辑入口页（拼在 [WidgetRenderer.MIUI_EDIT_URI] 后面）。 */
    val miuiSettingPage: String
) {
    /** 通用 1x3（app_widget_layout / app_widget_layout_auto） */
    STANDARD(AppWidget::class.java, false, ""),

    /** 通用 2x2（app_widget_layout2 / app_widget_layout2_auto） */
    STANDARD2(AppWidget2::class.java, false, ""),

    /** MIUI 小部件（miui_widget_layout） */
    MIUI(MiuiWidget::class.java, true, "MiuiWidgetDataSettingActivity"),

    /** MIUI 小部件 2，带账本封面（miui_widget_layout2） */
    MIUI2(MiuiWidget2::class.java, true, "MiuiWidgetDataSettingActivity2")
}

/**
 * 小组件渲染：把 [WidgetSnapshot] 写进 RemoteViews 并交给 AppWidgetManager。
 *
 * 复用原版布局与 id：app_widget_layout[2][_auto]、miui_widget_layout[2]。
 */
object WidgetRenderer {

    /** MIUI 小部件的编辑入口 scheme（原版 xxjz://com.cxincx.free/...）。 */
    const val MIUI_EDIT_URI = "xxjz://dev.shoreninth.rine/setting/"

    private const val MIUI_WIDGET_CLIENT = "content://com.miui.personalassistant.widget.external"
    private const val MIUI_SUPPORT_METHOD = "isMiuiWidgetSupported"
    private const val MIUI_SUPPORT_KEY = "isMiuiWidgetSupported"
    private const val MIUI_EDIT_OPTION = "miuiEditUri"

    /** 未铺满时的底部留白（原版 40dp）。 */
    private const val BOTTOM_PADDING_DP = 40f

    /** 自定义封面解码到 RemoteViews 的边长上限（避免 1MB binder 限制）。 */
    private const val COVER_BITMAP_PX = 320

    /** 取封面 Bitmap 的超时（毫秒）。 */
    private const val COVER_TIMEOUT_MS = 3000L

    @Volatile
    private var miuiSupported = -1

    /** 刷新全部组件（原版 k5.a 里的那次遍历）。 */
    fun updateAll(context: Context, config: WidgetConfig, snapshot: WidgetSnapshot?) {
        val manager = AppWidgetManager.getInstance(context)
        val supported = isMiuiWidgetSupported(context)
        WidgetKind.values().forEach { kind ->
            updateKind(context, manager, kind, config, snapshot, supported)
        }
    }

    /** 刷新某一类组件。 */
    fun updateKind(
        context: Context,
        manager: AppWidgetManager,
        kind: WidgetKind,
        config: WidgetConfig,
        snapshot: WidgetSnapshot?,
        miuiSupported: Int = isMiuiWidgetSupported(context)
    ) {
        val ids: IntArray = try {
            manager.getAppWidgetIds(ComponentName(context, kind.provider))
        } catch (e: Exception) {
            intArrayOf()
        }
        ids.forEach { id ->
            updateOne(context, manager, kind, id, config, snapshot, miuiSupported)
        }
    }

    private fun updateOne(
        context: Context,
        manager: AppWidgetManager,
        kind: WidgetKind,
        widgetId: Int,
        config: WidgetConfig,
        snapshot: WidgetSnapshot?,
        miuiSupported: Int
    ) {
        // MIUI 小部件要在 options 里写入编辑入口，宿主长按「编辑」时才会打开设置页
        if (kind.isMiui && miuiSupported == 1) {
            try {
                val options: Bundle = manager.getAppWidgetOptions(widgetId)
                options.putString(MIUI_EDIT_OPTION, MIUI_EDIT_URI + kind.miuiSettingPage)
                manager.updateAppWidgetOptions(widgetId, options)
            } catch (e: Exception) {
                // 宿主不支持 options 时忽略
            }
        }
        val views = build(context, kind, config, snapshot, miuiSupported)
        manager.updateAppWidget(widgetId, views)
    }

    /** 单独构建某类组件的 RemoteViews（数据设置页/预览也可复用）。 */
    fun build(
        context: Context,
        kind: WidgetKind,
        config: WidgetConfig,
        snapshot: WidgetSnapshot?,
        miuiSupported: Int = isMiuiWidgetSupported(context)
    ): RemoteViews = when (kind) {
        WidgetKind.STANDARD -> buildStandard(context, config, snapshot, false)
        WidgetKind.STANDARD2 -> buildStandard(context, config, snapshot, true)
        WidgetKind.MIUI -> buildMiui(context, config, snapshot, miuiSupported)
        WidgetKind.MIUI2 -> buildMiui2(context, config, snapshot)
    }

    // ---------------- 通用组件 ----------------

    private fun buildStandard(
        context: Context,
        config: WidgetConfig,
        snapshot: WidgetSnapshot?,
        second: Boolean
    ): RemoteViews {
        val auto = config.style == WidgetStyles.AUTO
        val layout = when {
            second && auto -> R.layout.app_widget_layout2_auto
            second -> R.layout.app_widget_layout2
            auto -> R.layout.app_widget_layout_auto
            else -> R.layout.app_widget_layout
        }
        val views = RemoteViews(context.packageName, layout)
        if (!auto) {
            val dark = config.style == WidgetStyles.DARK
            views.setImageViewResource(R.id.img_bg, backgroundRes(dark, second))
            val titleColor = ContextCompat.getColor(
                context,
                if (dark) R.color.white_70 else R.color.app_widget_text_secondary
            )
            views.setTextColor(R.id.tv_left_title, titleColor)
            views.setTextColor(R.id.tv_center_title, titleColor)
            views.setTextColor(R.id.tv_right_title, titleColor)
            views.setTextColor(R.id.tv_left_value, config.textColor(context, config.a1))
            views.setTextColor(R.id.tv_center_value, config.textColor(context, config.a2))
            views.setTextColor(R.id.tv_right_value, config.textColor(context, config.a3))
        }
        views.setInt(R.id.img_bg, "setAlpha", alphaOf(config))
        views.setTextViewText(R.id.tv_left_title, config.a1Name)
        views.setTextViewText(R.id.tv_center_title, config.a2Name)
        views.setTextViewText(R.id.tv_right_title, config.a3Name)
        bindValues(views, snapshot?.values)
        if (second) {
            // 2x2 组件高度铺满时去掉底部留白（原版 setViewPadding(background, ...)）
            views.setViewPadding(
                android.R.id.background,
                0,
                0,
                0,
                if (config.match) 0 else UiUtils.dp(context, BOTTOM_PADDING_DP)
            )
        }
        BaseAppWidget.applyClicks(context, config, views)
        return views
    }

    private fun backgroundRes(dark: Boolean, second: Boolean): Int = when {
        second && dark -> R.drawable.bg_app_widget_dark2
        second -> R.drawable.bg_app_widget2
        dark -> R.drawable.bg_app_widget_dark
        else -> R.drawable.bg_app_widget
    }

    private fun bindValues(views: RemoteViews, values: WidgetValues?) {
        val shown = values ?: WidgetValues.PLACEHOLDER
        views.setTextViewText(R.id.tv_left_value, shown.left)
        views.setTextViewText(R.id.tv_center_value, shown.center)
        views.setTextViewText(R.id.tv_right_value, shown.right)
    }

    // ---------------- MIUI 小部件 ----------------

    private fun buildMiui(
        context: Context,
        config: WidgetConfig,
        snapshot: WidgetSnapshot?,
        miuiSupported: Int
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.miui_widget_layout)
        views.setTextViewText(R.id.tv_book, snapshot?.bookName ?: context.getString(R.string.app_name))
        views.setViewPadding(
            android.R.id.background,
            0,
            0,
            0,
            if (miuiSupported == 0 && isTallScreen(context) && !config.match) {
                UiUtils.dp(context, BOTTOM_PADDING_DP)
            } else {
                0
            }
        )
        val values = snapshot?.values
        if (values != null) {
            views.setViewVisibility(R.id.tv_left_title, View.VISIBLE)
            views.setViewVisibility(R.id.tv_center_title, View.VISIBLE)
            views.setViewVisibility(R.id.layout_left_value, View.VISIBLE)
            views.setViewVisibility(R.id.layout_center_value, View.VISIBLE)
            views.setViewVisibility(R.id.empty1, View.GONE)
            views.setViewVisibility(R.id.empty2, View.GONE)
            setSplitText(views, R.id.tv_left_value, R.id.tv_left_value2, values.left)
            setSplitText(views, R.id.tv_center_value, R.id.tv_center_value2, values.center)
            views.setTextViewText(R.id.tv_left_title, config.a1Name)
            views.setTextViewText(R.id.tv_center_title, config.a2Name)
        } else {
            views.setViewVisibility(R.id.tv_left_title, View.GONE)
            views.setViewVisibility(R.id.tv_center_title, View.GONE)
            views.setViewVisibility(R.id.layout_left_value, View.GONE)
            views.setViewVisibility(R.id.layout_center_value, View.GONE)
            views.setViewVisibility(R.id.empty1, View.VISIBLE)
            views.setViewVisibility(R.id.empty2, View.VISIBLE)
        }
        BaseAppWidget.applyClicks(context, config, views)
        return views
    }

    private fun buildMiui2(
        context: Context,
        config: WidgetConfig,
        snapshot: WidgetSnapshot?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.miui_widget_layout2)
        views.setTextViewText(R.id.tv_book, snapshot?.bookName ?: context.getString(R.string.app_name))
        applyBookCover(context, views, snapshot?.bookIcon)
        views.setViewVisibility(R.id.img_mask, View.VISIBLE)
        views.setViewVisibility(R.id.empty0, View.GONE)
        val values = snapshot?.values
        if (values != null) {
            views.setViewVisibility(R.id.tv_left_title, View.VISIBLE)
            views.setViewVisibility(R.id.layout_left_value, View.VISIBLE)
            views.setViewVisibility(R.id.layout2, View.VISIBLE)
            views.setViewVisibility(R.id.layout3, View.VISIBLE)
            views.setViewVisibility(R.id.empty1, View.GONE)
            views.setViewVisibility(R.id.layout_empty, View.GONE)
            setSplitText(views, R.id.tv_left_value, R.id.tv_left_value2, values.left)
            setSplitText(views, R.id.tv_center_value, R.id.tv_center_value2, values.center)
            setSplitText(views, R.id.tv_right_value, R.id.tv_right_value2, values.right)
            views.setTextViewText(R.id.tv_left_title, config.a1Name)
            views.setTextViewText(R.id.tv_center_title, config.a2Name)
            views.setTextViewText(R.id.tv_right_title, config.a3Name)
        } else {
            views.setViewVisibility(R.id.tv_left_title, View.GONE)
            views.setViewVisibility(R.id.layout_left_value, View.GONE)
            views.setViewVisibility(R.id.layout2, View.GONE)
            views.setViewVisibility(R.id.layout3, View.GONE)
            views.setViewVisibility(R.id.empty1, View.VISIBLE)
            views.setViewVisibility(R.id.layout_empty, View.VISIBLE)
        }
        BaseAppWidget.applyClicks(context, config, views)
        return views
    }

    /** MIUI 小部件的整数/小数分段显示（原版 MiuiWidget.c）。 */
    private fun setSplitText(views: RemoteViews, valueId: Int, value2Id: Int, text: String) {
        val index = text.indexOf('.')
        if (index < 0) {
            views.setTextViewText(valueId, text)
            views.setTextViewText(value2Id, "")
        } else {
            views.setTextViewText(valueId, text.substring(0, index))
            views.setTextViewText(value2Id, text.substring(index))
        }
    }

    /**
     * 把账本封面写进 MIUI2 小部件（原版 k5/f.java 的封面分支）：
     * 新封面和旧 homeN key 走 drawable 资源，"c" 走选图占位，http 与本地图片文件解码成 Bitmap
     * 走 setImageViewBitmap（RemoteViews 不能用 Glide 的 ImageView 回调），失败统一回退默认封面。
     */
    private fun applyBookCover(context: Context, views: RemoteViews, icon: String?) {
        ExtraBookCover.artwork(icon)?.let { resId ->
            views.setImageViewResource(R.id.img, resId)
            return
        }
        if (icon == "c") {
            views.setImageViewResource(R.id.img, R.drawable.ic_ui_cover_picker)
            return
        }
        val bitmap = loadCoverBitmap(context, icon.orEmpty())
        if (bitmap != null) {
            views.setImageViewBitmap(R.id.img, bitmap)
        } else {
            views.setImageViewResource(R.id.img, R.drawable.oentap_azure)
        }
    }

    /**
     * 解码自定义封面：http(s) 地址或 photo 目录下的图片文件名。
     * 在 [AppWidgetRefresher] 的后台线程调用，Glide 同步取图并给 3 秒上限，避免拖住组件刷新。
     */
    private fun loadCoverBitmap(context: Context, key: String): android.graphics.Bitmap? = try {
        val model: Any? = if (key.startsWith("http")) {
            key
        } else {
            val file = java.io.File(
                dev.shoreninth.rine.misc.DetailPhotoStore.photoDir(context),
                key
            )
            if (file.exists()) file else null
        }
        if (model == null) {
            null
        } else {
            com.bumptech.glide.Glide.with(context.applicationContext)
                .asBitmap()
                .load(model)
                .submit(COVER_BITMAP_PX, COVER_BITMAP_PX)
                .get(COVER_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
        }
    } catch (e: Exception) {
        null
    }

    /**
     * 屏幕长宽比 ≥ 1.94 判定（原版 f1.b.o()，全面屏）——MIUI 组件底部 40dp 留白的前置条件之一。
     * 结果缓存，避免每次渲染都取 WindowManager。
     */
    @Volatile
    private var tallScreen: Boolean? = null

    private fun isTallScreen(context: Context): Boolean {
        tallScreen?.let { return it }
        val result = try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? android.view.WindowManager
            if (wm == null) {
                false
            } else {
                val point = android.graphics.Point()
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getRealSize(point)
                val shortSide = minOf(point.x, point.y).toFloat()
                val longSide = maxOf(point.x, point.y).toFloat()
                shortSide > 0f && longSide / shortSide >= 1.94f
            }
        } catch (e: Exception) {
            false
        }
        tallScreen = result
        return result
    }

    private fun alphaOf(config: WidgetConfig): Int =
        (config.alpha.coerceIn(0, 100) / 100f * 255f).toInt()

    // ---------------- MIUI 宿主支持 ----------------

    /** 1 = MIUI 小部件宿主；0 = 普通桌面（结果会缓存，原版 MiuiWidget.b）。 */
    fun isMiuiWidgetSupported(context: Context): Int {
        val cached = miuiSupported
        if (cached != -1) return cached
        val result = try {
            val bundle: Bundle? = context.contentResolver.call(
                Uri.parse(MIUI_WIDGET_CLIENT),
                MIUI_SUPPORT_METHOD,
                null,
                null
            )
            if (bundle != null && bundle.getBoolean(MIUI_SUPPORT_KEY)) 1 else 0
        } catch (e: Exception) {
            0
        }
        miuiSupported = result
        return result
    }

    /** 当天 0 点（其它模块复用）。 */
    fun dayStart(time: Long = System.currentTimeMillis()): Long {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = time
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }
}
