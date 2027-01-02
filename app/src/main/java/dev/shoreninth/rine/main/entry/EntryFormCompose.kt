package dev.shoreninth.rine.main.entry

import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AccountIconBinder
import dev.shoreninth.rine.core.util.CategoryIcon
import dev.shoreninth.rine.core.util.CategoryIconBinder
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.extra.ExtraAccountIcons

/** 记一笔功能 chip 的 Compose 描述（顺序来自 ConfigEntity.detailAction）。 */
internal data class EntryChipSpec(
    val key: Int,
    val text: String,
    val selected: Boolean,
    val order: Int,
    val onClick: () -> Unit
)

/** 记一笔表单的 Compose 快照；由 DetailCreateFragment.render() 统一生成。 */
internal data class EntryFormState(
    val typeName: String,
    val typeIcon: String?,
    val canChangeType: Boolean,
    val onTypeClick: () -> Unit,
    val amountText: String,
    val amountColor: Color,
    val onAmountClick: () -> Unit,
    val currencyText: String?,
    val accountTitle: String,
    val multiText: String?,
    val accountName: String,
    val accountIcon: AccountEntity?,
    val account2Name: String,
    val account2Icon: AccountEntity?,
    val twoAccounts: Boolean,
    val swapAccounts: Boolean,
    val onAccountClick: () -> Unit,
    val onAccount2Click: () -> Unit,
    val onSwapAccounts: () -> Unit,
    val remark: String,
    val remarkHint: String,
    val photoBadge: String,
    val onRemarkClick: () -> Unit,
    val onCameraClick: () -> Unit,
    val onPhotoClick: () -> Unit,
    val chips: List<EntryChipSpec>,
    val moreChips: List<EntryChipSpec>,
    val showMoreChips: Boolean,
    val locationText: String?,
    val onLocationClick: () -> Unit,
    val commonTypes: List<CommonTypeItem>,
    val selectedTypeId: Long,
    val selectedItemTypeId: Long,
    val columns: Int,
    val onTypeItemClick: (CommonTypeItem) -> Unit
)

/** 用 Compose 替换 detail_create_fragment.xml + ExpandAllGridView + DetailActionChipGroup。 */
@Composable
internal fun EntryForm(state: EntryFormState) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(colors.surface)) {
        // 顶部当前分类 + 金额栏固定显示，不随下方表单滚动被裁切
        HeaderRow(state)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(bottom = 8.dp)
        ) {
            CategoryGrid(state)
            if (state.twoAccounts) TwoAccountRows(state) else SingleAccountRow(state)
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.5f))
            RemarkRow(state)
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.5f))
            EntryChipRow(state.chips, topPadding = 8.dp)
            if (state.showMoreChips) EntryChipRow(state.moreChips, topPadding = 6.dp)
            state.locationText?.let { location ->
                TextButton(
                    onClick = state.onLocationClick,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Icon(
                        painterResource(R.drawable.ic_location), null,
                        Modifier.size(16.dp), tint = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        location, color = colors.onSurfaceVariant, fontSize = 12.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderRow(state: EntryFormState) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 70.dp).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(14.dp))
                .background(colors.surfaceContainerHigh)
                .clickable(enabled = state.canChangeType, onClick = state.onTypeClick)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                EntryCategoryIcon(
                    icon = state.typeIcon,
                    name = state.typeName,
                    tint = colors.primary,
                    modifier = Modifier.size(26.dp).padding(4.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                state.typeName,
                Modifier.widthIn(max = 114.dp),
                color = colors.onSurface,
                fontSize = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (state.canChangeType) {
                Icon(
                    painterResource(R.drawable.ic_ui_arrow), null,
                    Modifier.size(16.dp), tint = colors.onSurfaceVariant
                )
            }
        }
        Column(
            Modifier.weight(1f).clickable(onClick = state.onAmountClick),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                state.amountText,
                color = state.amountColor,
                fontSize = 33.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            state.currencyText?.let {
                Text(it, color = state.amountColor, fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}

/** 常用分类格子：按 categoryColumns 分列，选中态用主色胶囊。 */
@Composable
private fun CategoryGrid(state: EntryFormState) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
        state.commonTypes.chunked(state.columns.coerceAtLeast(1)).forEach { row ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { item ->
                    val selected = item.typeId == state.selectedTypeId &&
                        item.itemTypeId == state.selectedItemTypeId
                    val bg = if (selected) colors.primary else colors.surfaceContainerHigh
                    val fg = if (selected) colors.onPrimary else colors.onSurface
                    val iconTint = if (selected) colors.onPrimary else colors.primary
                    Row(
                        Modifier.weight(1f).heightIn(min = 37.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(bg)
                            .clickable { state.onTypeItemClick(item) }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        EntryCategoryIcon(item.icon, item.displayName, iconTint, Modifier.size(17.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(
                            item.displayName,
                            color = fg,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleAccountRow(state: EntryFormState) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp)
            .clickable(onClick = state.onAccountClick).padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            state.accountTitle,
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            color = colors.onSurface,
            fontSize = 15.sp,
            maxLines = 1
        )
        Spacer(Modifier.weight(1f))
        if (state.multiText == null) {
            EntryAccountIcon(state.accountIcon, Modifier.size(24.dp).padding(end = 4.dp))
        }
        Text(
            state.multiText ?: state.accountName,
            color = if (state.multiText != null) colors.primary else colors.onSurface,
            fontSize = 15.sp,
            maxLines = if (state.multiText == null) 1 else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TwoAccountRows(state: EntryFormState) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.weight(1f).clickable(onClick = state.onAccountClick)
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.multiText == null) {
                EntryAccountIcon(state.accountIcon, Modifier.size(24.dp).padding(end = 4.dp))
            }
            Text(
                state.multiText ?: state.accountName,
                color = if (state.multiText != null) colors.primary else colors.onSurface,
                fontSize = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            Modifier.size(40.dp).clickable(enabled = state.swapAccounts, onClick = state.onSwapAccounts),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painterResource(if (state.swapAccounts) R.drawable.ic_arrow_swap else R.drawable.ic_arrow_transfer),
                null, Modifier.size(20.dp), tint = colors.onSurfaceVariant
            )
        }
        Row(
            Modifier.weight(1f).clickable(onClick = state.onAccount2Click)
                .padding(end = 16.dp, top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            EntryAccountIcon(state.account2Icon, Modifier.size(24.dp).padding(end = 4.dp))
            Text(
                state.account2Name,
                color = colors.onSurface,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RemarkRow(state: EntryFormState) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (state.remark.isEmpty()) state.remarkHint else state.remark,
            Modifier.weight(1f).clickable(onClick = state.onRemarkClick)
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp),
            color = if (state.remark.isEmpty()) colors.onSurfaceVariant else colors.onSurface,
            fontSize = 15.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Box(Modifier.size(54.dp)) {
            Icon(
                painterResource(R.drawable.ic_ui_camera), "添加照片",
                Modifier.align(Alignment.Center).size(22.dp).clickable(onClick = state.onCameraClick),
                tint = colors.onSurfaceVariant
            )
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp)
                    .clip(CircleShape).background(colors.secondary)
                    .clickable(onClick = state.onPhotoClick),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (state.photoBadge == "图片") "图" else state.photoBadge.take(2),
                    color = colors.onSecondary, fontSize = 7.sp, maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun EntryChipRow(specs: List<EntryChipSpec>, topPadding: androidx.compose.ui.unit.Dp) {
    if (specs.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = topPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        specs.forEach { spec ->
            val colors = MaterialTheme.colorScheme
            val bg = if (spec.selected) colors.secondaryContainer else colors.surfaceContainerHigh
            val fg = if (spec.selected) colors.onSecondaryContainer else colors.onSurfaceVariant
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = bg,
                modifier = Modifier.clickable(onClick = spec.onClick)
            ) {
                Text(
                    spec.text,
                    Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    color = fg,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }
    }
}

/** 分类图标：内置图标走 Compose，自定义图片仍用 Glide 绑定（保留功能型库）。 */
@Composable
private fun EntryCategoryIcon(icon: String?, name: String, tint: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val path = CategoryIconBinder.pathOf(icon)
    if (path != null) {
        val round = Settings.get(context).roundCategoryIcon
        AndroidView(
            factory = { ctx ->
                ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                }
            },
            update = { CategoryIconBinder.bind(it, icon, CategoryIcon.of(icon)) },
            modifier = modifier.clip(if (round) CircleShape else RoundedCornerShape(8.dp))
        )
    } else {
        val res = CategoryIcon.ofOrNull(icon) ?: CategoryIcon.ofSubItem(name)
        Icon(painterResource(res), null, modifier, tint = tint)
    }
}

/** 账户图标：内置图标走 Compose，自定义图片仍用 Glide 绑定。 */
@Composable
private fun EntryAccountIcon(account: AccountEntity?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    if (account != null && AccountIconBinder.isImage(account) &&
        AccountIconBinder.resolveImageFile(context, account.icon) != null
    ) {
        val round = Settings.get(context).roundAccountIcon
        AndroidView(
            factory = { ctx ->
                ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                }
            },
            update = { AccountIconBinder.bind(it, account) },
            modifier = modifier.clip(if (round) CircleShape else RoundedCornerShape(8.dp))
        )
    } else {
        Icon(
            painterResource(ExtraAccountIcons.of(context.resources, account)),
            null, modifier, tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
