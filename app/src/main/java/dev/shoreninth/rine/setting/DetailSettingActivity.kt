package dev.shoreninth.rine.setting

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.extra.HelpActivity
import dev.shoreninth.rine.extra.RemarkSettingActivity
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SmallTitle
import dev.shoreninth.rine.ui.SwitchPreference
import dev.shoreninth.rine.ui.WindowDropdownPreference

/**
 * 偏好设置（原版 com.cxincx.xxjz.setting.DetailCreateSettingActivity，布局 setting_create_activity.xml）。
 *
 * 原版 initView 的条目与弹窗：
 * - 初始选中类型（支出/收入/转账/借贷）、常用类别数量（8/12/16）、按键大小（默认/大）；
 * - 图片质量（弹窗用 image_quality_selector 长文案，行内值用 image_quality 短文案）；
 * - 备注设置页、底部操作项设置页、再记重置项（7 项多选）；
 * - 记忆 / 键盘 / 定位开关；定位打开时申请权限。
 */
class DetailSettingActivity : LedgerPage() {

    private val settings by lazy { Settings.get(this) }
    private var changed = false
    private var fromDetailCreate = false

    // 开关/选项的 Compose 状态
    private var defaultTabIndex by mutableStateOf(0)
    private var typeCount by mutableStateOf(8)
    private var imageQuality by mutableStateOf(0)
    private var copySaveTime by mutableStateOf(false)
    private var tagMulti by mutableStateOf(false)
    private var imageAutoDelete by mutableStateOf(false)
    private var changeAccount by mutableStateOf(false)
    private var changeMember by mutableStateOf(false)
    private var keyboardHaptic by mutableStateOf(false)
    private var keyboardCalculator by mutableStateOf(false)
    private var keyboardDesc by mutableStateOf(false)
    private var keyboardLarge by mutableStateOf(false)
    private var saveLocation by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fromDetailCreate = intent.getBooleanExtra(EXTRA_FROM_DETAIL_CREATE, false)
        // 原版 onBackPressedCompat：从记一笔进入且改过设置时提示
        if (fromDetailCreate) {
            onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (changed) {
                        SettingNav.toast(this@DetailSettingActivity, "设置已更改，请退出界面重新进入")
                    }
                    finish()
                }
            })
        }
    }

    override fun onStart() {
        super.onStart()
        sync()
        // 键盘控件（widget/keyboard/KeyboardWidget）读的是 Settings.flag("keyboard_*")，
        // 这里两个存储都写：Settings 属性给设置页/其它页面读，flag 给键盘控件读，改完立刻生效。
        settings.setFlag(FLAG_HAPTIC, settings.keyboardHaptic)
        settings.setFlag(FLAG_SHOW_CALCULATOR, settings.showCalculator)
        settings.setFlag(FLAG_REVERSE, settings.keyboardDesc)
        settings.setFlag(FLAG_LARGE, settings.keyboardLarge)
    }

    @Composable
    override fun Content() {
        val tabNames = arrayOf(
            getString(R.string.speeding),
            getString(R.string.income),
            getString(R.string.transfer),
            getString(R.string.borrow)
        )
        val countNames = arrayOf("8", "12", "16")
        val qualityShort = resources.getStringArray(R.array.image_quality)
        val qualitySelector = resources.getStringArray(R.array.image_quality_selector)
        val keyboardSizeNames = resources.getStringArray(R.array.setting_keyboard_large)

        Page(getString(R.string.setting_create_title2)) {
            item {
                SmallTitle("记账")
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    ArrowPreference(
                        title = getString(R.string.setting_feature_default_tab),
                        endActions = {
                            ValueText(tabNames[defaultTabIndex.coerceIn(0, tabNames.size - 1)])
                        },
                        onClick = {
                            // 原版 d0 case 1 -> dialog.d.l：无标题条目列表
                            SettingNav.list(this@DetailSettingActivity, null, tabNames) { which ->
                                defaultTabIndex = which
                                settings.defaultTab = which
                                changed = true
                            }
                        }
                    )
                    ArrowPreference(
                        title = getString(R.string.setting_feature_type_count),
                        endActions = { ValueText(typeCount.toString()) },
                        onClick = {
                            // 原版 d0 case 2 -> dialog.d.l：无标题条目列表
                            SettingNav.list(this@DetailSettingActivity, null, countNames) { which ->
                                typeCount = countNames[which].toInt()
                                settings.typeCount = typeCount
                                changed = true
                            }
                        }
                    )
                    // 原版 tvRemark -> DetailRemarkSettingActivity
                    ArrowPreference(
                        title = "备注设置",
                        summary = "历史备注、常用备注设置",
                        onClick = { startActivity(Intent(this@DetailSettingActivity, RemarkSettingActivity::class.java)) }
                    )
                    // 原版 layoutDetailAction -> DetailActionSettingActivity
                    ArrowPreference(
                        title = getString(R.string.detail_action_title),
                        summary = getString(R.string.detail_action_title_sub),
                        onClick = {
                            changed = true
                            SettingNav.open(this@DetailSettingActivity,
                                "dev.shoreninth.rine.manage.DetailActionConfigActivity")
                        }
                    )
                    // 原版 layoutRestart：7 项多选，关闭即保存
                    ArrowPreference(
                        title = getString(R.string.setting_create_restart),
                        summary = getString(R.string.setting_create_restart_sub),
                        onClick = { showRestartDialog() }
                    )
                    SwitchPreference(
                        checked = copySaveTime,
                        onCheckedChange = { checked ->
                            copySaveTime = checked
                            settings.copySaveTime = checked
                            changed = true
                        },
                        title = "复制保留时间",
                        summary = "「复制」明细时，日期与时间保持不变"
                    )
                    SwitchPreference(
                        checked = tagMulti,
                        onCheckedChange = { checked ->
                            tagMulti = checked
                            settings.tagMulti = checked
                            changed = true
                        },
                        title = getString(R.string.setting_tag_multi),
                        summary = getString(R.string.setting_tag_multi_sub)
                    )
                }
            }
            item {
                SmallTitle("图片")
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    ArrowPreference(
                        title = getString(R.string.setting_create_image_quality),
                        endActions = { ValueText(qualityShort[imageQuality.coerceIn(0, qualityShort.size - 1)]) },
                        onClick = {
                            // 原版 d.l(image_quality_selector)：弹窗用长文案，行内用短文案
                            SettingNav.list(this@DetailSettingActivity, null, qualitySelector) { which ->
                                imageQuality = which
                                settings.imageQuality = which
                                changed = true
                            }
                        }
                    )
                    // 原版 layoutImageDelete：从相册添加图片后自动删除原图（AppConfig image_auto_delete）
                    SwitchPreference(
                        checked = imageAutoDelete,
                        onCheckedChange = { checked ->
                            imageAutoDelete = checked
                            settings.imageAutoDelete = checked
                            changed = true
                        },
                        title = "自动删除相册图片",
                        summary = "从相册添加账单图片后，自动删除相册原图"
                    )
                }
            }
            item {
                SmallTitle("记忆")
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    SwitchPreference(
                        checked = changeAccount,
                        onCheckedChange = { checked ->
                            changeAccount = checked
                            settings.changeAccountByType = checked
                            changed = true
                        },
                        title = "自动记忆账户",
                        summary = "新建明细选择类别后，自动切换上次使用的账户"
                    )
                    SwitchPreference(
                        checked = changeMember,
                        onCheckedChange = { checked ->
                            changeMember = checked
                            settings.changeMemberByType = checked
                            changed = true
                        },
                        title = "自动记忆角色",
                        summary = "新建明细选择类别后，自动切换上次使用的角色"
                    )
                }
            }
            item {
                SmallTitle(getString(R.string.setting_keyboard))
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    SwitchPreference(
                        checked = keyboardHaptic,
                        onCheckedChange = { checked ->
                            keyboardHaptic = checked
                            settings.keyboardHaptic = checked
                            settings.setFlag(FLAG_HAPTIC, checked)
                            changed = true
                        },
                        title = getString(R.string.setting_select_haptic)
                    )
                    SwitchPreference(
                        checked = keyboardCalculator,
                        onCheckedChange = { checked ->
                            keyboardCalculator = checked
                            settings.showCalculator = checked
                            settings.setFlag(FLAG_SHOW_CALCULATOR, checked)
                            changed = true
                        },
                        title = "默认显示+-×÷按钮"
                    )
                    SwitchPreference(
                        checked = keyboardDesc,
                        onCheckedChange = { checked ->
                            keyboardDesc = checked
                            settings.keyboardDesc = checked
                            settings.setFlag(FLAG_REVERSE, checked)
                            changed = true
                        },
                        title = getString(R.string.setting_keyboard_desc)
                    )
                    // 原版 d0 case 0 -> dialog.d.q：PopupMenu 贴在行上，这里用下拉菜单承载同一交互
                    WindowDropdownPreference(
                        items = keyboardSizeNames.toList(),
                        selectedIndex = if (keyboardLarge) 1 else 0,
                        title = getString(R.string.setting_keyboard_large),
                        onSelectedIndexChange = { which ->
                            val large = which == 1
                            keyboardLarge = large
                            settings.keyboardLarge = large
                            settings.setFlag(FLAG_LARGE, large)
                            changed = true
                        }
                    )
                }
            }
            item {
                SmallTitle("定位")
                LedgerCard(Modifier.padding(horizontal = 12.dp)) {
                    SwitchPreference(
                        checked = saveLocation,
                        onCheckedChange = { checked -> onSaveLocationChange(checked) },
                        title = getString(R.string.setting_location),
                        // 原版 e0 case 2：提示图标打开帮助页 support/common/17.html
                        endActions = {
                            IconButton(onClick = {
                                HelpActivity.start(this@DetailSettingActivity, LOCATION_HELP_URL)
                            }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_ui_help),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    @Composable
    private fun ValueText(text: String) {
        Text(
            text,
            Modifier.padding(end = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp
        )
    }

    /** 再记重置项（原版 setMultiChoiceItems + 「关闭」按钮，勾选即落库）。 */
    private fun showRestartDialog() {
        val items = resources.getStringArray(R.array.restart_config)
        val checked = SettingExtras.restartConfig(this)
        SettingNav.multiChoice(
            this,
            getString(R.string.setting_create_restart_title),
            items,
            checked
        ) { index, value ->
            SettingExtras.setRestartConfig(this, index, value)
        }
    }

    private fun onSaveLocationChange(checked: Boolean) {
        if (checked && !hasLocationPermission()) {
            // 原版 requestLocation()：未授权时先弹权限说明
            SettingNav.confirm(
                this,
                getString(R.string.permission_tip_title),
                getString(R.string.setting_location_permission_tip),
                positiveRes = R.string.tip_confirm
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ),
                    REQ_LOCATION
                )
            }
            saveLocation = true
            settings.saveLocation = true
        } else {
            saveLocation = checked
            settings.saveLocation = checked
        }
        changed = true
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_LOCATION) return
        val granted = grantResults.isNotEmpty() && grantResults.any { it == PackageManager.PERMISSION_GRANTED }
        if (!granted) {
            settings.saveLocation = false
            saveLocation = false
            SettingNav.toast(this, getString(R.string.setting_location_fail))
        }
    }

    /** 按当前设置同步全部开关状态（onStart / recreate 后调用）。 */
    private fun sync() {
        defaultTabIndex = settings.defaultTab.coerceIn(0, 3)
        typeCount = settings.typeCount
        imageQuality = settings.imageQuality.coerceIn(0, resources.getStringArray(R.array.image_quality).size - 1)
        copySaveTime = settings.copySaveTime
        tagMulti = settings.tagMulti
        imageAutoDelete = settings.imageAutoDelete
        changeAccount = settings.changeAccountByType
        changeMember = settings.changeMemberByType
        keyboardHaptic = settings.keyboardHaptic
        keyboardCalculator = settings.showCalculator
        keyboardDesc = settings.keyboardDesc
        keyboardLarge = settings.keyboardLarge
        saveLocation = settings.saveLocation
    }

    companion object {
        const val EXTRA_FROM_DETAIL_CREATE = "init"
        private const val REQ_LOCATION = 1003

        /** 原版 DetailCreateSettingActivity 的定位权限帮助页。 */
        private const val LOCATION_HELP_URL = "file:///android_asset/support/common/17.html"

        // KeyboardWidget 读取的 flag key（Settings.flag/setFlag 会自动加 "flag_" 前缀）
        private const val FLAG_HAPTIC = "keyboard_haptic"
        private const val FLAG_SHOW_CALCULATOR = "keyboard_show_calculator"
        private const val FLAG_REVERSE = "keyboard_reverse"
        private const val FLAG_LARGE = "keyboard_large"
    }
}
