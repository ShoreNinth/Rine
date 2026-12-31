package dev.shoreninth.rine.setting

import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.TextTileDrawable
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.SettingDetailStyleActivityBinding
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.DetailGrouping
import dev.shoreninth.rine.detail.DetailRowRenderer
import dev.shoreninth.rine.widget.CommonSettingSwitch

/**
 * 明细列表样式（原版 com.cxincx.xxjz.setting.DetailStyleSettingActivity，布局 setting_detail_style_activity.xml）。
 *
 * 原版 initView 的核心是「顶部一条示例明细 + 10 个开关」：
 * 每个开关一改就写入配置并立即刷新示例行（updateView），示例行用真实明细行渲染器绘制；
 * 标签 / 商家 / 角色三行在对应功能关闭时隐藏。
 */
class DetailStyleActivity : XxActivity() {

    private lateinit var binding: SettingDetailStyleActivityBinding
    private val settings by lazy { Settings.get(this) }
    private val renderer = DetailRowRenderer()

    /** 示例明细（原版示例：午餐 / 微信钱包 / 商家 / 一条备注 / 两个标签 / 1000.00）。 */
    private val sample = DetailEntity(
        id = -1L,
        detailType = DetailEntity.TYPE_SPEEDING,
        typeName = "餐饮",
        itemTypeName = "午餐",
        accountId = 1L,
        time = System.currentTimeMillis(),
        amount = 1000.0,
        accountAmount = 1000.0,
        remark = "这是一条示例备注",
        shopName = "商家",
        tagName = "标签1,标签2"
    )

    override fun initContentView() {
        binding = SettingDetailStyleActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun getAppBarLiftTargetView(view: View?): View? = null

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.setting_detail_style)

        renderer.accountNames = mapOf(1L to "微信钱包")

        bind(binding.switchItemShowImage, settings.itemShowImage) { settings.itemShowImage = it }
        bind(binding.switchItemShowRec, settings.itemShowRec) { settings.itemShowRec = it }
        bind(binding.switchItemShowAccount, settings.itemShowAccount) { settings.itemShowAccount = it }
        bind(binding.switchItemShowRemark, settings.itemShowRemark) { settings.itemShowRemark = it }
        bind(binding.switchItemRemarkSingle, settings.itemRemarkSingle) { settings.itemRemarkSingle = it }
        bind(binding.switchItemShowTag, settings.itemShowTag) { settings.itemShowTag = it }
        bind(binding.switchItemShowMicrometer, settings.itemShowMicrometer) { settings.itemShowMicrometer = it }
        bind(binding.switchItemShowType, settings.itemShowType) { settings.itemShowType = it }
        bind(binding.switchItemShowMember, settings.itemShowMember) { settings.itemShowMember = it }
        bind(binding.switchItemShowShop, settings.itemShowShop) { settings.itemShowShop = it }

        // 功能关闭时整行隐藏（原版 initView 末尾）
        if (!settings.showTag) binding.switchItemShowTag.visibility = View.GONE
        if (!settings.showShop) binding.switchItemShowShop.visibility = View.GONE
        if (!settings.showMember) binding.switchItemShowMember.visibility = View.GONE

        renderPreview()
    }

    // ---------------- 预览 ----------------

    /** 原版 updateView()：按当前设置重绘示例明细行。 */
    private fun renderPreview() {
        val layout = binding.layout
        renderer.bind(layout, sample)
        // 示例行不可点击：点图片角标/整行不应跳到明细页
        layout.imgMask.setOnClickListener(null)
        layout.imgMask.isClickable = false
        layout.root.setOnClickListener(null)
        layout.root.isClickable = false

        // 金额由渲染器按 itemShowMicrometer / hideAmount 统一处理，无需在这里二次格式化

        // 对账红点
        layout.imgReconciliation.visibility = if (settings.itemShowRec) View.VISIBLE else View.GONE

        // 图片区（原版 updateView 尾部与 initView 的「示例图片」占位块）
        if (settings.itemShowImage) {
            DetailRowRenderer.applyImageSize(layout)
            val tileSize = DetailRowRenderer.imageSize(this)
            layout.layoutImage.visibility = View.VISIBLE
            layout.imgCard1.visibility = View.VISIBLE
            layout.imgCard2.visibility = View.GONE
            layout.imgCard3.visibility = View.GONE
            layout.imgCard4.visibility = View.GONE
            layout.imgMask.visibility = View.GONE
            layout.img1.setImageDrawable(samplePhotoDrawable(tileSize))
            layout.img1.scaleType = ImageView.ScaleType.CENTER_CROP
            layout.imgCard1.setOnClickListener(null)
        } else {
            layout.layoutImage.visibility = View.GONE
            layout.imgMask.visibility = View.VISIBLE
        }
    }

    /**
     * 原版 initView 里给 img1 画的「示例图片」占位块：
     * colorSecondaryContainer 底色 + colorOnSecondaryContainer 文字，字号 dp(12)，sans-serif-light。
     */
    private fun samplePhotoDrawable(tileSize: Int): Drawable {
        val anchor = binding.root
        val background = MaterialColors.getColor(anchor, R.attr.colorSecondaryContainer, 0xFFE8DEF8.toInt())
        val textColor = MaterialColors.getColor(anchor, R.attr.colorOnSecondaryContainer, 0xFF1D192B.toInt())
        val textSize = 12f * resources.displayMetrics.density + 0.5f
        return TextTileDrawable(
            background,
            getString(R.string.detail_style_sample_photo),
            textColor,
            textSize,
            tileSize
        )
    }

    private fun bind(view: CommonSettingSwitch, checked: Boolean, onChange: (Boolean) -> Unit) {
        view.setCheckedWithoutAnim(checked)
        view.setOnCheckedChangeListener { _, value ->
            onChange(value)
            renderPreview()
        }
    }
}
