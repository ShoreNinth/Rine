package dev.shoreninth.rine.core.base

import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * 全部页面的根基类，生命周期顺序与调用点对齐原版 BaseActivity：
 * initTheme -> initContentView -> initStatusBar -> initView -> initActionBar。
 */
abstract class BaseActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(dev.shoreninth.rine.core.util.FontScaleHelper.wrap(newBase))
    }

    private var firstStart = true
    private var paused = false
    private var loadingDialog: androidx.appcompat.app.AlertDialog? = null

    /** 是否显示返回箭头（默认显示）。 */
    protected open val displayHomeAsUpEnabled: Boolean = true

    /** 内容布局（子类在这里 setContentView）。 */
    protected abstract fun initContentView()

    /** 视图初始化。 */
    protected abstract fun initView(savedInstanceState: Bundle?)

    /** 状态栏/导航栏图标深浅跟随夜间模式。 */
    private fun setupSystemBars() {
        val nightMode = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val controller = androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !nightMode
        controller.isAppearanceLightNavigationBars = !nightMode
    }

    protected open fun initTheme() {}

    protected open fun initStatusBar() {}

    protected open fun initActionBar() {
        supportActionBar?.setDisplayHomeAsUpEnabled(displayHomeAsUpEnabled)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
            dev.shoreninth.rine.core.Settings.get(this).dynamicTheme
        ) {
            com.google.android.material.color.DynamicColors.applyToActivityIfAvailable(this)
        }
        setupSystemBars()
        initTheme()
        initContentView()
        initStatusBar()
        initView(savedInstanceState)
        initActionBar()
        initBackPressedCallback()
    }

    private fun initBackPressedCallback() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (notifyFragmentOnBackPressed() || onBackPressedCompat()) return
                isEnabled = false
                performBackPressed()
            }
        })
    }

    /** 让当前可见 Fragment 优先处理返回键。 */
    protected open fun notifyFragmentOnBackPressed(): Boolean {
        supportFragmentManager.fragments.forEach { fragment ->
            if (fragment is XxFragment<*> && fragment.isVisible && fragment.onBackPressed()) return true
        }
        return false
    }

    protected open fun onBackPressedCompat(): Boolean = false

    protected fun performBackPressed() {
        onBackPressedDispatcher.onBackPressed()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home && displayHomeAsUpEnabled) {
            performBackPressed()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onResume() {
        super.onResume()
        paused = false
        if (firstStart) firstStart = false
    }

    override fun onPause() {
        super.onPause()
        paused = true
    }

    override fun onDestroy() {
        dismissLoadingDialog()
        super.onDestroy()
    }

    fun isFirstStart(): Boolean = firstStart

    fun isPausedState(): Boolean = paused

    fun isFinishingOrDestroyed(): Boolean = isFinishing || isDestroyed

    // ---------------- ActionBar 工具 ----------------

    protected fun setActionBarTitle(title: CharSequence?) {
        supportActionBar?.title = title
    }

    protected fun setActionBarTitle(resId: Int) = setActionBarTitle(getString(resId))

    protected fun setActionBarSubtitle(subtitle: CharSequence?) {
        supportActionBar?.subtitle = subtitle
    }

    protected fun setActionBarSubtitle(resId: Int) = setActionBarSubtitle(getString(resId))

    fun setupToolbar(toolbar: Toolbar) {
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(displayHomeAsUpEnabled)
    }

    // ---------------- 加载弹窗 ----------------

    fun showLoadingDialog(titleRes: Int) {
        if (isFinishingOrDestroyed()) return
        if (loadingDialog == null) {
            loadingDialog = MaterialAlertDialogBuilder(this)
                .setCancelable(false)
                .create()
        }
        loadingDialog?.setMessage(getString(titleRes))
        loadingDialog?.show()
    }

    fun updateLoadingDialog(title: CharSequence?) {
        loadingDialog?.setMessage(title)
    }

    fun dismissLoadingDialog() {
        loadingDialog?.dismiss()
        loadingDialog = null
    }

    fun isLoadingShowing(): Boolean = loadingDialog?.isShowing == true

    // ---------------- Fragment 工具 ----------------

    fun addFragment(containerId: Int, fragment: Fragment, tag: String?) {
        supportFragmentManager.beginTransaction().add(containerId, fragment, tag).commitAllowingStateLoss()
    }

    fun replaceFragment(containerId: Int, fragment: Fragment, tag: String?) {
        supportFragmentManager.beginTransaction().replace(containerId, fragment, tag).commitAllowingStateLoss()
    }

    fun removeFragment(fragment: Fragment?) {
        fragment ?: return
        supportFragmentManager.beginTransaction().remove(fragment).commitAllowingStateLoss()
    }

    protected fun startActivitySafe(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.w("BaseActivity", "startActivitySafe failed: $intent", e)
        }
    }
}