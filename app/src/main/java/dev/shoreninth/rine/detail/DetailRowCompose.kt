package dev.shoreninth.rine.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import android.widget.ImageView
import com.bumptech.glide.Glide
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.CategoryCircleIcon
import dev.shoreninth.rine.core.util.CategoryIcon
import dev.shoreninth.rine.core.util.CategoryIconBinder
import dev.shoreninth.rine.core.util.MemberNamesCache
import dev.shoreninth.rine.core.util.LocationAddressCache
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.misc.DetailPhotoActivity
import dev.shoreninth.rine.misc.DetailPhotoStore

/**
 * Compose 版明细行渲染（对应 [DetailRowRenderer] 的 XML 实现），供报销/预收预支及
 * 后续明细类页面复用。字段与展示规则逐条对齐 DetailRowRenderer.bind：
 * 分类图标 / 名称 / 金额（红绿 + 优惠 + 退款 + 原价删除线）/ 时间 / 账户 / 备注 / 标签 /
 * 图片角标或缩略图 / 报销 / 不计入。第二行与标签行跟随「明细列表样式」设置。
 */
data class DetailRowConfig(
    /** 行内是否展示日期（搜索结果、回收站为 true）。 */
    val showDate: Boolean = false,
    val accountNames: Map<Long, String> = emptyMap(),
    val subCategoryIcons: Map<Long, String?> = emptyMap(),
    val subCategoryTints: Map<Long, Int> = emptyMap(),
    val locationAddresses: Map<Long, String> = emptyMap()
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DetailRow(
    detail: DetailEntity,
    config: DetailRowConfig,
    modifier: Modifier = Modifier,
    selectable: Boolean = false,
    checked: Boolean = false,
    cornerFirst: Boolean = true,
    cornerLast: Boolean = true,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onCheckedChange: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val settings = Settings.get(context)
    val hide = settings.hideAmount
    val radius = 20.dp
    val shape = RoundedCornerShape(
        topStart = if (cornerFirst) radius else 0.dp,
        topEnd = if (cornerFirst) radius else 0.dp,
        bottomStart = if (cornerLast) radius else 0.dp,
        bottomEnd = if (cornerLast) radius else 0.dp
    )
    val refundable = detail.detailType == DetailEntity.TYPE_SPEEDING ||
        detail.detailType == DetailEntity.TYPE_INCOME
    val hasExtra = detail.preferentialAmount > 0.0 || (refundable && detail.refundAmount > 0.0)
    val photos = DetailPhotoStore.read(detail.img).ifEmpty { DetailPhotoStore.read(detail.photo) }

    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(shape)
            .background(colors.surfaceContainer)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(top = 12.dp, bottom = 12.dp)
    ) {
        // 第一行：图标/复选框 + 名称 + 角标 + 原价 + 金额
        Row(
            Modifier.fillMaxWidth().padding(end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.widthIn(min = 62.dp).heightIn(min = 36.dp), contentAlignment = Alignment.CenterStart) {
                if (selectable) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = onCheckedChange,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                } else {
                    CategoryCircle(detail, config)
                }
            }
            Text(
                nameText(detail, context, settings),
                Modifier.widthIn(max = 140.dp).padding(end = 4.dp),
                color = colors.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // 优惠标签（仅支出；hide_preferential 时整行不显示）
            if (!settings.hidePreferential && detail.detailType == DetailEntity.TYPE_SPEEDING &&
                detail.preferentialAmount > 0.0
            ) {
                Text(
                    stringResource(
                        R.string.detail_create_preferential_for_list,
                        AmountUtils.compact(detail.preferentialAmount)
                    ),
                    Modifier
                        .background(Color(ContextCompat.getColor(context, R.color.icon_bg_green)), CircleShape)
                        .padding(horizontal = 3.dp, vertical = 1.dp),
                    color = Color(ContextCompat.getColor(context, R.color.icon_type_green)),
                    fontSize = 9.5.sp,
                    maxLines = 1
                )
            }
            // 角标：周期记账 / 图片角标 / 关联
            if (settings.itemShowRec && detail.from == DetailEntity.FROM_CYCLE) {
                Icon(
                    painterResource(R.drawable.ic_cycle_pause), null,
                    Modifier.size(14.dp).padding(end = 4.dp), tint = colors.outline
                )
            }
            if (photos.isNotEmpty() && !settings.itemShowImage) {
                Icon(
                    painterResource(R.drawable.ic_image_outline), "查看图片",
                    Modifier.size(16.dp).padding(end = 4.dp)
                        .clickable { DetailPhotoActivity.start(context, detail, 0, true) },
                    tint = colors.outline
                )
            }
            if (detail.linkId > 0L) {
                Icon(
                    painterResource(R.drawable.ic_link), null,
                    Modifier.size(14.dp).padding(end = 4.dp), tint = colors.outline
                )
            }
            Spacer(Modifier.weight(1f))
            // 原价（有优惠/退款时展示删除线原价）
            if (hasExtra && !hide) {
                Text(
                    AmountUtils.compact(detail.amount),
                    Modifier.padding(end = 4.dp),
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    textDecoration = TextDecoration.LineThrough
                )
            }
            val shown = DetailGrouping.sumAmount(detail)
            Text(
                DetailFormat.amount(shown, detail.detailType, settings.itemShowMicrometer, hide),
                color = Color(DetailFormat.amountColor(context, detail.detailType, detail.bx, detail.isNotInclude)),
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
        // 第二行：时间 · 角色 · 商家 · 备注；账户名右对齐在行尾
        Row(
            Modifier.fillMaxWidth().padding(start = 62.dp, end = 16.dp, top = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                secondLine(detail, settings, config),
                Modifier.weight(1f),
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val accountName = accountText(detail, settings, config)
            if (accountName.isNotEmpty()) {
                Text(
                    accountName,
                    Modifier.padding(start = 8.dp).widthIn(max = 180.dp),
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        // 备注单独一行（itemRemarkSingle）
        val remark = detail.remark?.replace("\n", " ")?.trim().orEmpty()
        if (settings.itemShowRemark && settings.itemRemarkSingle && remark.isNotEmpty()) {
            Text(
                remark,
                Modifier.fillMaxWidth().padding(start = 62.dp, end = 16.dp, top = 4.dp),
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        // 标签行：标签 + 报销 + 退款 + 不计入
        val tag = if (settings.itemShowTag && !settings.hideTag) DetailFormat.tagText(detail.tagName) else ""
        if (tag.isNotEmpty() ||
            (detail.detailType == DetailEntity.TYPE_SPEEDING && detail.bx != DetailEntity.BX_NONE) ||
            (refundable && detail.refundAmount > 0.0) ||
            detail.isNotInclude || detail.isReimbursement
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 62.dp, end = 16.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (tag.isNotEmpty()) {
                    LabelText(tag, colors.onSurfaceVariant, Modifier.padding(end = 4.dp))
                }
                if (detail.detailType == DetailEntity.TYPE_SPEEDING && detail.bx != DetailEntity.BX_NONE) {
                    LabelText(
                        context.getString(if (detail.bx == DetailEntity.BX_FINISH) R.string.bx_finish else R.string.bx_wait),
                        colors.onSurfaceVariant,
                        Modifier.padding(end = 4.dp)
                    )
                }
                if (refundable && detail.refundAmount > 0.0) {
                    LabelText(
                        stringResource(
                            R.string.detail_refund_amount_for_list,
                            AmountUtils.compactGrouped(detail.refundAmount)
                        ),
                        Color(DetailFormat.incomeColor(context)),
                        Modifier.padding(end = 4.dp)
                    )
                }
                if (detail.isNotInclude || detail.isReimbursement) {
                    LabelText(
                        context.getString(R.string.detail_not_include_all),
                        colors.primary
                    )
                }
            }
        }
        // 图片区：itemShowImage 开启时铺最多 4 张缩略图
        if (photos.isNotEmpty() && settings.itemShowImage) {
            val density = LocalDensity.current
            val sizePx = DetailRowRenderer.imageSize(context)
            val thumbSize = with(density) { sizePx.toFloat().toDp() }
            Row(
                Modifier.fillMaxWidth().padding(start = 62.dp, end = 16.dp, top = 12.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)
            ) {
                val shown = minOf(photos.size, 4)
                repeat(shown) { index ->
                    PhotoThumb(
                        entry = photos[index],
                        size = thumbSize,
                        open = { DetailPhotoActivity.start(context, detail, index, true) }
                    )
                }
            }
        }
        if (!cornerLast) {
            Box(
                Modifier.fillMaxWidth().padding(start = 62.dp, end = 16.dp, top = 12.dp)
                    .height(1.dp).background(colors.onSurface.copy(alpha = 0.065f))
            )
        }
    }
}

/** 彩色圆底分类图标（图片图标走 AndroidView 铺满，其余走 CategoryCircleIcon 同款配色）。 */
@Composable
private fun CategoryCircle(detail: DetailEntity, config: DetailRowConfig) {
    val context = LocalContext.current
    val iconKey = config.subCategoryIcons[detail.itemTypeId]
        ?: detail.itemTypeName ?: detail.typeName
    if (CategoryIconBinder.isImage(iconKey)) {
        AndroidView(
            factory = { ctx -> ImageView(ctx).also { CategoryIconBinder.bind(it, iconKey) } },
            modifier = Modifier.padding(start = 16.dp).size(34.dp)
        )
        return
    }
    val iconRes = CategoryIcon.ofSubItem(iconKey)
    val bg = Color(
        CategoryCircleIcon.circleColor(
            context, detail.detailType, detail.bx, detail.isNotInclude,
            config.subCategoryTints[detail.itemTypeId] ?: 0
        )
    )
    val tint = Color(
        CategoryCircleIcon.iconColor(
            context, detail.detailType, detail.bx, detail.isNotInclude,
            config.subCategoryTints[detail.itemTypeId] ?: 0
        )
    )
    val painter: Painter = painterResource(iconRes)
    Box(
        Modifier.padding(start = 16.dp).size(34.dp)
            .clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(painter, null, Modifier.size(34.dp).padding(5.dp), tint = tint)
    }
}

/** 图片缩略图（Glide + centerCrop + 错误图兜底，点开大图）。 */
@Composable
private fun PhotoThumb(entry: String, size: androidx.compose.ui.unit.Dp, open: () -> Unit) {
    val context = LocalContext.current
    Box(
        Modifier.size(size).clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = open)
    ) {
        AndroidView(
            factory = { ctx ->
                ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    val model = DetailPhotoStore.resolve(ctx, entry)
                    if (model != null) {
                        Glide.with(ctx).load(model).centerCrop()
                            .error(R.drawable.ic_image_error).into(this)
                    }
                }
            },
            modifier = Modifier.size(size)
        )
    }
}

@Composable
private fun LabelText(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text, modifier,
        color = color, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
    )
}

/** 二级分类名，可按设置加「一级-」前缀（原版 DetailRowRenderer.nameText）。 */
private fun nameText(
    detail: DetailEntity,
    context: android.content.Context,
    settings: Settings
): String {
    val itemName = detail.itemTypeName?.takeIf { it.isNotEmpty() }
        ?: detail.typeName?.takeIf { it.isNotEmpty() }
        ?: context.getString(R.string.new_detail_no_type)
    if (!settings.itemShowType) return itemName
    val typeName = detail.typeName?.takeIf { it.isNotEmpty() } ?: return itemName
    return if (typeName == itemName) itemName else "$typeName-$itemName"
}

/** 行尾账户名（原版 DetailEntity.e 口径：转账/借贷显示「账户→对方账户」）。 */
private fun accountText(detail: DetailEntity, settings: Settings, config: DetailRowConfig): String {
    if (!settings.itemShowAccount) return ""
    val first = config.accountNames[detail.accountId].orEmpty()
    val second = config.accountNames[detail.account2Id].orEmpty()
    return if (detail.detailType == DetailEntity.TYPE_TRANSFER ||
        detail.detailType == DetailEntity.TYPE_BORROW
    ) {
        if (first.isNotEmpty() && second.isNotEmpty()) "$first→$second" else first.ifEmpty { second }
    } else {
        first
    }
}

/** 第二行（原版 DetailRowRenderer.secondLine）：时间 → 角色 → 商家 → 地址 → 备注。 */
private fun secondLine(detail: DetailEntity, settings: Settings, config: DetailRowConfig): String {
    val parts = ArrayList<String>(5)
    when {
        settings.showTime && config.showDate ->
            parts.add(DetailFormat.dayText(detail.time, settings.shortDateFormat) + " " + DetailFormat.clockText(detail.time))
        settings.showTime -> parts.add(DetailFormat.clockText(detail.time))
        config.showDate -> parts.add(DetailFormat.dateText(detail.time))
        else -> parts.add(DetailFormat.dayText(detail.time, settings.shortDateFormat))
    }
    if (settings.itemShowMember && settings.showMember &&
        (detail.detailType == DetailEntity.TYPE_SPEEDING || detail.detailType == DetailEntity.TYPE_INCOME)
    ) {
        val memberText = detail.memberIds
            .mapNotNull { MemberNamesCache.get()[it] }
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
        if (memberText.isNotEmpty()) parts.add(memberText)
    }
    if (settings.itemShowShop && !settings.hideShop) {
        detail.shopName?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
    }
    if (detail.locationId > 0L) {
        val addressMap = config.locationAddresses.ifEmpty { LocationAddressCache.get() }
        val address = addressMap[detail.locationId]
        if (!address.isNullOrEmpty()) parts.add(address)
    }
    if (settings.itemShowRemark && !settings.itemRemarkSingle) {
        val remark = detail.remark?.replace("\n", " ")?.trim().orEmpty()
        if (remark.isNotEmpty()) parts.add(remark)
    }
    return parts.joinToString(" · ")
}
