package dev.shoreninth.rine.setting

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.material.color.DynamicColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.widget.WidgetConfig
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SmallTitle
import dev.shoreninth.rine.ui.SwitchPreference

/**
 * 主题与显示（原版 com.cxincx.xxjz.setting.SettingThemeActivity，布局 setting_theme_activity.xml）。
 *
 * 行项目与点击行为照搬原版 initView：动态主题 / 深色模式 / 收支配色 / 金额字体 / 字体大小 /
 * 自定义首页 / 主页导航顺序 / 主页底部导航栏 / 明细列表样式 / 隐藏系统明细 / 记账时间 /
 * 日期简写 / 类别圆形图标 / 账户圆形图标 / 功能开关。
 *
 * 深色模式、收支配色、金额字体、主页导航顺序都是原版那种「无单选圆点的条目列表」，
 * 点一下立即生效（原版由 EventBus 通知其他页面 recreate，这里用 recreate/onStart 同步）。
 */
class ThemeSettingActivity : LedgerPage() {

    private val settings by lazy { Settings.get(this) }

    private var dynamicTheme by mutableStateOf(false)
    private var dynamicSupported by mutableStateOf(false)
    private var darkIndex by mutableStateOf(0)
    private var amountRed by mutableStateOf(true)
    private var fontSystem by mutableStateOf(false)
    private var fontScaleLabel by mutableStateOf("")
    private var barStyleIndex by mutableStateOf(0)
    private var showBar by mutableStateOf(false)
    private var hideSystemType by mutableStateOf(false)
    private var showTime by mutableStateOf(false)
    private var shortDate by mutableStateOf(false)
    private var roundType by mutableStateOf(false)
    private var roundAccount by mutableStateOf(false)

    override fun onStart() {
        super.onStart()
        pushWidgetConfig()
        sync()
    }

    @Composable
    override fun Content() {
        val colors = MaterialTheme.colorScheme
        val darkNames = resources.getStringArray(R.array.setting_theme_dark)
        val barNames = resources.getStringArray(R.array.setting_bottom_bar)
        Page(getString(R.string.setting_display)) {
            item {
                SmallTitle("主题外观")
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    // 动态主题：仅 Android 12+ 且系统支持动态取色时可用（原版 f6.d.a() 同一判断）
                    SwitchPreference(
                        checked = dynamicTheme,
                        onCheckedChange = { checked ->
                            dynamicTheme = checked
                            settings.dynamicTheme = checked
                            recreate()
                        },
                        title = "动态主题",
                        summary = if (dynamicSupported) "跟随系统主题自动切换应用配色"
                        else "当前系统不支持动态主题",
                        enabled = dynamicSupported
                    )
                    ArrowPreference(
                        title = getString(R.string.setting_theme_dark),
                        endActions = {
                            Text(darkNames[darkIndex.coerceIn(0, darkNames.size - 1)],
                                Modifier.padding(end = 6.dp),
                                color = colors.onSurfaceVariant, fontSize = 14.sp)
                        },
                        onClick = {
                            SettingNav.listArray(this@ThemeSettingActivity, R.array.setting_theme_dark) { which ->
                                if (which != settings.themeMode) {
                                    darkIndex = which
                                    settings.themeMode = which
                                    settings.applyNightMode()
                                }
                            }
                        }
                    )
                    ArrowPreference(
                        title = getString(R.string.setting_theme_title_color),
                        endActions = {
                            Text(
                                if (amountRed) getString(R.string.setting_theme_color_speeding_red)
                                else getString(R.string.setting_theme_color_speeding_green),
                                Modifier.padding(end = 6.dp),
                                color = colors.onSurfaceVariant, fontSize = 14.sp
                            )
                        },
                        onClick = {
                            // 原版 d.k：无标题直接列出两张收支配色
                            SettingNav.listArray(this@ThemeSettingActivity, R.array.setting_amount_color) { which ->
                                amountRed = which == 0
                                settings.amountColorRed = which == 0
                                WidgetConfig.expenseRed = which == 0
                            }
                        }
                    )
                    ArrowPreference(
                        title = "金额字体",
                        endActions = {
                            Text(
                                if (fontSystem) getString(R.string.setting_theme_dark_system)
                                else getString(R.string.setting_theme_font),
                                Modifier.padding(end = 6.dp),
                                color = colors.onSurfaceVariant, fontSize = 14.sp
                            )
                        },
                        onClick = {
                            // 原版 d.k：无标题列出 setting_font（0 内置 / 1 跟随系统）
                            SettingNav.listArray(this@ThemeSettingActivity, R.array.setting_font) { which ->
                                fontSystem = which == 1
                                settings.fontFollowSystem = which == 1
                                WidgetConfig.useSystemFont = which == 1
                                recreate()
                            }
                        }
                    )
                    ArrowPreference(
                        title = getString(R.string.setting_font_scale),
                        endActions = {
                            Text(fontScaleLabel, Modifier.padding(end = 6.dp),
                                color = colors.onSurfaceVariant, fontSize = 14.sp)
                        },
                        onClick = { startActivity(Intent(this@ThemeSettingActivity, FontScaleActivity::class.java)) }
                    )
                }
            }
            item {
                SmallTitle("首页导航")
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    // 原版 tvHome -> HomeDataSettingActivity
                    ArrowPreference(
                        title = getString(R.string.setting_home_data),
                        onClick = { startActivity(Intent(this@ThemeSettingActivity, HomeSettingActivity::class.java)) }
                    )
                    ArrowPreference(
                        title = getString(R.string.setting_feature_bar_style),
                        endActions = {
                            Text(barNames[barStyleIndex.coerceIn(0, barNames.size - 1)],
                                Modifier.padding(end = 6.dp),
                                color = colors.onSurfaceVariant, fontSize = 14.sp)
                        },
                        onClick = {
                            SettingNav.listRes(
                                this@ThemeSettingActivity,
                                R.string.setting_feature_bar_style,
                                barNames,
                                cancelable = false
                            ) { which ->
                                if (which != settings.bottomBarStyle) {
                                    barStyleIndex = which
                                    settings.bottomBarStyle = which
                                }
                            }
                        }
                    )
                    // 原版 switchBar 勾选 = 显示底部导航栏（AppConfig hide_home_bottom_tab 取反）
                    SwitchPreference(
                        checked = showBar,
                        onCheckedChange = { checked ->
                            showBar = checked
                            settings.showBottomBar = checked
                        },
                        title = getString(R.string.setting_feature_bar)
                    )
                }
            }
            item {
                SmallTitle("数据展示")
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    // 原版 tvDetailStyle -> DetailStyleSettingActivity
                    ArrowPreference(
                        title = getString(R.string.setting_detail_style),
                        summary = "设置明细列表的数据显示样式",
                        onClick = { startActivity(Intent(this@ThemeSettingActivity, DetailStyleActivity::class.java)) }
                    )
                    SwitchPreference(
                        checked = hideSystemType,
                        onCheckedChange = { checked ->
                            hideSystemType = checked
                            settings.hideSystemType = checked
                        },
                        title = getString(R.string.setting_feature_system_type),
                        summary = getString(R.string.setting_feature_system_type_sub)
                    )
                    // 记账时间：勾选 = 显示具体时间
                    SwitchPreference(
                        checked = showTime,
                        onCheckedChange = { checked ->
                            showTime = checked
                            settings.showTime = checked
                        },
                        title = getString(R.string.setting_feature_time),
                        summary = getString(R.string.setting_feature_time_sub)
                    )
                    SwitchPreference(
                        checked = shortDate,
                        onCheckedChange = { checked ->
                            shortDate = checked
                            settings.shortDateFormat = checked
                        },
                        title = getString(R.string.setting_feature_date_format),
                        summary = getString(R.string.setting_feature_date_format_sub)
                    )
                }
            }
            item {
                SmallTitle("图标展示")
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    SwitchPreference(
                        checked = roundType,
                        onCheckedChange = { checked ->
                            roundType = checked
                            settings.roundCategoryIcon = checked
                        },
                        title = getString(R.string.setting_feature_icon_round),
                        summary = getString(R.string.setting_feature_icon_round_sub)
                    )
                    SwitchPreference(
                        checked = roundAccount,
                        onCheckedChange = { checked ->
                            roundAccount = checked
                            settings.roundAccountIcon = checked
                        },
                        title = getString(R.string.setting_feature_icon_round2),
                        summary = getString(R.string.setting_feature_icon_round_sub2)
                    )
                }
            }
            item {
                SmallTitle("功能展示")
                LedgerCard(Modifier.padding(horizontal = 12.dp)) {
                    // 原版 tvFeature -> FeatureSettingActivity
                    ArrowPreference(
                        title = getString(R.string.setting_feature),
                        summary = "自定义开启与移除功能模块",
                        onClick = { startActivity(Intent(this@ThemeSettingActivity, FeatureSettingActivity::class.java)) }
                    )
                }
            }
        }
    }

    /** 控件层（AmountTextView / BudgetProgressBar）读的是 WidgetConfig，进页面时按设置回填一次。 */
    private fun pushWidgetConfig() {
        WidgetConfig.useSystemFont = settings.fontFollowSystem
        WidgetConfig.expenseRed = settings.amountColorRed
    }

    /** 按当前设置同步全部开关与文案（onStart / recreate 后调用）。 */
    private fun sync() {
        dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            DynamicColors.isDynamicColorAvailable()
        dynamicTheme = settings.dynamicTheme && dynamicSupported
        darkIndex = settings.themeMode.coerceIn(0, resources.getStringArray(R.array.setting_theme_dark).size - 1)
        amountRed = settings.amountColorRed
        fontSystem = settings.fontFollowSystem
        fontScaleLabel = SettingOptions.fontScaleName(settings.fontScale)
        barStyleIndex = settings.bottomBarStyle.coerceIn(0, resources.getStringArray(R.array.setting_bottom_bar).size - 1)
        showBar = settings.showBottomBar
        hideSystemType = settings.hideSystemType
        showTime = settings.showTime
        shortDate = settings.shortDateFormat
        roundType = settings.roundCategoryIcon
        roundAccount = settings.roundAccountIcon
    }
}
