package dev.shoreninth.rine.appwidget

import android.content.Context
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 小组件刷新调度（原版 k5.a / k5.b / k5.c / k5.e / k5.f 的合并版）：
 * 在 Executor 线程里查库算数，算完直接 updateAppWidget。
 *
 * 数据变更后（新增/编辑/删除明细、切账本、改预算、改设置……）调用
 * [refresh]，任意模块都可以调；单个 Provider 里也有同名的 `refresh(context)`。
 */
object AppWidgetRefresher {

    private val executor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "app-widget")
    }

    /** 重算数据并刷新全部已添加的小组件。 */
    fun refresh(context: Context) = update(context, true)

    /**
     * 没有 Context 的写库路径用的无参刷新（原版所有写库点后面都会调 `AppWidget.b()`）。
     * 走 [dev.shoreninth.rine.app.App.instance]，线程安全。
     */
    fun refresh() = refresh(dev.shoreninth.rine.app.App.instance)

    /** 只重绘（配置没变、只想重刷外观时用）。 */
    fun redraw(context: Context) = update(context, false)

    /**
     * @param reload true 时重新查库计算金额；false 时三栏显示占位 "..."。
     */
    fun update(context: Context, reload: Boolean) {
        val app = context.applicationContext
        executor.execute {
            val config = WidgetPrefs.load(app)
            var snapshot: WidgetSnapshot? = null
            if (reload) {
                snapshot = try {
                    runBlocking { WidgetDataLoader.load(app, config) }
                } catch (e: Exception) {
                    null
                }
            }
            try {
                WidgetRenderer.updateAll(app, config, snapshot)
            } catch (e: Exception) {
                // 宿主异常时不要连带 provider 崩掉
            }
        }
    }
}
