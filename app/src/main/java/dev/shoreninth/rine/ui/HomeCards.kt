package dev.shoreninth.rine.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R

@Composable
internal fun BackupPrompt(onOpen: () -> Unit) {
    LedgerNotice("自动备份未开启", icon = R.drawable.ic_ui_cloud, action = "去设置", onOpen = onOpen)
}

@Composable
internal fun TodayCard(
    date: String, count: Int, income: String, expense: String,
    incomeColor: Color, expenseColor: Color, onOpen: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surfaceContainer)
        .clickable(onClick = onOpen).padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).background(colors.primary.copy(.11f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_ui_calendar), "打开日历", Modifier.size(22.dp), tint = colors.primary)
        }
        Column(Modifier.padding(start = 9.dp, end = 8.dp)) {
            Text("今天 · $count 笔", color = colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(date, color = colors.onSurfaceVariant, fontSize = 12.sp)
        }
        Spacer(Modifier.size(1.dp, 30.dp).background(colors.onSurface.copy(.09f)))
        TodayAmount("收入", income, incomeColor)
        TodayAmount("支出", expense, expenseColor)
        Icon(painterResource(R.drawable.ic_ui_arrow), null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
    }
}

@Composable
private fun RowScope.TodayAmount(label: String, value: String, color: Color) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.weight(1f).padding(start = 10.dp)) {
        Text(label, fontSize = 12.sp, color = colors.onSurfaceVariant)
        BasicText(value, maxLines = 1, style = TextStyle(color = color, fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold, lineHeight = 21.sp),
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 16.sp))
    }
}

@Composable
internal fun RecentHeader(onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = 48.dp)
        .padding(start = 6.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("最近明细", Modifier.weight(1f), color = colors.onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("全部明细", fontSize = 13.sp, color = colors.onSurfaceVariant)
        Icon(painterResource(R.drawable.ic_ui_arrow), null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
    }
}
