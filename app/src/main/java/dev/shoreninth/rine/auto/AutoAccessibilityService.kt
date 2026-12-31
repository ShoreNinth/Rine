package dev.shoreninth.rine.auto

import android.accessibilityservice.AccessibilityService
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.ContextCompat
import dev.shoreninth.rine.R
import dev.shoreninth.rine.auto.AutoNotifyManager
import dev.shoreninth.rine.auto.AutoPipeline
import dev.shoreninth.rine.auto.AutoServiceReceiver
import dev.shoreninth.rine.auto.AutoStarter
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.auto.data.AutoSourceConfig
import dev.shoreninth.rine.auto.data.AutoSourceMeta
import dev.shoreninth.rine.auto.parser.AutoPageParser
import dev.shoreninth.rine.auto.parser.PageDetector
import dev.shoreninth.rine.auto.parser.PageText

/**
 * 一点记自动记账无障碍服务。
 *
 * 流程：
 * 1. 只监听 AutoSourceConfig 里勾选的包名（微信/支付宝/云闪付/…），由 serviceInfo.packageNames 限定；
 * 2. 页面变化后延迟一小段时间（微信/支付宝 120~300ms，云闪付更长）再抓取，
 *    避免付款页动画/加载中途取到大半截数据；
 * 3. 抓当前窗口的文本，交给 PageDetector 判断页面类型，
 *    再交给对应 Parser 解析；解析成功后进 AutoPipeline（直接入账或存入草稿）。
 *
 * 注意：不打印任何金额/账户信息，只打错误堆栈。
 */
open class AutoAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val pending = mutableMapOf<Int, PendingCapture>()
    private var windowId = -1
    private var windowClass: String? = null
    private lateinit var config: AutoSourceConfig
    private val receiver = AutoServiceReceiver(::refreshSources)
    private var receiverRegistered = false

    private class PendingCapture(val task: Runnable, val event: AccessibilityEvent)

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected = true
        paused = false
        activeInstance = this
        AutoSettings.get(this).onServiceConnected()
        registerReceivers()
        refreshSources()
    }

    private fun refreshSources() {
        config = AutoSettings.get(this).sourceConfig()
        val packages = config.packages()
        serviceInfo?.let { info ->
            // 空名单在系统侧表示所有包，此时只订阅自己的包，事件入口仍按配置过滤。
            info.packageNames = packages.ifEmpty { listOf(packageName) }.toTypedArray()
            info.notificationTimeout = 0L
            setServiceInfo(info)
        }
        if (packages.isEmpty()) {
            AutoStarter.toast(this, getString(R.string.auto_no_app))
            AutoNotifyManager.stopForeground(this)
            AutoNotifyManager.cancel(this)
            return
        }
        refreshForeground()
    }

    private fun refreshForeground() {
        if (AutoSettings.get(this).enabled) {
            AutoNotifyManager.startForeground(this, paused)
        } else {
            AutoNotifyManager.stopForeground(this)
            AutoNotifyManager.cancel(this)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (paused) return
        val settings = AutoSettings.get(this)
        if (!settings.enabled) return
        val pkg = event.packageName?.toString() ?: return
        if (!config.isEnabled(pkg)) return
        val eventType = event.eventType
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            return
        }
        val cls = event.className?.toString()
        if (pkg in DOUYIN_PACKAGES && cls in IGNORED_CLASSES) return
        val wechat = config.isWechat(pkg)
        if (event.windowId != windowId || eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            windowId = event.windowId
            windowClass = cls.takeIf { eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED }
        }
        val snapshot = AccessibilityEvent.obtain(event)
        pending.remove(eventType)?.let { previous ->
            handler.removeCallbacks(previous.task)
            recycleEvent(previous.event)
        }
        val delay = when {
            wechat -> 120L
            pkg == AutoSourceConfig.PKG_ALI -> 300L
            pkg == AutoSourceConfig.PKG_YSF -> 400L
            else -> 150L
        }
        val effectiveClass = if (wechat) windowClass ?: cls else cls
        lateinit var task: Runnable
        task = Runnable {
            val current = pending[eventType]
            if (current?.task !== task) {
                recycleEvent(snapshot)
                return@Runnable
            }
            pending.remove(eventType)
            val source = if (wechat) captureSource(snapshot) else null
            recycleEvent(snapshot)
            collectAndParse(pkg, effectiveClass, source, wechat)
        }
        pending[eventType] = PendingCapture(task, snapshot)
        handler.postDelayed(task, delay)
    }

    private fun captureSource(event: AccessibilityEvent): AccessibilityNodeInfo? {
        return try {
            event.source
        } catch (e: Exception) {
            Log.w(TAG, "获取事件节点失败", e)
            null
        }
    }

    private fun recycleEvent(event: AccessibilityEvent) {
        try {
            event.recycle()
        } catch (e: Exception) {
            Log.w(TAG, "释放无障碍事件失败", e)
        }
    }

    private fun recycleNode(node: AccessibilityNodeInfo?) {
        if (node == null) return
        try {
            node.recycle()
        } catch (e: Exception) {
            Log.w(TAG, "释放节点失败", e)
        }
    }

    override fun onInterrupt() {
        // 系统中断无障碍服务时不做处理
    }

    override fun onDestroy() {
        connected = false
        if (activeInstance === this) activeInstance = null
        handler.removeCallbacksAndMessages(null)
        pending.values.forEach { recycleEvent(it.event) }
        pending.clear()
        if (receiverRegistered) {
            try {
                unregisterReceiver(receiver)
            } catch (e: Exception) {
                Log.w(TAG, "注销广播失败", e)
            }
            receiverRegistered = false
        }
        AutoNotifyManager.stopForeground(this)
        AutoNotifyManager.cancel(this)
        super.onDestroy()
    }

    // ---- 页面抓取 ----

    private fun collectAndParse(
        pkg: String,
        cls: String?,
        eventSource: AccessibilityNodeInfo?,
        requireEventSource: Boolean
    ) {
        var root = eventSource
        try {
            if (paused) return
            val settings = AutoSettings.get(this)
            if (!settings.enabled) return
            if (!config.isEnabled(pkg)) return

            if (root == null) {
                if (requireEventSource) return
                root = try {
                    rootInActiveWindow
                } catch (e: Exception) {
                    Log.w(TAG, "获取窗口根节点失败", e)
                    null
                } ?: return
            }

            val texts = ArrayList<String>()
            val limit = if (pkg == AutoSourceConfig.PKG_YSF) 2000 else 200
            if (root.packageName?.toString() != pkg) return
            collectTexts(root, texts, limit, intArrayOf(0))

            if (texts.isEmpty()) return
            val channel = AutoSourceMeta.appName(this, pkg)
            val model = AutoPageParser.parse(pkg, cls, texts, config, channel)
            if (model == null) {
                if (PageDetector.isExitPage(pkg, cls, texts)) {
                    processedPage = null
                }
                return
            }
            if (!model.isValid()) return

            // 同一页面文本 + 金额在 5 分钟内只处理一次（页面内容变化会重新触发；重新打开页面可再次识别）
            val signature = listOf(pkg, model.pageKind, model.entity.detailType, model.entity.amount, model.shop).joinToString("|")
            val now = System.currentTimeMillis()
            if (signature == processedPage && now - processedAt < PAGE_DEDUPE_MS) return
            processedPage = signature
            processedAt = now

            AutoPipeline.submit(this, model, pkg)
        } catch (e: Exception) {
            Log.w(TAG, "遍历节点失败", e)
        } finally {
            recycleNode(root)
        }
    }

    private fun collectTexts(
        node: AccessibilityNodeInfo?,
        out: MutableList<String>,
        limit: Int,
        counter: IntArray
    ) {
        if (node == null || node.isPassword) return
        if (out.size >= limit || counter[0] >= MAX_NODES) return
        counter[0]++
        val childCount = node.childCount
        if (childCount > 0) {
            for (index in 0 until childCount) {
                val child = try {
                    node.getChild(index)
                } catch (e: Exception) {
                    null
                }
                if (child != null) {
                    try {
                        collectTexts(child, out, limit, counter)
                    } finally {
                        child.recycle()
                    }
                }
                if (out.size >= limit || counter[0] >= MAX_NODES) return
            }
            return
        }
        val text = node.text?.toString()?.let { PageText.clean(it) }
        if (!text.isNullOrEmpty()) {
            out.add(text)
            return
        }
        val description = node.contentDescription?.toString()?.let { PageText.clean(it) }
        if (!description.isNullOrEmpty()) out.add(description)
    }

    private fun registerReceivers() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(AutoServiceReceiver.ACTION_PAUSE)
            addAction(AutoServiceReceiver.ACTION_UPDATE)
            addAction(AutoServiceReceiver.ACTION_CLOSE)
        }
        try {
            ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "注册广播失败", e)
        }
    }

    companion object {
        private const val TAG = "OenTapAutoService"
        private const val MAX_NODES = 2000

        @Volatile
        private var activeInstance: AutoAccessibilityService? = null

        fun refreshForegroundState() {
            activeInstance?.refreshForeground()
        }

        /** 服务是否已连接（设置页显示开关状态用）。 */
        @Volatile
        var connected: Boolean = false
            private set

        /** 用户是否在常驻通知里暂停了识别。 */
        @Volatile
        var paused: Boolean = false

        /** 当前已处理页面的签名（用于避免同一页面反复入账）。 */
        @Volatile
        private var processedPage: String? = null

        /** 上次处理时间（毫秒），超过 [PAGE_DEDUPE_MS] 允许重新识别。 */
        @Volatile
        private var processedAt: Long = 0L

        private const val PAGE_DEDUPE_MS = 300_000L
        private val DOUYIN_PACKAGES = setOf(
            AutoSourceConfig.PKG_DY, AutoSourceConfig.PKG_DYJS, AutoSourceConfig.PKG_DYHS,
            AutoSourceConfig.PKG_DYSC, AutoSourceConfig.PKG_DSS
        )

        private val IGNORED_CLASSES = setOf(
            "android.widget.FrameLayout",
            "android.widget.LinearLayout",
            "android.widget.RelativeLayout",
            "android.widget.Button",
            "android.widget.ImageView",
            "android.widget.ProgressBar",
            "android.widget.SeekBar",
            "android.widget.EditText",
            "android.view.ViewGroup",
            "androidx.recyclerview.widget.RecyclerView",
            "androidx.viewpager.widget.ViewPager"
        )
    }
}
