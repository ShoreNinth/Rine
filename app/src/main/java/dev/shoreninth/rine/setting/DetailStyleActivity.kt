package dev.shoreninth.rine.setting

import android.graphics.drawable.Drawable
import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.TextTileDrawable
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.DetailListItemBinding
import dev.shoreninth.rine.detail.DetailRowRenderer
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SwitchPreference

/**
 * 明细列表样式（原版 com.cxincx.xxjz.setting.DetailStyleSettingActivity，布局 setting_detail_style_activity.xml）。
 *
 * 原版 initView 的核心是「顶部一条示例明细 + 10 个开关」：
 * 每个开关一改就写入配置并立即刷新示例行（updateView），示例行用真实明细行渲染器绘制；
 * 标签 / 商家 / 角色三行在对应功能关闭时隐藏。
 *
 * 迁移说明：示例行仍由 [DetailRowRenderer] + detail_list_item.xml 绘制（AndroidView 嵌入），
 * 保证预览与真实列表像素一致。
 */
class DetailStyleActivity : LedgerPage() {

    private val settings by lazy { Settings.get(this) }
    private val renderer = DetailRowRenderer()

    /** 示例明细（原版示例：餐饮 / 微信钱包 / 商家 / 一条备注 / 两个标签 / 1000.00）。 */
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

    private val previewBinding by lazy { DetailListItemBinding.inflate(layoutInflater) }

    /** 每次开关变化自增，驱动 AndroidView 重绘示例行。 */
    private var previewKey by mutableIntStateOf(0)

    override fun onStart() {
        super.onStart()
        renderer.accountNames = mapOf(1L to "微信钱包")
        previewKey++
    }

    @Composable
    override fun Content() {
        Page(getString(R.string.setting_detail_style)) {
            item { Preview() }
            item {
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(top = 8.dp, bottom = 16.dp)) {
                    SwitchRow(getString(R.string.setting_item_show_account),
                        { settings.itemShowAccount }, { settings.itemShowAccount = it })
                    SwitchRow(getString(R.string.setting_item_show_remark),
                        { settings.itemShowRemark }, { settings.itemShowRemark = it })
                    SwitchRow(getString(R.string.setting_item_show_image),
                        { settings.itemShowImage }, { settings.itemShowImage = it })
                    if (settings.showTag) {
                        SwitchRow(getString(R.string.setting_item_show_tag),
                            { settings.itemShowTag }, { settings.itemShowTag = it })
                    }
                    if (settings.showShop) {
                        SwitchRow(getString(R.string.setting_item_show_shop),
                            { settings.itemShowShop }, { settings.itemShowShop = it })
                    }
                    if (settings.showMember) {
                        SwitchRow(getString(R.string.setting_item_show_member),
                            { settings.itemShowMember }, { settings.itemShowMember = it })
                    }
                    SwitchRow(getString(R.string.setting_item_show_type),
                        { settings.itemShowType }, { settings.itemShowType = it })
                    SwitchRow(getString(R.string.setting_item_show_rec),
                        { settings.itemShowRec }, { settings.itemShowRec = it },
                        summary = getString(R.string.setting_item_show_rec_sub))
                    SwitchRow(getString(R.string.setting_item_remark_single),
                        { settings.itemRemarkSingle }, { settings.itemRemarkSingle = it })
                    SwitchRow(getString(R.string.setting_item_show_money_micrometer),
                        { settings.itemShowMicrometer }, { settings.itemShowMicrometer = it })
                }
            }
        }
    }

    @Composable
    private fun SwitchRow(
        title: String,
        checked: () -> Boolean,
        onChange: (Boolean) -> Unit,
        summary: String? = null
    ) {
        // 本地状态驱动开关动画，落库在 onChange 内
        var state by remember { mutableStateOf(checked()) }
        SwitchPreference(
            checked = state,
            onCheckedChange = { value ->
                state = value
                onChange(value)
                previewKey++
            },
            title = title,
            summary = summary
        )
    }

    @Composable
    private fun Preview() {
        AndroidView(
            factory = { previewBinding.root },
            update = { renderPreview(previewKey) },
            modifier = Modifier.padding(top = 8.dp)
        )
    }

    /** 原版 updateView()：按当前设置重绘示例明细行。 */
    private fun renderPreview(@Suppress("UNUSED_PARAMETER") key: Int) {
        val layout = previewBinding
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
        val anchor = previewBinding.root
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
}
