package dev.shoreninth.rine.widget

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.extra.BookTemplateActivity
import dev.shoreninth.rine.manage.BookManageActivity
import dev.shoreninth.rine.ui.*

object BookSelectSheet {
    fun show(
        context: Context,
        books: List<AccountBookEntity>,
        currentBookId: Long,
        showAllEntry: Boolean = false,
        selectedIds: List<Long> = listOf(currentBookId),
        title: String = "选择账本",
        onSelect: (AccountBookEntity?) -> Unit
    ) {
        context.showLedgerPicker { close ->
            var query by remember { mutableStateOf("") }
            val keyword = query.trim()
            val visible = remember(keyword) { books.filter { it.name.contains(keyword, ignoreCase = true) } }
            val colors = MaterialTheme.colorScheme
            PickerPanel(title, close, actions = {
                PickerLink("管理") {
                    close()
                    context.startActivity(BookManageActivity.create(context, editMode = true))
                }
            }) {
                PickerSearch("账本", query) { query = it }
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 410.dp)
                    .clip(RoundedCornerShape(20.dp)).background(colors.surfaceContainer), contentPadding = PaddingValues(6.dp)) {
                    if (showAllEntry && keyword.isEmpty()) item {
                        BookRow(null, selectedIds.singleOrNull() == -1L) { close(); onSelect(null) }
                    }
                    items(visible, key = { it.id }) { book ->
                        BookRow(book, book.id in selectedIds) { close(); onSelect(book) }
                    }
                    if (visible.isEmpty() && keyword.isNotEmpty()) item {
                        Text("没有匹配的账本", Modifier.padding(16.dp), fontSize = 15.sp, color = colors.onSurfaceVariant)
                    }
                }
                PickerConfirm("创建账本") {
                    close()
                    BookTemplateActivity.start(context, keyword.ifEmpty { null })
                }
            }
        }
    }

    @Composable
    private fun BookRow(book: AccountBookEntity?, checked: Boolean, pick: () -> Unit) {
        val colors = MaterialTheme.colorScheme
        val enabled = book?.disable != true
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).alpha(if (enabled) 1f else .45f)
            .background(if (checked) colors.primary.copy(.09f) else colors.surfaceContainer)
            .semantics { selected = checked }.clickable(enabled = enabled, onClick = pick).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val thumbnail = Modifier.size(62.dp, 40.dp).clip(RoundedCornerShape(11.dp))
            if (book != null) BookArtwork(book.icon, thumbnail)
            else Icon(painterResource(R.drawable.ic_ui_layers), null, thumbnail.background(colors.primary.copy(.09f))
                .padding(8.dp), tint = colors.primary)
            Text(book?.name ?: "全部账本", Modifier.weight(1f), fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (checked) colors.primary else colors.onSurface,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal)
            if (checked) Icon(painterResource(R.drawable.ic_ui_check), "已选择", Modifier.size(22.dp), tint = colors.primary)
        }
    }
}
