package dev.shoreninth.rine.appwidget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent

/**
 * MIUI 小部件（原版 widget/appwidget/MiuiWidget，布局 miui_widget_layout.xml、配置 miui_widget_config.xml）。
 *
 * MIUI 宿主通过 miui.appwidget.action.APPWIDGET_UPDATE 广播刷新，所以在 [onReceive] 里单独接了一下。
 */
class MiuiWidget : BaseAppWidget() {

    override fun onReceive(context: Context, intent: Intent) {
        if (ACTION_MIUI_UPDATE == intent.action) {
            val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
            onUpdate(context, AppWidgetManager.getInstance(context), ids ?: intArrayOf())
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        AppWidgetRefresher.update(context, true)
    }

    companion object {

        /** MIUI 宿主的刷新广播。 */
        const val ACTION_MIUI_UPDATE = "miui.appwidget.action.APPWIDGET_UPDATE"

        /** 数据变更后刷新全部小组件。 */
        fun refresh(context: Context) = AppWidgetRefresher.refresh(context)

        /** 当前是否为 MIUI 小部件宿主（1 是 / 0 否）。 */
        fun isSupported(context: Context): Int = WidgetRenderer.isMiuiWidgetSupported(context)
    }
}
