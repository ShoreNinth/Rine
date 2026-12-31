package dev.shoreninth.rine.detail

import android.content.Context
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.core.widget.WidgetUtils
import android.graphics.Paint
import android.view.View
import android.widget.ImageView
import com.bumptech.glide.Glide
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.CategoryCircleIcon
import dev.shoreninth.rine.core.util.MemberNamesCache
import dev.shoreninth.rine.core.util.LocationAddressCache
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.DetailListItemBinding
import dev.shoreninth.rine.misc.DetailPhotoActivity
import dev.shoreninth.rine.misc.DetailPhotoStore

/**
 * 明细行渲染（布局 detail_list_item.xml），复刻原版 detail/adapter/b.java：
 * 分类图标 / 名称 / 金额（红绿 + 优惠 + 退款 + 原价删除线）/ 时间 / 账户 / 备注 / 标签 / 图片角标 / 报销 / 不计入。
 *
 * 第二行与标签行跟随「明细列表样式」设置：
 * itemShowType（一级-二级名）、showTime（是否显示具体时间）、shortDateFormat（今天/昨天）、
 * itemShowAccount / itemShowShop / itemShowRemark / itemRemarkSingle / itemShowTag。
 */
class DetailRowRenderer(
    /** 行内是否展示日期（搜索结果、回收站为 true）。 */
    var showDate: Boolean = false
) {

    /** 账户 id → 账户名。 */
    var accountNames: Map<Long, String> = emptyMap()

    /** 二级分类 id → 图标 key。 */
    var subCategoryIcons: Map<Long, String?> = emptyMap()

    /** 二级分类 id → tint 色板序号（0 = 默认按收支配色，1~14 = 自定义色）。 */
    var subCategoryTints: Map<Long, Int> = emptyMap()

    /**
     * 位置 id → 「地址」文本（已按 location_show_detail 口径选好 addressDetail/address）。
     * 原版 LocationEntity.getAddress()（entity/LocationEntity.java:9-16）：
     * 开关开时优先 addressDetail，关时优先 address。调用方注入，空表则不显示地址。
     */
    var locationAddresses: Map<Long, String> = emptyMap()

    fun bind(
        binding: DetailListItemBinding,
        detail: DetailEntity,
        selectable: Boolean = false,
        checked: Boolean = false
    ) {
        val context = binding.root.context
        val settings = Settings.get(context)
        val hide = settings.hideAmount
        // 原版 item_show_micrometer：开启时千分位，关闭时不用分隔符（均保留亿/万缩写）
        val micrometer = settings.itemShowMicrometer

        // 左图标 / 复选框（批量态）
        binding.imgIcon.visibility = if (selectable) View.GONE else View.VISIBLE
        binding.ckb.visibility = if (selectable) View.VISIBLE else View.GONE
        if (selectable) {
            binding.ckb.isChecked = checked
        } else {
            val iconKey = subCategoryIcons[detail.itemTypeId] ?: detail.itemTypeName ?: detail.typeName
            // 原版 l3.b.i：彩色圆底 + 着色图标（圆底是无条件的，不受 roundCategoryIcon 影响）
            CategoryCircleIcon.apply(
                binding.imgIcon,
                iconKey,
                detail.detailType,
                detail.bx,
                detail.isNotInclude,
                subCategoryTints[detail.itemTypeId] ?: 0
            )
        }
        binding.imgReconciliation.visibility = View.GONE

        // 名称：二级分类名，可按设置加「一级-」前缀
        binding.tvName.text = nameText(detail, context, settings)

        // 金额：成员分摊优先，其次「金额 - 已退款」
        val shown = DetailGrouping.sumAmount(detail)
        binding.tvAmount.text = DetailFormat.amount(shown, detail.detailType, micrometer, hide)
        binding.tvAmount.setTextColor(
            DetailFormat.amountColor(context, detail.detailType, detail.bx, detail.isNotInclude)
        )

        // 优惠标签（仅支出；原版 c3/e.java:141 hide_preferential 时整行不显示）
        if (!settings.hidePreferential && detail.detailType == DetailEntity.TYPE_SPEEDING && detail.preferentialAmount > 0.0) {
            binding.tvPreferential.visibility = View.VISIBLE
            binding.tvPreferential.text = context.getString(
                R.string.detail_create_preferential_for_list,
                AmountUtils.compact(detail.preferentialAmount)
            )
        } else {
            binding.tvPreferential.visibility = View.GONE
        }

        // 报销标签（仅支出）
        if (detail.detailType == DetailEntity.TYPE_SPEEDING && detail.bx != DetailEntity.BX_NONE) {
            binding.tvBx.visibility = View.VISIBLE
            binding.tvBx.setText(if (detail.bx == DetailEntity.BX_FINISH) R.string.bx_finish else R.string.bx_wait)
        } else {
            binding.tvBx.visibility = View.GONE
        }

        // 退款标签
        val refundable = detail.detailType == DetailEntity.TYPE_SPEEDING || detail.detailType == DetailEntity.TYPE_INCOME
        if (refundable && detail.refundAmount > 0.0) {
            binding.tvRefund.visibility = View.VISIBLE
            binding.tvRefund.text = context.getString(
                R.string.detail_refund_amount_for_list,
                AmountUtils.compactGrouped(detail.refundAmount)
            )
            binding.tvRefund.setTextColor(DetailFormat.incomeColor(context))
        } else {
            binding.tvRefund.visibility = View.GONE
        }

        // 原价（有优惠/退款时展示删除线原价）
        val hasExtra = detail.preferentialAmount > 0.0 || (refundable && detail.refundAmount > 0.0)
        if (hasExtra && !hide) {
            binding.tvAmountRaw.visibility = View.VISIBLE
            binding.tvAmountRaw.text = AmountUtils.compact(detail.amount)
            binding.tvAmountRaw.paintFlags = binding.tvAmountRaw.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        } else {
            binding.tvAmountRaw.text = ""
            // 置为 INVISIBLE 以保留 layout_weight 占位，让金额仍然右对齐
            binding.tvAmountRaw.visibility = View.INVISIBLE
        }

        // 角标：周期记账 / 关联
        binding.imgCycle.visibility = if (settings.itemShowRec && detail.from == DetailEntity.FROM_CYCLE) View.VISIBLE else View.GONE
        binding.imgLink.visibility = if (detail.linkId > 0L) View.VISIBLE else View.GONE

        // 图片区：itemShowImage 开启时铺缩略图，关闭时只留图片角标
        bindPhotoArea(binding, detail)

        // 第二行：时间 · 角色 · 商家 · 备注；账户名单独右对齐在行尾
        // （原版 detail_list_item.xml:22-23 是 tv_date + tv_account 两个控件，
        //  detail/adapter/b.java:32 给 tvAccount 设 maxWidth = 屏短边/2）
        binding.tvDate.text = secondLine(detail, settings)
        // 原版 DetailEntity.e()：支出/收入/系统只显示账户；转账/借贷显示「账户→对方账户」
        val accountName = if (!settings.itemShowAccount) "" else {
            val first = accountNames[detail.accountId].orEmpty()
            val second = accountNames[detail.account2Id].orEmpty()
            if (detail.detailType == DetailEntity.TYPE_TRANSFER || detail.detailType == DetailEntity.TYPE_BORROW) {
                if (first.isNotEmpty() && second.isNotEmpty()) "$first→$second" else first.ifEmpty { second }
            } else {
                first
            }
        }
        if (accountName.isNotEmpty()) {
            binding.tvAccount.text = accountName
            binding.tvAccount.visibility = View.VISIBLE
            binding.tvAccount.maxWidth = accountMaxWidth(binding.root.context)
        } else {
            binding.tvAccount.visibility = View.GONE
        }

        // 备注单独一行（itemRemarkSingle）
        val remark = remarkText(detail)
        if (settings.itemShowRemark && settings.itemRemarkSingle && remark.isNotEmpty()) {
            binding.tvRemark.visibility = View.VISIBLE
            binding.tvRemark.text = remark
        } else {
            binding.tvRemark.visibility = View.GONE
        }

        // 标签行：标签 + 不计入（原版 detail/adapter/b.java:833-836：itemShowTag && !hide_tag）
        val tag = if (settings.itemShowTag && !settings.hideTag) DetailFormat.tagText(detail.tagName) else ""
        binding.tvTag.visibility = if (tag.isEmpty()) View.GONE else View.VISIBLE
        binding.tvTag.text = tag

        if (!detail.isNotInclude && !detail.isReimbursement) {
            binding.tvInclude.visibility = View.GONE
        } else {
            binding.tvInclude.visibility = View.VISIBLE
            binding.tvInclude.setText(
                when {
                    detail.isNotInclude && detail.isReimbursement -> R.string.detail_not_include_all
                    detail.isNotInclude -> R.string.detail_not_include_speeding
                    else -> R.string.detail_not_include_all
                }
            )
        }
    }

    private fun nameText(detail: DetailEntity, context: Context, settings: Settings): String {
        val itemName = detail.itemTypeName?.takeIf { it.isNotEmpty() }
            ?: detail.typeName?.takeIf { it.isNotEmpty() }
            ?: context.getString(R.string.new_detail_no_type)
        if (!settings.itemShowType) return itemName
        val typeName = detail.typeName?.takeIf { it.isNotEmpty() } ?: return itemName
        return if (typeName == itemName) itemName else typeName + "-" + itemName
    }

    private fun remarkText(detail: DetailEntity): String =
        detail.remark?.replace("\n", " ")?.trim().orEmpty()

    /**
     * 第二行，顺序与原版 `detail/adapter/b.d()` 一致：
     * 时间 → 角色(成员) → 商家 → 账户 → 备注，用「 · 」连接。
     */
    private fun secondLine(detail: DetailEntity, settings: Settings): String {
        val parts = ArrayList<String>(5)
        when {
            // 原版 o1.h.h(time, false, false, false) + " " + o1.h.n(time)：今天/昨天简写 + 时分
            settings.showTime && showDate ->
                parts.add(DetailFormat.dayText(detail.time, settings.shortDateFormat) + " " + DetailFormat.clockText(detail.time))
            settings.showTime -> parts.add(DetailFormat.clockText(detail.time))
            showDate -> parts.add(DetailFormat.dateText(detail.time))
            else -> parts.add(DetailFormat.dayText(detail.time, settings.shortDateFormat))
        }
        // 角色：仅支出/收入显示，且成员功能未被隐藏
        if (settings.itemShowMember && settings.showMember &&
            (detail.detailType == DetailEntity.TYPE_SPEEDING || detail.detailType == DetailEntity.TYPE_INCOME)
        ) {
            val memberText = detail.memberIds
                .mapNotNull { MemberNamesCache.get()[it] }
                .filter { it.isNotEmpty() }
                .joinToString(" · ")
            if (memberText.isNotEmpty()) parts.add(memberText)
        }
        // 商家：原版 detail/adapter/b.java:700-703 itemShowShop && !hide_shop
        if (settings.itemShowShop && !settings.hideShop) {
            val shopName = detail.shopName
            if (!shopName.isNullOrEmpty()) parts.add(shopName)
        }
        // 地址：原版 entity/LocationEntity.java:9-16 按 location_show_detail 选 addressDetail / address
        if (detail.locationId > 0L) {
            // 各列表页默认走进程内缓存（App 启动/记账保存后刷新），只有显式注入时才用调用方的表。
            val addressMap = locationAddresses.ifEmpty { LocationAddressCache.get() }
            val address = addressMap[detail.locationId]
            if (!address.isNullOrEmpty()) parts.add(address)
        }
        if (settings.itemShowRemark && !settings.itemRemarkSingle) {
            val remark = remarkText(detail)
            if (remark.isNotEmpty()) parts.add(remark)
        }
        return parts.joinToString(" · ")
    }

    companion object {

        /** 明细行最多铺 4 张缩略图（原版 img_card1 ~ img_card4）。 */
        private const val PHOTO_SLOTS = 4

        /** 账户名最宽 = 屏幕短边 / 2（原版 detail/adapter/b.java:32）。 */
        private fun accountMaxWidth(context: Context): Int {
            val dm = context.resources.displayMetrics
            return minOf(dm.widthPixels, dm.heightPixels) / 2
        }

        /** 扣除行内图标与左右留白，给四张等宽缩略图留出空间。 */
        fun imageSize(context: Context): Int {
            val metrics = context.applicationContext.resources.displayMetrics
            val screen = minOf(metrics.widthPixels, metrics.heightPixels)
            return minOf(
                (screen - dp(metrics.density, 112f)) / 4,
                dp(metrics.density, 100f)
            )
        }

        /**
         * 原版 `detail/adapter/b.a(DetailListItemBinding)`：
         * 每张缩略图的边长最多为 100dp。
         */
        fun applyImageSize(binding: DetailListItemBinding) {
            val size = imageSize(binding.root.context)
            for (view in arrayOf(binding.img1, binding.img2, binding.img3, binding.img4)) {
                val params = view.layoutParams
                if (params.width == size && params.height == size) continue
                params.width = size
                params.height = size
                view.layoutParams = params
            }
        }

        /**
         * 原版 `detail/adapter/b.c(DetailEntity, ...)` 的图片段：
         * - 没有图片：缩略图区与角标都隐藏；
         * - 有图片但「显示图片」关闭：只留右下角图片角标，点角标看大图；
         * - 有图片且开启：铺开 1~4 张缩略图，按张数决定几列显示，点哪张看哪张。
         */
        fun bindPhotoArea(binding: DetailListItemBinding, detail: DetailEntity) {
            val context = binding.root.context
            val images = photoList(detail)
            if (images.isEmpty()) {
                binding.layoutImage.visibility = View.GONE
                binding.imgMask.visibility = View.GONE
                binding.imgMask.setOnClickListener(null)
                return
            }
            if (!Settings.get(context).itemShowImage) {
                binding.layoutImage.visibility = View.GONE
                binding.imgMask.visibility = View.VISIBLE
                binding.imgMask.setOnClickListener {
                    DetailPhotoActivity.start(context, detail, 0, true, binding.imgMask)
                }
                return
            }
            binding.imgMask.visibility = View.GONE
            binding.imgMask.setOnClickListener(null)
            binding.layoutImage.visibility = View.VISIBLE
            applyImageSize(binding)

            val cards = arrayOf(binding.imgCard1, binding.imgCard2, binding.imgCard3, binding.imgCard4)
            val targets = arrayOf(binding.img1, binding.img2, binding.img3, binding.img4)
            val shown = minOf(images.size, PHOTO_SLOTS)
            for (index in cards.indices) {
                val card = cards[index]
                if (index < shown) {
                    card.visibility = View.VISIBLE
                    loadPhoto(context, images[index], targets[index])
                    val photoIndex = index
                    card.setOnClickListener {
                        DetailPhotoActivity.start(context, detail, photoIndex, true, card)
                    }
                } else {
                    card.visibility = View.GONE
                    card.setOnClickListener(null)
                }
            }
        }

        /** 原版 DetailEntity.photo 是 DetailEntity.img 的解析结果，这里按同一口径取图。 */
        private fun photoList(detail: DetailEntity): List<String> {
            val fromImg = DetailPhotoStore.read(detail.img)
            return if (fromImg.isNotEmpty()) fromImg else DetailPhotoStore.read(detail.photo)
        }

        /** 原版 `utils/b.r(Context, String, ImageView)`：Glide + centerCrop + ic_image_error 兜底。 */
        private fun loadPhoto(context: Context, entry: String, target: ImageView) {
            val model = DetailPhotoStore.resolve(context, entry) ?: return
            Glide.with(target)
                .load(model)
                .centerCrop()
                .error(R.drawable.ic_image_error)
                .into(target)
        }

        /** 原版 `f1.b.j`：dp → px（四舍五入）。 */
        private fun dp(density: Float, value: Float): Int = (value * density + 0.5f).toInt()
    }
}

/** 按适配器中的相邻项确定圆角，滚动、折叠分组或筛选后也能正确复用行。 */
internal fun RecyclerView.Adapter<*>.styleDetailRow(binding: DetailListItemBinding, position: Int) {
    val type = getItemViewType(position)
    val first = position == 0 || getItemViewType(position - 1) != type
    val last = position == itemCount - 1 || getItemViewType(position + 1) != type
    val radius = WidgetUtils.dp(binding.root, 20f).toFloat()
    val top = if (first) radius else 0f
    val bottom = if (last) radius else 0f
    WidgetUtils.setCornerRadii(binding.root, top, top, bottom, bottom)
    binding.detailDivider.visibility = if (last) View.GONE else View.VISIBLE
}
