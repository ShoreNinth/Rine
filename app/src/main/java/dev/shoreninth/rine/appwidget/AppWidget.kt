package dev.shoreninth.rine.appwidget

import android.appwidget.AppWidgetManager
import android.content.Context

/**
 * 通用桌面小组件（1x3，原版 widget/appwidget/AppWidget）。
 *
 * 布局：res/layout/app_widget_layout.xml、app_widget_layout_auto.xml
 * 配置：res/xml/app_widget_config.xml
 */
class AppWidget : BaseAppWidget() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        AppWidgetRefresher.update(context, true)
    }

    companion object {
        /** 数据变更后刷新全部小组件（原版 AppWidget.b()）。 */
        fun refresh(context: Context) = AppWidgetRefresher.refresh(context)
    }
}
