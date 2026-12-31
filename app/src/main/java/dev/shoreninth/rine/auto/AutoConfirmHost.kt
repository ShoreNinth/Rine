package dev.shoreninth.rine.auto

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.shoreninth.rine.R
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.auto.data.AutoSourceMeta
import dev.shoreninth.rine.auto.parser.ParserModel
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 识别结果 → 确认面板的统一入口（等价原版 AutoService.n → b4.d → AutoWidget.show）。
 *
 * 展示优先级：
 * 1. 有悬浮窗权限：WindowManager 悬浮面板（原版式，见 [AutoConfirmOverlay]）；
 * 2. 没有权限或悬浮面板加不上：透明 Activity（全屏底部面板，[AutoConfirmActivity]）兜底，
 *    同时发一条可点开的确认通知，保证一定看得见、绝不静默落库；
 * 3. Activity 也起不来（后台启动被限制）：通知 + 提示，用户点通知即可确认。
 *
 * 同一个识别结果在面板关闭前不会重复弹（原版用 AutoWidget.sShowing 做同样的事）。
 */
object AutoConfirmHost {

    internal const val TAG = "XxAuto"

    private const val CHANNEL_ID = "xxjz_auto_confirm"
    private const val NOTIFY_ID = 1001
    private const val SHOWING_TIMEOUT_MS = 120_000L

    /** 「继续识别 / 删除重记」后重新弹面板的延时（等旧宿主销毁完成）。 */
    private const val RESTART_DELAY_MS = 350L

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var overlay: AutoConfirmOverlay? = null

    @Volatile
    private var showing = false

    /** 兜底页（[AutoConfirmActivity]）是否真的显示出来了。 */
    @Volatile
    private var activityVisible = false

    @Volatile
    private var showingAt = 0L

    /** 是否已有确认面板在显示。 */
    val isShowing: Boolean get() = showing

    /**
     * 弹确认面板（主线程无关，内部切主线程）。
     *
     * @param context          任意 context（内部取 applicationContext）
     * @param model            解析结果
     * @param packageName      来源包名，用于渠道名与兜底通知
     * @param existingDetailId 命中重复账单时为那条明细的 id（>0 进入「该账单已添加」模式）
     */
    fun show(context: Context, model: ParserModel, packageName: String, existingDetailId: Long = 0L) {
        if (model.entity.amount <= 0.0) return
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        synchronized(this) {
            if (showing && now - showingAt < SHOWING_TIMEOUT_MS) {
                val pending = AutoPipeline.decodeModel(AutoSettings.get(app).pendingConfirm)
                if (pending == null || !AutoPipeline.isSameTransaction(pending, model)) {
                    AutoPipeline.archiveWhilePanelOpen(app, model, packageName)
                }
                return
            }
            showing = true
            showingAt = now
        }
        val settings = AutoSettings.get(app)
        settings.pendingConfirm = AutoPipeline.encodeModel(model)
        settings.pendingConfirmPackage = packageName
        settings.pendingConfirmExistingId = existingDetailId
        mainHandler.post { present(app, model, packageName, existingDetailId) }
    }

    /**
     * 回到前台时补弹未确认的识别结果。
     *
     * 无悬浮窗权限时兜底页走 startActivity，但 Android 10+ 会拦截「后台应用启动 Activity」
     * （ActivityTaskManager: Background activity launch blocked），此时只剩一条确认通知。
     * 用户下次打开 App（[dev.shoreninth.rine.main.MainActivity.onResume]）时调用这里把面板补出来，
     * 保证识别结果不会既不入账也看不见。
     *
     * @return 是否补弹了面板
     */
    fun showPending(context: Context): Boolean {
        // 悬浮面板或兜底页正在显示时不重复弹（后台拦下的那次可能把 showing 留着，这里只认真实可见状态）
        if (overlay != null || activityVisible) return false
        val app = context.applicationContext
        val settings = AutoSettings.get(app)
        val json = settings.pendingConfirm?.takeIf { it.isNotEmpty() } ?: return false
        val model = AutoPipeline.decodeModel(json)
        if (model == null) {
            settings.clearPendingConfirm()
            return false
        }
        synchronized(this) {
            showing = false
            showingAt = 0L
        }
        show(app, model, settings.pendingConfirmPackage.orEmpty(), settings.pendingConfirmExistingId)
        return true
    }

    /** 兜底页显示出来时调用（[AutoConfirmActivity]），避免补弹时重复拉起。 */
    fun onActivityShown() {
        activityVisible = true
    }

    /** 面板关闭（保存/忽略/返回键/兜底页销毁）后清理状态。 */
    fun onPanelClosed(context: Context) {
        val app = context.applicationContext
        showing = false
        showingAt = 0L
        overlay = null
        activityVisible = false
        AutoSettings.get(app).clearPendingConfirm()
        cancelPendingNotification(app)
    }

    /**
     * 打开命中重复的那条明细（原版 AutoWidget 编辑态的「打开明细」→ startToEditFromAuto）。
     *
     * 面板宿主可能是 service/悬浮窗 context，这里必须带 NEW_TASK 才能起 Activity。
     */
    fun openDetail(context: Context, detailId: Long) {
        if (detailId <= 0L) return
        try {
            context.startActivity(
                Intent(context, DetailCreateActivity::class.java)
                    .putExtra(DetailCreateActivity.EXTRA_DETAIL_ID, detailId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Log.w(TAG, "打开明细失败", e)
        }
    }

    /**
     * 「继续识别 / 删除重记」（原版 AutoWidget 编辑态的 btnDraft / btnCancel 两个分支）：
     * 关掉当前面板，deleteDetailId > 0 时先删掉命中的那条自动明细并重算余额，
     * 再用同一条识别结果重新弹一个「新建」面板。
     *
     * 宿主（悬浮窗/兜底页）已由控制器自己关闭，这里延时补弹，避免新的弹窗被旧宿主的销毁回调立刻清掉。
     */
    fun restart(context: Context, model: ParserModel, packageName: String, deleteDetailId: Long) {
        val app = context.applicationContext
        onPanelClosed(app)
        if (deleteDetailId > 0L) deleteDetail(app, deleteDetailId)
        mainHandler.postDelayed({ show(app, model, packageName) }, RESTART_DELAY_MS)
    }

    /** 删除一条自动记账明细并重算涉及账户的余额（原版 w.java case3 → a4.b(0, id)）。 */
    private fun deleteDetail(app: Context, detailId: Long) {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val db = AppDatabase.get(app)
                val row = db.detailDao().findById(detailId) ?: return@launch
                val repository = LedgerRepository(db)
                repository.delete(detailId)
                listOf(row.accountId, row.account2Id)
                    .filter { it > 0L }
                    .distinct()
                    .forEach { repository.recomputeAccountBalance(it) }
            } catch (e: Exception) {
                Log.w(TAG, "删除重复自动明细失败", e)
            }
        }
    }

    private fun present(app: Context, model: ParserModel, packageName: String, existingDetailId: Long) {
        if (AutoStarter.hasOverlayPermission(app)) {
            val panel = AutoConfirmOverlay(app, model, packageName, existingDetailId) { onPanelClosed(app) }
            val ok = try {
                panel.show()
            } catch (e: Exception) {
                Log.w(TAG, "悬浮确认面板异常", e)
                false
            }
            if (ok) {
                overlay = panel
                return
            }
        }
        // 无悬浮窗权限 / 悬浮面板失败：Activity 兜底，并始终留一条确认通知
        val started = AutoConfirmActivity.start(app, model, packageName, existingDetailId)
        notifyPending(app, model, packageName, existingDetailId)
        if (!started) {
            showing = false
            showingAt = 0L
            AutoPipeline.toast(app, app.getString(R.string.auto_confirm_overlay_tip))
        }
    }

    private fun notifyPending(context: Context, model: ParserModel, packageName: String, existingDetailId: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                Log.i(TAG, "缺少通知权限，无法提醒确认")
                return
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            ensureChannel(context, manager)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFY_ID,
                AutoConfirmActivity.intentFor(context, model, packageName, existingDetailId),
                flags
            )
            val channel = model.channel?.takeIf { it.isNotBlank() }
                ?: AutoSourceMeta.appName(context, packageName)
            val amount = AmountUtils.plain(Math.abs(model.entity.amount))
            val text = context.getString(R.string.auto_confirm_notify_text, channel, amount)
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.oentap_mark)
                .setContentTitle(context.getString(R.string.auto_confirm_notify_title))
                .setContentText(text)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
            manager.notify(NOTIFY_ID, notification)
        } catch (e: Exception) {
            Log.w(TAG, "确认通知发送失败", e)
        }
    }

    private fun ensureChannel(context: Context, manager: NotificationManager) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.auto_confirm_notify_channel),
            NotificationManager.IMPORTANCE_HIGH
        )
        channel.description = context.getString(R.string.auto_confirm_notify_channel_desc)
        manager.createNotificationChannel(channel)
    }

    private fun cancelPendingNotification(context: Context) {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            manager.cancel(NOTIFY_ID)
        } catch (e: Exception) {
            Log.w(TAG, "确认通知撤销失败", e)
        }
    }
}
