package dev.shoreninth.rine.auto

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.appcompat.view.ContextThemeWrapper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.shoreninth.rine.R
import dev.shoreninth.rine.auto.parser.ParserModel
import dev.shoreninth.rine.databinding.AutoConfirmPanelBinding

/**
 * 原版式悬浮确认面板。
 *
 * 原版 com.cxincx.base.activity.BaseBottomSheetDialog.show() 在「非 Activity 上下文」里把
 * BottomSheetDialog 的窗口类型改成 2038（TYPE_APPLICATION_OVERLAY）/ 2003，
 * 于是同一个面板在无障碍服务里就变成悬浮窗，必须有 SYSTEM_ALERT_WINDOW。
 *
 * 这里用等价实现：WindowManager.addView + TYPE_APPLICATION_OVERLAY（8.0 以下 TYPE_SYSTEM_ALERT），
 * 面板布局与兜底 Activity 共用 [AutoConfirmPanelController]。
 */
internal class AutoConfirmOverlay(
    private val context: Context,
    private val model: ParserModel,
    private val packageName: String,
    private val existingDetailId: Long,
    private val onDismissed: () -> Unit
) : SavedStateRegistryOwner {

    // WindowManager 创建的悬浮窗没有 Activity，为共用的 Compose 分段栏提供窗口生命周期。
    override val lifecycle = LifecycleRegistry(this)
    private val stateController = SavedStateRegistryController.create(this)
    override val savedStateRegistry get() = stateController.savedStateRegistry

    private var windowManager: WindowManager? = null
    private var root: View? = null
    private var controller: AutoConfirmPanelController? = null
    private var dismissed = false

    /** 主线程调用；返回 false 表示没加成（调用方回落到 Activity/通知兜底）。 */
    fun show(): Boolean {
        val app = context.applicationContext
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return false
        val themed = ContextThemeWrapper(app, R.style.Theme_OenTap)
        val binding = AutoConfirmPanelBinding.inflate(LayoutInflater.from(themed))
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "oentap-auto-confirm"
        }
        return try {
            stateController.performRestore(null)
            lifecycle.currentState = Lifecycle.State.RESUMED
            windowManager = wm
            val panel = AutoConfirmPanelController(
                context = themed,
                binding = binding,
                model = model,
                packageName = packageName,
                existingDetailId = existingDetailId,
                onOpenExisting = { detailId -> AutoConfirmHost.openDetail(app, detailId) },
                onRestart = { deleteExisting ->
                    AutoConfirmHost.restart(
                        app, model, packageName,
                        if (deleteExisting) existingDetailId else 0L
                    )
                },
                onClosed = { dismiss() }
            )
            controller = panel
            // 在窗口分发层处理返回。搜索框、金额框或分段栏获得焦点时，根视图的按键监听不会触发。
            val window = object : FrameLayout(themed) {
                override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                    if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
                    if (event.action == KeyEvent.ACTION_UP && !event.isCanceled && !panel.dismissPicker()) {
                        dismiss()
                    }
                    return true
                }
            }
            window.isFocusableInTouchMode = true
            window.setViewTreeLifecycleOwner(this)
            window.setViewTreeSavedStateRegistryOwner(this)
            window.addView(binding.root)
            root = window
            wm.addView(window, params)
            window.requestFocus()
            panel.bind()
            true
        } catch (e: Exception) {
            Log.w(TAG, "悬浮确认面板添加失败", e)
            releaseWindow()
            false
        }
    }

    fun dismiss() {
        if (dismissed) return
        dismissed = true
        releaseWindow()
        onDismissed()
    }

    private fun releaseWindow() {
        controller?.onHostDestroyed()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) {
            lifecycle.currentState = Lifecycle.State.DESTROYED
        }
        controller = null
        val view = root
        root = null
        if (view != null) {
            runCatching { windowManager?.removeView(view) }
                .onFailure { Log.w(TAG, "悬浮确认面板移除失败", it) }
        }
        windowManager = null
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        }

    private companion object {
        private const val TAG = "XxAuto"
    }
}
