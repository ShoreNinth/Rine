package dev.shoreninth.rine.appwidget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 仅 debug：把小组件三栏数值打到 logcat，便于真机核对统计口径。 */
class WidgetDumpReceiver : BroadcastReceiver() {

    companion object {
        private const val ACTION_TAP = "dev.shoreninth.rine.action.TEST_WIDGET_TAP"

        /** 渲染验证：--es cover home7 --ez match false [--ez miui1 true]。 */
        private const val ACTION_RENDER = "dev.shoreninth.rine.action.TEST_WIDGET_RENDER"

        private const val TAG_RENDER = "XxWidgetRender"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        // 点击组件的跳转验证：发一次与桌面点击等价的 PendingIntent（原版 BaseAppWidget.b）
        if (intent.action == ACTION_TAP) {
            val pi = BaseAppWidget.createPendingIntent(app)
            android.util.Log.d("XxWidgetDump", "tap pending=" + pi?.creatorPackage + " activity=" + pi?.isActivity)
            try {
                pi?.send()
            } catch (e: Exception) {
                android.util.Log.w("XxWidgetDump", "tap send failed", e)
            }
            return
        }
        if (intent.action == ACTION_RENDER) {
            // 生产路径里 WidgetRenderer 由 AppWidgetRefresher 的 executor 线程调用；
            // Glide 的 submit().get() 不允许在主线程执行，测试也放到后台线程，口径一致。
            val app = context.applicationContext
            Thread { renderCheck(app, intent) }.start()
            return
        }
        val pending = goAsync()
        Thread {
            try {
                kotlinx.coroutines.runBlocking {
                    val config = WidgetConfig(
                        a1 = WidgetTypes.DAY_SPEEDING,
                        a2 = WidgetTypes.MONTH_SPEEDING,
                        a3 = WidgetTypes.BUDGET
                    )
                    val values = WidgetDataLoader.values(app, config)
                    android.util.Log.d(
                        "XxWidgetDump",
                        "daySpeeding=" + values.left + " monthSpeeding=" + values.center + " budget=" + values.right
                    )
                    val today = WidgetDataLoader.values(app, config.copy(a1 = WidgetTypes.TODAY_BUDGET))
                    android.util.Log.d("XxWidgetDump", "todayBudget=" + today.left)
                    val assets = WidgetDataLoader.values(
                        app,
                        config.copy(a1 = WidgetTypes.ASSETS, a2 = WidgetTypes.DEBT, a3 = WidgetTypes.NET_ASSETS)
                    )
                    android.util.Log.d(
                        "XxWidgetDump",
                        "assets=" + assets.left + " debt=" + assets.center + " net=" + assets.right
                    )
                }
            } catch (e: Exception) {
                android.util.Log.w("XxWidgetDump", "dump failed", e)
            } finally {
                pending.finish()
            }
        }.start()
    }

    /**
     * 把 [WidgetRenderer] 构建出来的 RemoteViews 真正 apply 到临时容器里，
     * 量出背景 paddingBottom 与封面 ImageView 的 drawable 类型，
     * 用来验证 MIUI 组件底部留白条件（scheme_gaps G11）与账本封面加载（G12）——
     * 这两项没法在模拟器桌面上添加 MIUI 组件来验证。
     */
    private fun renderCheck(app: Context, intent: Intent) {
        try {
            val config = WidgetPrefs.load(app)
            val match = intent.getBooleanExtra("match", config.match)
            val effective = config.copy(match = match)
            val snapshot = WidgetSnapshot(
                values = WidgetValues("1.00", "2.00", "3.00"),
                bookName = "测试账本",
                bookIcon = intent.getStringExtra("cover")
            )
            // 诊断：自定义封面文件是否可见（RemoteViews 里读不到时会静默回退 home0）
            val probe = intent.getStringExtra("cover")
            if (probe != null && probe.isNotEmpty() && !probe.startsWith("home") && probe != "c") {
                val dir = dev.shoreninth.rine.misc.DetailPhotoStore.photoDir(app)
                val f = java.io.File(dir, probe)
                android.util.Log.d(
                    TAG_RENDER,
                    "probe dir=" + dir.absolutePath + " exists=" + f.exists() +
                        " readable=" + f.canRead() + " size=" + f.length()
                )
            }
            val kind = if (intent.getBooleanExtra("miui1", false)) WidgetKind.MIUI else WidgetKind.MIUI2
            val views = WidgetRenderer.build(app, kind, effective, snapshot)
            val host = android.widget.FrameLayout(app)
            val view = views.apply(app, host)
            android.util.Log.d(
                TAG_RENDER,
                "kind=" + kind.name + " cover=" + snapshot.bookIcon + " match=" + match
            )
            val bg = view.findViewById<android.view.View>(android.R.id.background)
            if (bg != null) {
                android.util.Log.d(TAG_RENDER, "padding bottom=" + bg.paddingBottom)
            } else {
                android.util.Log.d(TAG_RENDER, "padding: background not found")
            }
            val img = view.findViewById<android.widget.ImageView>(dev.shoreninth.rine.R.id.img)
            if (img != null) {
                val d = img.drawable
                val bmp = (d as? android.graphics.drawable.BitmapDrawable)?.bitmap
                android.util.Log.d(
                    TAG_RENDER,
                    "cover cls=" + d?.javaClass?.simpleName +
                        " bitmap=" + (bmp != null) + " bmpW=" + (bmp?.width ?: 0) + " bmpH=" + (bmp?.height ?: 0)
                )
            }
        } catch (e: Exception) {
            android.util.Log.w(TAG_RENDER, "render failed", e)
        }
    }

}
