package dev.shoreninth.rine.setting

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.databinding.SettingCreateActivityBinding
import dev.shoreninth.rine.extra.HelpActivity
import dev.shoreninth.rine.extra.RemarkSettingActivity

/**
 * 偏好设置（原版 com.cxincx.xxjz.setting.DetailCreateSettingActivity，布局 setting_create_activity.xml）。
 *
 * 原版 initView 的条目与弹窗：
 * - 初始选中类型（支出/收入/转账/借贷）、常用类别数量（8/12/16）、按键大小（默认/大）；
 * - 图片质量（弹窗用 image_quality_selector 长文案，行内值用 image_quality 短文案）；
 * - 备注设置页、底部操作项设置页、再记重置项（7 项多选）；
 * - 记忆 / 键盘 / 定位开关；定位打开时申请权限。
 */
class DetailSettingActivity : XxSettingActivity() {

    private lateinit var binding: SettingCreateActivityBinding
    private val settings by lazy { Settings.get(this) }
    private var changed = false
    private var fromDetailCreate = false

    override fun initContentView() {
        binding = SettingCreateActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.setting_create_title2)
        fromDetailCreate = intent.getBooleanExtra(EXTRA_FROM_DETAIL_CREATE, false)

        setupCreateSection()
        setupMemorySection()
        setupImageSection()
        setupKeyboardSection()
        setupLocationSection()
    }


    // ---------------- 记账 ----------------

    private fun setupCreateSection() {
        // 原版 strArr = {支出, 收入, 转账, 借贷}
        val tabNames = arrayOf(
            getString(R.string.speeding),
            getString(R.string.income),
            getString(R.string.transfer),
            getString(R.string.borrow)
        )
        binding.layoutDefaultTab.setText(tabNames[settings.defaultTab.coerceIn(0, tabNames.size - 1)])
        binding.layoutDefaultTab.setOnClickListener {
            // 原版 d0 case 1 -> dialog.d.l：无标题条目列表
            SettingNav.list(this, null, tabNames) { which ->
                settings.defaultTab = which
                binding.layoutDefaultTab.setText(tabNames[which])
                changed = true
            }
        }

        val countNames = arrayOf("8", "12", "16")
        binding.layoutTypeCount.setText(settings.typeCount.toString())
        binding.layoutTypeCount.setOnClickListener {
            // 原版 d0 case 2 -> dialog.d.l：无标题条目列表
            SettingNav.list(this, null, countNames) { which ->
                settings.typeCount = countNames[which].toInt()
                binding.layoutTypeCount.setText(countNames[which])
                changed = true
            }
        }

        // 原版 tvRemark -> DetailRemarkSettingActivity
        binding.tvRemark.setOnClickListener {
            startActivity(Intent(this, RemarkSettingActivity::class.java))
        }
        // 原版 layoutDetailAction -> DetailActionSettingActivity
        binding.layoutDetailAction.setOnClickListener {
            changed = true
            SettingNav.open(this, "dev.shoreninth.rine.manage.DetailActionConfigActivity")
        }
        // 原版 layoutRestart：7 项多选，关闭即保存
        binding.layoutRestart.setOnClickListener { showRestartDialog() }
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

    // ---------------- 记忆 / 图片 ----------------

    private fun setupMemorySection() {
        binding.layoutChangeAccount.setCheckedWithoutAnim(settings.changeAccountByType)
        binding.layoutChangeAccount.setOnCheckedChangeListener { _, checked ->
            settings.changeAccountByType = checked
            changed = true
        }

        binding.layoutChangeMember.setCheckedWithoutAnim(settings.changeMemberByType)
        binding.layoutChangeMember.setOnCheckedChangeListener { _, checked ->
            settings.changeMemberByType = checked
            changed = true
        }

        binding.layoutCopy.setCheckedWithoutAnim(settings.copySaveTime)
        binding.layoutCopy.setOnCheckedChangeListener { _, checked ->
            settings.copySaveTime = checked
            changed = true
        }

        binding.layoutTag.setCheckedWithoutAnim(settings.tagMulti)
        binding.layoutTag.setOnCheckedChangeListener { _, checked ->
            settings.tagMulti = checked
            changed = true
        }
    }

    private fun setupImageSection() {
        updateImageQualityText()
        binding.layoutImageQuality.setOnClickListener {
            // 原版 d.l(image_quality_selector)：弹窗用长文案，行内用短文案
            val selector = resources.getStringArray(R.array.image_quality_selector)
            SettingNav.list(this, null, selector) { which ->
                settings.imageQuality = which
                updateImageQualityText()
                changed = true
            }
        }

        // 原版 layoutImageDelete：从相册添加图片后自动删除原图（AppConfig image_auto_delete）
        binding.layoutImageDelete.setCheckedWithoutAnim(settings.imageAutoDelete)
        binding.layoutImageDelete.setOnCheckedChangeListener { _, checked ->
            settings.imageAutoDelete = checked
            changed = true
        }
    }

    private fun updateImageQualityText() {
        val shortNames = resources.getStringArray(R.array.image_quality)
        binding.layoutImageQuality.setText(
            shortNames[settings.imageQuality.coerceIn(0, shortNames.size - 1)]
        )
    }

    // ---------------- 键盘 ----------------

    private fun setupKeyboardSection() {
        // 键盘控件（widget/keyboard/KeyboardWidget）读的是 Settings.flag("keyboard_*")，
        // 这里两个存储都写：Settings 属性给设置页/其它页面读，flag 给键盘控件读，改完立刻生效。
        settings.setFlag(FLAG_HAPTIC, settings.keyboardHaptic)
        settings.setFlag(FLAG_SHOW_CALCULATOR, settings.showCalculator)
        settings.setFlag(FLAG_REVERSE, settings.keyboardDesc)
        settings.setFlag(FLAG_LARGE, settings.keyboardLarge)

        binding.switchHaptic.setCheckedWithoutAnim(settings.keyboardHaptic)
        binding.switchHaptic.setOnCheckedChangeListener { _, checked ->
            settings.keyboardHaptic = checked
            settings.setFlag(FLAG_HAPTIC, checked)
            changed = true
        }

        binding.switchShowCalculate.setCheckedWithoutAnim(settings.showCalculator)
        binding.switchShowCalculate.setOnCheckedChangeListener { _, checked ->
            settings.showCalculator = checked
            settings.setFlag(FLAG_SHOW_CALCULATOR, checked)
            changed = true
        }

        binding.switchKeyboardDesc.setCheckedWithoutAnim(settings.keyboardDesc)
        binding.switchKeyboardDesc.setOnCheckedChangeListener { _, checked ->
            settings.keyboardDesc = checked
            settings.setFlag(FLAG_REVERSE, checked)
            changed = true
        }

        val sizeNames = resources.getStringArray(R.array.setting_keyboard_large)
        binding.tvKeyboardSize.setText(sizeNames[if (settings.keyboardLarge) 1 else 0])
        binding.tvKeyboardSize.setOnClickListener { view ->
            // 原版 d0 case 0 -> dialog.d.q：PopupMenu 贴在行上，不是对话框
            SettingNav.popup(view, sizeNames, 5) { which ->
                val large = which == 1
                settings.keyboardLarge = large
                settings.setFlag(FLAG_LARGE, large)
                binding.tvKeyboardSize.setText(sizeNames[which])
                changed = true
            }
        }
    }

    // ---------------- 定位 ----------------

    private fun setupLocationSection() {
        binding.layoutLocation.setCheckedWithoutAnim(settings.saveLocation)
        binding.layoutLocation.setOnCheckedChangeListener { _, checked ->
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
                settings.saveLocation = true
            } else {
                settings.saveLocation = checked
            }
            changed = true
        }
        // 原版 e0 case 2：提示图标打开帮助页 support/common/17.html
        binding.layoutLocation.getTipView()?.setOnClickListener {
            HelpActivity.start(this, LOCATION_HELP_URL)
        }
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
            binding.layoutLocation.setCheckedWithoutAnim(false)
            SettingNav.toast(this, getString(R.string.setting_location_fail))
        }
    }

    override fun onBackPressedCompat(): Boolean {
        if (fromDetailCreate && changed) {
            SettingNav.toast(this, "设置已更改，请退出界面重新进入")
        }
        return false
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
