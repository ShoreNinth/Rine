package dev.shoreninth.rine.appwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import dev.shoreninth.rine.R
import dev.shoreninth.rine.main.entry.DetailCreateActivity

/**
 * 四个桌面小组件的公共基类（原版 widget.appwidget.BaseAppWidget）。
 *
 * 只负责「点击组件」的行为与跳转意图；渲染在 [WidgetRenderer]，刷新调度在 [AppWidgetRefresher]。
 */
abstract class BaseAppWidget : AppWidgetProvider() {

    companion object {

        private const val REQUEST_OPEN_APP = 10
        private const val REQUEST_CREATE = 11

        private fun pendingFlags(): Int =
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        /** 当前是否还有可用账本（原版 c3.h.w()）。查询失败时按「有账本」处理，保住原行为。 */
        private fun hasBook(context: Context): Boolean = try {
            kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                dev.shoreninth.rine.data.AppDatabase.get(context).accountBookDao().all().isNotEmpty()
            }
        } catch (e: Exception) {
            true
        }

        /** 打开应用（原版 context.packageManager.getLaunchIntentForPackage）。 */
        fun appPendingIntent(context: Context): PendingIntent? {
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return try {
                PendingIntent.getActivity(context, REQUEST_OPEN_APP, intent, pendingFlags())
            } catch (e: Exception) {
                null
            }
        }

        /** 打开「记一笔」（原版 new Intent(context, DetailCreateActivity.class)）。 */
        fun createPendingIntent(context: Context): PendingIntent? {
            // 原版 BaseAppWidget.java:21：没有账本时点组件改开首页（c3.h.w()），
            // 否则会进到一个不可保存的空记账页。
            if (!hasBook(context)) return appPendingIntent(context)
            val intent = Intent(context, DetailCreateActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return try {
                PendingIntent.getActivity(context, REQUEST_CREATE, intent, pendingFlags())
            } catch (e: Exception) {
                null
            }
        }

        /**
         * 按「点击组件」设置绑定点击区域（原版 BaseAppWidget.a）：
         * 0 打开记账页 / 1 打开应用 / 2 左侧打开应用、右侧打开记账页。
         */
        fun applyClicks(context: Context, config: WidgetConfig, views: RemoteViews) {
            when (config.action) {
                WidgetActions.BOTH -> {
                    views.setViewVisibility(R.id.layout_click, View.VISIBLE)
                    val app = appPendingIntent(context)
                    if (app != null) views.setOnClickPendingIntent(R.id.layout_left, app)
                    val create = createPendingIntent(context) ?: app
                    if (create != null) views.setOnClickPendingIntent(R.id.layout_right, create)
                }

                WidgetActions.OPEN_APP -> {
                    views.setViewVisibility(R.id.layout_click, View.GONE)
                    appPendingIntent(context)?.let {
                        views.setOnClickPendingIntent(android.R.id.background, it)
                    }
                }

                else -> {
                    views.setViewVisibility(R.id.layout_click, View.GONE)
                    val create = createPendingIntent(context) ?: appPendingIntent(context)
                    if (create != null) views.setOnClickPendingIntent(android.R.id.background, create)
                }
            }
        }
    }
}
