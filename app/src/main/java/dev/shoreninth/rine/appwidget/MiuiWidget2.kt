package dev.shoreninth.rine.appwidget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent

/**
 * MIUI 小部件 2（带账本封面，原版 widget/appwidget/MiuiWidget2）。
 *
 * 布局：res/layout/miui_widget_layout2.xml；配置：res/xml/miui_widget_config2.xml
 */
class MiuiWidget2 : BaseAppWidget() {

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
    }
}
