package dev.shoreninth.rine.setting

import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.google.android.material.color.DynamicColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.core.widget.WidgetConfig
import dev.shoreninth.rine.databinding.SettingThemeActivityBinding

/**
 * 主题与显示（原版 com.cxincx.xxjz.setting.SettingThemeActivity，布局 setting_theme_activity.xml）。
 *
 * 行项目与点击行为照搬原版 initView：动态主题 / 深色模式 / 收支配色 / 金额字体 / 字体大小 /
 * 自定义首页 / 主页导航顺序 / 主页底部导航栏 / 明细列表样式 / 隐藏系统明细 / 记账时间 /
 * 日期简写 / 类别圆形图标 / 账户圆形图标 / 功能开关。
 *
 * 深色模式、收支配色、金额字体、主页导航顺序都是原版那种「无单选圆点的条目列表」，
 * 点一下立即生效（原版由 EventBus 通知其他页面 recreate，这里用 recreate/onResume 同步）。
 */
class ThemeSettingActivity : XxSettingActivity() {

    private lateinit var binding: SettingThemeActivityBinding
    private val settings by lazy { Settings.get(this) }

    override fun initContentView() {
        binding = SettingThemeActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.setting_display)
        pushWidgetConfig()
        setupThemeSection()
        setupNavigationSection()
        setupDisplaySection()
        setupIconSection()
    }

    /** 控件层（AmountTextView / BudgetProgressBar）读的是 WidgetConfig，进页面时按设置回填一次。 */
    private fun pushWidgetConfig() {
        WidgetConfig.useSystemFont = settings.fontFollowSystem
        WidgetConfig.expenseRed = settings.amountColorRed
    }

    override fun onResume() {
        super.onResume()
        // 字体大小页返回后同步文案（原版靠 EventBus recreate）
        if (::binding.isInitialized) updateFontScaleText()
    }

    // ---------------- 主题外观 ----------------

    private fun setupThemeSection() {
        // 动态主题：仅 Android 12+ 且系统支持动态取色时可用（原版 f6.d.a() 同一判断）
        val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            DynamicColors.isDynamicColorAvailable()
        if (dynamicSupported) {
            binding.ckbTheme.setCheckedWithoutAnim(settings.dynamicTheme)
            binding.ckbTheme.setOnCheckedChangeListener { _, checked ->
                settings.dynamicTheme = checked
                recreate()
            }
            // 原版：ckbTheme.setBackground(null)
            binding.ckbTheme.background = null
        } else {
            binding.ckbTheme.setCheckedWithoutAnim(false)
            binding.ckbTheme.setSubTitle("当前系统不支持动态主题")
            binding.ckbTheme.isEnabled = false
        }

        updateDarkText()
        binding.tvDark.setOnClickListener {
            SettingNav.listArray(this, R.array.setting_theme_dark) { which ->
                if (which == settings.themeMode) return@listArray
                settings.themeMode = which
                updateDarkText()
                settings.applyNightMode()
            }
        }

        updateAmountColorText()
        binding.tvAmountColor.setOnClickListener {
            // 原版 d.k：无标题直接列出两张收支配色
            SettingNav.listArray(this, R.array.setting_amount_color) { which ->
                settings.amountColorRed = which == 0
                WidgetConfig.expenseRed = which == 0
                updateAmountColorText()
            }
        }

        updateFontText()
        binding.tvFont.setOnClickListener {
            // 原版 d.k：无标题列出 setting_font（0 内置 / 1 跟随系统）
            SettingNav.listArray(this, R.array.setting_font) { which ->
                settings.fontFollowSystem = which == 1
                WidgetConfig.useSystemFont = which == 1
                updateFontText()
                recreate()
            }
        }

        updateFontScaleText()
        binding.tvFontScale.setOnClickListener {
            startActivity(Intent(this, FontScaleActivity::class.java))
        }
    }

    private fun updateDarkText() {
        val names = resources.getStringArray(R.array.setting_theme_dark)
        binding.tvDark.setText(names[settings.themeMode.coerceIn(0, names.size - 1)])
    }

    private fun updateAmountColorText() {
        binding.tvAmountColor.setText(
            if (settings.amountColorRed) R.string.setting_theme_color_speeding_red
            else R.string.setting_theme_color_speeding_green
        )
    }

    private fun updateFontText() {
        binding.tvFont.setText(
            if (settings.fontFollowSystem) R.string.setting_theme_dark_system
            else R.string.setting_theme_font
        )
    }

    private fun updateFontScaleText() {
        binding.tvFontScale.setText(SettingOptions.fontScaleName(settings.fontScale))
    }

    // ---------------- 首页导航 ----------------

    private fun setupNavigationSection() {
        // 原版 tvHome -> HomeDataSettingActivity
        binding.tvHome.setOnClickListener {
            startActivity(Intent(this, HomeSettingActivity::class.java))
        }

        updateBarStyleText()
        binding.tvBarStyle.setOnClickListener {
            val names = resources.getStringArray(R.array.setting_bottom_bar)
            SettingNav.listRes(
                this,
                R.string.setting_feature_bar_style,
                names,
                cancelable = false
            ) { which ->
                if (which != settings.bottomBarStyle) {
                    settings.bottomBarStyle = which
                    updateBarStyleText()
                }
            }
        }

        // 原版 switchBar 勾选 = 显示底部导航栏（AppConfig hide_home_bottom_tab 取反）
        binding.switchBar.setCheckedWithoutAnim(settings.showBottomBar)
        binding.switchBar.setOnCheckedChangeListener { _, checked ->
            settings.showBottomBar = checked
        }
    }

    private fun updateBarStyleText() {
        val names = resources.getStringArray(R.array.setting_bottom_bar)
        binding.tvBarStyle.setText(names[settings.bottomBarStyle.coerceIn(0, names.size - 1)])
    }

    // ---------------- 数据展示 ----------------

    private fun setupDisplaySection() {
        // 原版 tvDetailStyle -> DetailStyleSettingActivity
        binding.tvDetailStyle.setOnClickListener {
            startActivity(Intent(this, DetailStyleActivity::class.java))
        }

        binding.switchSystemType.setCheckedWithoutAnim(settings.hideSystemType)
        binding.switchSystemType.setOnCheckedChangeListener { _, checked ->
            settings.hideSystemType = checked
        }

        // 记账时间：勾选 = 显示具体时间
        binding.switchTime.setCheckedWithoutAnim(settings.showTime)
        binding.switchTime.setOnCheckedChangeListener { _, checked ->
            settings.showTime = checked
        }

        binding.switchDateFormat.setCheckedWithoutAnim(settings.shortDateFormat)
        binding.switchDateFormat.setOnCheckedChangeListener { _, checked ->
            settings.shortDateFormat = checked
        }
    }

    // ---------------- 图标 / 功能 ----------------

    private fun setupIconSection() {
        binding.ckbRoundType.setCheckedWithoutAnim(settings.roundCategoryIcon)
        binding.ckbRoundType.setOnCheckedChangeListener { _, checked ->
            settings.roundCategoryIcon = checked
        }

        binding.ckbRoundAccount.setCheckedWithoutAnim(settings.roundAccountIcon)
        binding.ckbRoundAccount.setOnCheckedChangeListener { _, checked ->
            settings.roundAccountIcon = checked
        }

        // 原版 tvFeature -> FeatureSettingActivity
        binding.tvFeature.setOnClickListener {
            startActivity(Intent(this, FeatureSettingActivity::class.java))
        }
    }
}
