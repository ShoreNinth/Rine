package dev.shoreninth.rine.appwidget

import dev.shoreninth.rine.ui.chooseOne
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.core.util.InsetsUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.databinding.SettingAppWidgetDataActivityBinding
import kotlinx.coroutines.launch

/**
 * 桌面小组件数据设置（原版 setting/AppWidgetDataSettingActivity，布局 setting_app_widget_data_activity.xml）。
 *
 * 配置三栏统计口径、外观（浅色/深色/跟随系统）、点击组件行为、背景不透明度、红绿配色、
 * 2x2 高度铺满、指定账本；顶部是实时预览。
 *
 * MIUI 小部件的两个设置页继承本类：
 * [MiuiWidgetDataSettingActivity]（隐藏预览与安卓组件设置）、
 * [MiuiWidgetDataSettingActivity2]（额外显示第三栏与账本提示）。
 */
open class AppWidgetDataSettingActivity : XxActivity() {

    protected lateinit var binding: SettingAppWidgetDataActivityBinding

    /** 页面上正在编辑的配置，保存时才写回 [WidgetPrefs]。 */
    protected lateinit var config: WidgetConfig

    protected var books: List<AccountBookEntity> = emptyList()

    override fun initContentView() {
        binding = SettingAppWidgetDataActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    /** 本页内容不参与 AppBar 的滚动提升（原版 getAppBarLiftTargetView 返回 null）。 */
    override fun getAppBarLiftTargetView(view: View?): View? = null

    override fun initView(savedInstanceState: Bundle?) {
        config = WidgetPrefs.load(this)
        toolbar.title = getString(R.string.setting_app_widget_title)
        // 原版 onCreateOptionsMenu：common_action_menu_info_circle，问号打开 support/common/widget.html
        toolbar.inflateMenu(R.menu.common_action_menu_info_circle)
        toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_info) {
                dev.shoreninth.rine.extra.HelpActivity.start(this, "file:///android_asset/support/common/widget.html")
                true
            } else {
                false
            }
        }
        bindPreview()
        bindRows()
        loadBooks()
        loadPreviewValues()
    }

    // ---------------- 预览 ----------------

    private fun bindPreview() {
        binding.seekbar.value = config.alpha.toFloat().coerceIn(0f, 100f)
        binding.seekbar.addOnChangeListener { _, value, _ ->
            binding.imgBg.alpha = value / 100f
            config.alpha = value.toInt()
        }
        binding.tvLeftTitle.text = config.a1Name
        binding.tvCenterTitle.text = config.a2Name
        binding.tvRightTitle.text = config.a3Name
        updateStyle()
    }

    /** 按配置重绘预览（背景、标题色、数值色、透明度）。 */
    private fun updateStyle() {
        val styleNames = resources.getStringArray(R.array.setting_style_widget)
        val titleColor: Int
        when (config.style) {
            WidgetStyles.DARK -> {
                binding.imgBg.setImageResource(R.drawable.bg_app_widget_dark)
                binding.tvStyle.setText(styleNames.getOrElse(1) { "" })
                titleColor = ContextCompat.getColor(this, R.color.white_70)
            }

            WidgetStyles.AUTO -> {
                binding.imgBg.setImageResource(R.drawable.bg_app_widget_auto)
                binding.tvStyle.setText(styleNames.getOrElse(2) { "" })
                titleColor = ContextCompat.getColor(this, R.color.app_widget_auto_text_sub)
            }

            else -> {
                binding.imgBg.setImageResource(R.drawable.bg_app_widget)
                binding.tvStyle.setText(styleNames.getOrElse(0) { "" })
                titleColor = ContextCompat.getColor(this, R.color.app_widget_text_secondary)
            }
        }
        binding.imgBg.alpha = config.alpha.coerceIn(0, 100) / 100f
        if (config.style == WidgetStyles.AUTO) {
            binding.ckbColor.setEnabled(false)
            val autoColor = ContextCompat.getColor(this, R.color.app_widget_auto_text)
            binding.tvLeftValue.setTextColor(autoColor)
            binding.tvCenterValue.setTextColor(autoColor)
            binding.tvRightValue.setTextColor(autoColor)
        } else {
            binding.ckbColor.setEnabled(true)
            binding.tvLeftValue.setTextColor(config.textColor(this, config.a1))
            binding.tvCenterValue.setTextColor(config.textColor(this, config.a2))
            binding.tvRightValue.setTextColor(config.textColor(this, config.a3))
        }
        binding.tvLeftTitle.setTextColor(titleColor)
        binding.tvCenterTitle.setTextColor(titleColor)
        binding.tvRightTitle.setTextColor(titleColor)
    }

    /** 用当前配置算一次真实数据填到预览里。 */
    protected fun loadPreviewValues() {
        val snapshot = config.copy()
        lifecycleScope.launch {
            val values = try {
                WidgetDataLoader.values(this@AppWidgetDataSettingActivity, snapshot)
            } catch (e: Exception) {
                WidgetValues.PLACEHOLDER
            }
            if (isFinishingOrDestroyed()) return@launch
            binding.tvLeftValue.text = values.left
            binding.tvCenterValue.text = values.center
            binding.tvRightValue.text = values.right
        }
    }

    // ---------------- 设置项 ----------------

    private fun bindRows() {
        binding.tvType1.setText(config.a1Name)
        binding.tvType2.setText(config.a2Name)
        binding.tvType3.setText(config.a3Name)
        binding.tvType1.setOnClickListener { chooseType(1) }
        binding.tvType2.setOnClickListener { chooseType(2) }
        binding.tvType3.setOnClickListener { chooseType(3) }
        binding.tvStyle.setOnClickListener { chooseStyle() }
        binding.tvAction.setOnClickListener { chooseAction() }

        binding.ckbColor.setCheckedWithoutAnim(config.color)
        binding.ckbColor.setOnCheckedChangeListener { _, checked ->
            config.color = checked
            updateStyle()
        }
        binding.ckbMatch.setCheckedWithoutAnim(config.match)
        binding.ckbMatch.setOnCheckedChangeListener { _, checked ->
            config.match = checked
        }

        binding.btnSave.setOnClickListener { save() }
        InsetsUtils.setNavigationBarPadding(binding.bottomBar)
        updateAction()
    }

    private fun updateAction() {
        binding.tvAction.setText(
            when (config.action) {
                WidgetActions.OPEN_APP -> R.string.setting_action_app
                WidgetActions.BOTH -> R.string.setting_action_both
                else -> R.string.setting_action_add
            }
        )
    }

    /** 原版 dialog.d.k(activity, c.setting_style_widget)：无标题的列表弹窗。 */
    private fun chooseStyle() {
        val styleNames = resources.getStringArray(R.array.setting_style_widget)
        chooseOne("组件样式", styleNames.toList(), -1) { which ->
            config.style = which
            updateStyle()
        }
    }

    /** 原版 dialog.d.l(activity, [新增, 打开应用, 两者])：无标题的列表弹窗。 */
    private fun chooseAction() {
        val items = arrayOf(
            getString(R.string.setting_action_add),
            getString(R.string.setting_action_app),
            getString(R.string.setting_action_both)
        )
        chooseOne("点击操作", items.toList(), -1) { which ->
            config.action = which
            updateAction()
        }
    }

    /** @param slot 1 左栏 / 2 中栏 / 3 右栏 */
    private fun chooseType(slot: Int) {
        val items = WidgetTypes.namesArray()
        // 原版 showItems：dialog.d.o(this, ConfigEntity.k(), true, ...) —— 无标题 + 「取消」
        chooseOne("统计数据", items.toList(), -1) { which ->
            val type = WidgetTypes.idAt(which)
            if (type < 0) return@chooseOne
            when (slot) {
                1 -> if (type != config.a1) {
                    config.a1 = type
                    binding.tvLeftTitle.text = config.a1Name
                    binding.tvType1.setText(config.a1Name)
                }

                2 -> if (type != config.a2) {
                    config.a2 = type
                    binding.tvCenterTitle.text = config.a2Name
                    binding.tvType2.setText(config.a2Name)
                }

                else -> if (type != config.a3) {
                    config.a3 = type
                    binding.tvRightTitle.text = config.a3Name
                    binding.tvType3.setText(config.a3Name)
                }
            }
            updateStyle()
            loadPreviewValues()
        }
    }

    // ---------------- 账本 ----------------

    private fun loadBooks() {
        // 原版在「隐藏账本」开关打开时（x9.d.I）隐藏这一项；本工程没有该开关，
        // 账本是基础能力，所以始终允许指定账本。
        binding.layoutBook.visibility = View.VISIBLE
        lifecycleScope.launch {
            books = try {
                AppDatabase.get(this@AppWidgetDataSettingActivity).accountBookDao().all()
            } catch (e: Exception) {
                emptyList()
            }
            if (isFinishingOrDestroyed()) return@launch
            if (config.book > 0L && books.none { it.id == config.book }) config.book = 0L
            binding.layoutBook.setText(bookLabel())
            binding.layoutBook.setOnClickListener { chooseBook() }
        }
    }

    private fun bookLabel(): String {
        if (config.book <= 0L) return getString(R.string.auto_book_default_cur)
        return books.firstOrNull { it.id == config.book }?.name
            ?: getString(R.string.auto_book_default_cur)
    }

    private fun chooseBook() {
        val labels = ArrayList<String>(books.size + 1)
        labels.add(getString(R.string.auto_book_default_cur))
        books.forEach { labels.add(it.name) }
        // 原版：dialog.d.o(activity, arr, false, ...) —— 无标题、无取消按钮
        chooseOne("选择账本", labels, -1) { which ->
            config.book = if (which == 0) 0L else books.getOrNull(which - 1)?.id ?: 0L
            binding.layoutBook.setText(labels[which])
            loadPreviewValues()
        }
    }

    // ---------------- 保存 ----------------

    protected open fun save() {
        // 原版 AppWidgetDataSettingActivity.java:38-45：配置没变就直接 finish，
        // 不写库、不刷组件、不弹「保存成功」。
        if (config == WidgetPrefs.load(this)) {
            finish()
            return
        }
        WidgetPrefs.save(this, config)
        AppWidgetRefresher.refresh(this)
        Toast.makeText(this, R.string.save_success, Toast.LENGTH_SHORT).show()
        finish()
    }
}
