package dev.shoreninth.rine.ui

import android.view.ViewGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.recyclerview.widget.RecyclerView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R

class LedgerHolder(parent: ViewGroup) : RecyclerView.ViewHolder(ComposeView(parent.context).apply {
    layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
}) {
    fun bind(content: @Composable () -> Unit) {
        (itemView as ComposeView).setContent { LedgerTheme { content() } }
    }
}

@Composable
internal fun AmountLabel(value: String, modifier: Modifier = Modifier, size: TextUnit = 17.sp,
    color: Color = MaterialTheme.colorScheme.onSurface, align: TextAlign = TextAlign.Start) {
    BasicText(value, modifier, maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = TextStyle(color = color, fontWeight = FontWeight.SemiBold, textAlign = align),
        autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = size))
}

@Composable
internal fun LedgerGroup(title: String, count: Int, expanded: Boolean, amount: String = "", onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
        .heightIn(min = 46.dp).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, modifier = Modifier.widthIn(max = 140.dp), color = colors.onSurface, fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(count.toString(), Modifier.background(colors.primary.copy(.09f), CircleShape)
            .padding(horizontal = 7.dp, vertical = 2.dp), color = colors.primary, fontSize = 12.sp)
        AmountLabel(amount, Modifier.weight(1f), 15.sp, colors.onSurfaceVariant, TextAlign.End)
        Icon(painterResource(if (expanded) R.drawable.ic_ui_down else R.drawable.ic_ui_arrow),
            if (expanded) "收起" else "展开", Modifier.size(16.dp), tint = colors.onSurfaceVariant)
    }
}
