package dev.shoreninth.rine.appwidget

import android.appwidget.AppWidgetManager
import android.content.Context

/**
 * 通用桌面小组件 2（2x2，原版 widget/appwidget/AppWidget2）。
 *
 * 布局：res/layout/app_widget_layout2.xml、app_widget_layout2_auto.xml
 * 配置：res/xml/app_widget_config2.xml
 */
class AppWidget2 : BaseAppWidget() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        AppWidgetRefresher.update(context, true)
    }

    companion object {
        /** 数据变更后刷新全部小组件。 */
        fun refresh(context: Context) = AppWidgetRefresher.refresh(context)
    }
}
