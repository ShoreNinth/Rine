package dev.shoreninth.rine.ui

import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.bumptech.glide.Glide
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.extra.ExtraBookCover

/** 静态浅色品牌色板（与 res/values/colors.xml 的 md_theme_* 保持 1:1 一致）。 */
private val RineLightColorScheme = lightColorScheme(
    primary = Color(0xFF1766E9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCEAFF),
    onPrimaryContainer = Color(0xFF153E86),
    inversePrimary = Color(0xFFA0CAFD),
    secondary = Color(0xFF535F70),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD6E4F7),
    onSecondaryContainer = Color(0xFF3B4858),
    tertiary = Color(0xFF6A5778),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDFECFF),
    onTertiaryContainer = Color(0xFF254D80),
    background = Color(0xFFF3F5F9),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFF3F5F9),
    onSurface = Color(0xFF16213A),
    surfaceVariant = Color(0xFFDFE2EB),
    onSurfaceVariant = Color(0xFF59647A),
    surfaceTint = Color(0xFF1766E9),
    inverseSurface = Color(0xFF2E3135),
    inverseOnSurface = Color(0xFFEFF0F7),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    outline = Color(0xFF73777F),
    outlineVariant = Color(0xFFC3C7CF),
    surfaceBright = Color(0xFFF8F9FF),
    surfaceDim = Color(0xFFD8DAE0),
    surfaceContainer = Color(0xFFEAF0F8),
    surfaceContainerHigh = Color(0xFFE2E9F4),
    surfaceContainerHighest = Color(0xFFDBE4F0),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    primaryFixed = Color(0xFFD1E4FF),
    primaryFixedDim = Color(0xFFA0CAFD),
    onPrimaryFixed = Color(0xFF001D36),
    onPrimaryFixedVariant = Color(0xFF184974),
    secondaryFixed = Color(0xFFD6E4F7),
    secondaryFixedDim = Color(0xFFBAC8DB),
    onSecondaryFixed = Color(0xFF0F1C2B),
    onSecondaryFixedVariant = Color(0xFF3B4858),
    tertiaryFixed = Color(0xFFF2DAFF),
    tertiaryFixedDim = Color(0xFFD6BEE5),
    onTertiaryFixed = Color(0xFF251432),
    onTertiaryFixedVariant = Color(0xFF52405F)
)

/** 静态深色品牌色板（与 res/values-night/colors.xml 的 md_theme_* 保持 1:1 一致）。 */
private val RineDarkColorScheme = darkColorScheme(
    primary = Color(0xFF96BCFF),
    onPrimary = Color(0xFF003258),
    primaryContainer = Color(0xFF1E407A),
    onPrimaryContainer = Color(0xFFD5E5FF),
    inversePrimary = Color(0xFF35618E),
    secondary = Color(0xFFBAC8DB),
    onSecondary = Color(0xFF253140),
    secondaryContainer = Color(0xFF3B4858),
    onSecondaryContainer = Color(0xFFD6E4F7),
    tertiary = Color(0xFFD6BEE5),
    onTertiary = Color(0xFF3B2948),
    tertiaryContainer = Color(0xFF263E62),
    onTertiaryContainer = Color(0xFFC9E1FF),
    background = Color(0xFF0C1019),
    onBackground = Color(0xFFE1E2E8),
    surface = Color(0xFF0C1019),
    onSurface = Color(0xFFF1F5FF),
    surfaceVariant = Color(0xFF42474E),
    onSurfaceVariant = Color(0xFFB1BDD6),
    surfaceTint = Color(0xFF96BCFF),
    inverseSurface = Color(0xFFE1E2E8),
    inverseOnSurface = Color(0xFF2E3135),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF8D9199),
    outlineVariant = Color(0xFF42474E),
    surfaceBright = Color(0xFF36393E),
    surfaceDim = Color(0xFF101418),
    surfaceContainer = Color(0xFF202738),
    surfaceContainerHigh = Color(0xFF293244),
    surfaceContainerHighest = Color(0xFF303B50),
    surfaceContainerLow = Color(0xFF191F2C),
    surfaceContainerLowest = Color(0xFF0B0E13),
    primaryFixed = Color(0xFFD1E4FF),
    primaryFixedDim = Color(0xFFA0CAFD),
    onPrimaryFixed = Color(0xFF001D36),
    onPrimaryFixedVariant = Color(0xFF184974),
    secondaryFixed = Color(0xFFD6E4F7),
    secondaryFixedDim = Color(0xFFBAC8DB),
    onSecondaryFixed = Color(0xFF0F1C2B),
    onSecondaryFixedVariant = Color(0xFF3B4858),
    tertiaryFixed = Color(0xFFF2DAFF),
    tertiaryFixedDim = Color(0xFFD6BEE5),
    onTertiaryFixed = Color(0xFF251432),
    onTertiaryFixedVariant = Color(0xFF52405F)
)

/** 主题入口：MD3E 主题（动态取色 + Rine 品牌静态深浅色板 + Expressive 动效）。 */
@Composable
fun LedgerTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()
    val useDynamic = !LocalInspectionMode.current &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        Settings.get(context).dynamicTheme
    val colorScheme = when {
        useDynamic -> if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> RineDarkColorScheme
        else -> RineLightColorScheme
    }
    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        content = content
    )
}

fun ComposeView.ledgerContent(content: @Composable () -> Unit) {
    setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
    setContent { LedgerTheme { content() } }
}

@Composable
fun RoundAction(icon: Int, label: String, action: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = action),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(icon), label, Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun BookHeader(book: String, onMenu: () -> Unit, onBook: () -> Unit, onSearch: () -> Unit, onBackup: () -> Unit) {
    LedgerHeader(book, onMenu, onBook) {
        RoundAction(R.drawable.ic_ui_search, "搜索账单", onSearch)
        RoundAction(R.drawable.ic_ui_cloud, "备份与恢复", onBackup)
    }
}

@Composable
internal fun LedgerHeader(
    title: String,
    onNavigate: () -> Unit,
    onBook: (() -> Unit)?,
    back: Boolean = false,
    showDropdown: Boolean = onBook != null,
    actions: @Composable RowScope.() -> Unit
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        if (back) RoundAction(R.drawable.ic_ui_back, "返回", onNavigate)
        else RoundAction(R.drawable.ic_ui_menu, "打开菜单", onNavigate)
        val selectBook = if (onBook == null) Modifier else Modifier.clickable(onClick = onBook)
        Row(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).then(selectBook)
            .padding(horizontal = 3.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                style = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold),
                autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 23.sp))
            if (showDropdown) {
                Icon(painterResource(R.drawable.ic_ui_down), null, Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurface)
            }
        }
        actions()
    }
}

@Composable
internal fun AccountHeader(onMenu: () -> Unit, onBook: (() -> Unit)?, onAction: (Int) -> Unit) {
    LedgerHeader(stringResource(R.string.menu_account), onMenu, onBook) {
        RoundAction(R.drawable.ic_ui_add, stringResource(R.string.account_add)) { onAction(R.id.action_add) }
        RoundAction(R.drawable.ic_ui_pie, stringResource(R.string.account_action_show_chart)) { onAction(R.id.action_chart) }
        var expanded by remember { mutableStateOf(false) }
        Box {
            RoundAction(R.drawable.ic_ui_more, "更多账户操作") { expanded = true }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                val items = listOf(
                    R.string.account_sort_search to R.id.action_search,
                    R.string.account_hidden_menu to R.id.action_show_hidden,
                    R.string.account_sort_manage to R.id.action_sort_manage,
                    R.string.account_sort_expand to R.id.action_expand
                )
                items.forEach { (label, action) ->
                    DropdownMenuItem(
                        text = { Text(stringResource(label)) },
                        onClick = {
                            expanded = false
                            onAction(action)
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun BookArtwork(cover: String?, modifier: Modifier, fallback: Int = R.drawable.rine_azure) {
    AndroidView(factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP } },
        update = { image ->
            val art = ExtraBookCover.artwork(cover, fallback)
            if (art == null) ExtraBookCover.load(image.context, cover, image)
            else Glide.with(image).load(art).centerCrop().into(image)
        }, modifier = modifier)
}

/** 金额始终绘制在封面渐变遮罩之上。 */
@Composable
fun BalanceCard(
    amounts: List<Pair<String, String>>,
    hidden: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    cover: String? = null,
    darkText: Boolean = !isSystemInDarkTheme(),
    artwork: Int = R.drawable.rine_azure
) {
    val light = darkText
    val text = if (light) Color(0xFF0C2551) else Color.White
    val glass = if (light) Color(0xFFF6FCFF) else Color(0xFF0C1C3E)
    val overlay = if (light) Color(0xFFE5F1FF) else Color(0xFF0D1B3F)
    val shape = RoundedCornerShape(23.dp)
    Box(Modifier.fillMaxWidth().clip(shape).border(1.dp, Color.White.copy(if (light) .65f else .18f), shape)
        .clickable(onClick = onOpen)) {
        Box(Modifier.matchParentSize().background(overlay)) {
            BookArtwork(cover, Modifier.fillMaxSize(), artwork)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(
                overlay.copy(if (light) .71f else .97f), overlay.copy(if (light) .32f else .82f),
                overlay.copy(if (light) .03f else .35f)))))
        }
        Column(Modifier.padding(start = 11.dp, end = 11.dp, top = 2.dp, bottom = 10.dp)) {
            val primary = amounts.getOrElse(0) { "" to "" }
            Row(Modifier.padding(start = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(primary.first, color = text.copy(.80f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Box(Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onToggle), Alignment.Center) {
                    Icon(painterResource(if (hidden) R.drawable.ic_ui_eye_off else R.drawable.ic_ui_eye),
                        if (hidden) "显示金额" else "隐藏金额", Modifier.size(19.dp), tint = text.copy(.77f))
                }
            }
            val value = primary.second
            Text(value, Modifier.padding(start = 8.dp, bottom = 9.dp), color = text,
                fontSize = when { value.length > 14 -> 22.sp; value.length > 10 -> 27.sp; else -> 33.sp },
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val capsule = RoundedCornerShape(15.dp)
            Row(Modifier.fillMaxWidth()
                .clip(capsule)
                .background(Brush.horizontalGradient(listOf(
                    glass.copy(alpha = if (light) .78f else .56f),
                    glass.copy(alpha = if (light) .50f else .34f)
                )))
                .border(1.dp, Color.White.copy(if (light) .52f else .15f), capsule)
                .padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                for (index in 1..2) {
                    if (index == 2) Spacer(Modifier.height(24.dp).width(1.dp).background(text.copy(.13f)))
                    val amount = amounts.getOrElse(index) { "" to "" }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(amount.first, color = text.copy(.75f), fontSize = 12.sp)
                        Text(amount.second, color = text, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, fontSize = if (amount.second.length > 11) 13.sp else 17.sp,
                            fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun FirstEntry(onCreate: () -> Unit, onImport: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onCreate).padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Image(painterResource(R.drawable.rine_logo), null, Modifier.size(46.dp))
            Column(Modifier.weight(1f)) {
                Text("记下第一笔", color = colors.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Text("记录收入、支出或转账", color = colors.onSurfaceVariant, fontSize = 14.sp)
            }
            Icon(painterResource(R.drawable.ic_ui_arrow), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        }
        Spacer(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(colors.onSurface.copy(.07f)))
        Row(Modifier.fillMaxWidth().clickable(onClick = onImport).padding(horizontal = 18.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(painterResource(R.drawable.ic_ui_archive), null, Modifier.size(21.dp), tint = colors.primary)
            Text("导入账单", fontSize = 16.sp, color = colors.primary, modifier = Modifier.weight(1f))
            Icon(painterResource(R.drawable.ic_ui_arrow), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        }
    }
}
