package dev.shoreninth.rine.detail

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.showLedgerMessage
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * 回收站「已删除明细」页（原版 setting/recycle/RecycleForDetailActivity）。
 *
 * MD3E 化：迁移 [LedgerPage] + Compose `LazyColumn` / [DetailRow]，
 * 删除 `RecycleDetailAdapter`（`recycle_list_activity.xml` 仍被 extra/ 与 transfer/ 复用）。
 * 数据：DetailDao.observeRecycleBin(bookId)（isDelete = 1）
 * 还原：DetailDao.restore(id)；彻底删除：DetailDao.deleteForever(id)
 */
class RecycleActivity : LedgerPage() {

    private var bookId: Long = 0L

    private var rows by mutableStateOf<List<DetailEntity>>(emptyList())
    private var selected by mutableStateOf<Set<Long>>(emptySet())
    private var accountNames by mutableStateOf<Map<Long, String>>(emptyMap())
    private var subCategoryIcons by mutableStateOf<Map<Long, String?>>(emptyMap())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bookId = Settings.get(this).currentBookId
        lifecycleScope.launch {
            val db = AppDatabase.get(this@RecycleActivity)
            if (bookId <= 0L) {
                bookId = db.accountBookDao().all().firstOrNull()?.id ?: 1L
            }
            accountNames = db.accountDao().all().associate { it.id to it.name }
            subCategoryIcons = db.subCategoryDao().all().associate { it.id to it.icon }
            db.detailDao().observeRecycleBin(bookId).collect { list ->
                rows = list
                val ids = list.map { it.id }.toSet()
                selected = selected.intersect(ids)
            }
        }
    }

    @Composable
    override fun Content() {
        Page(
            title = stringResource(R.string.recycle_label_detail),
            bottomBar = { BottomBar() }
        ) {
            if (rows.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.recycle_empty_tip),
                        Modifier.fillMaxWidth().padding(vertical = 96.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center
                    )
                }
                return@Page
            }
            val config = DetailRowConfig(
                showDate = true,
                accountNames = accountNames,
                subCategoryIcons = subCategoryIcons
            )
            items(rows, key = { it.id }) { detail ->
                DetailRow(
                    detail = detail,
                    config = config,
                    selectable = true,
                    checked = detail.id in selected,
                    cornerFirst = true,
                    cornerLast = true,
                    onClick = { toggle(detail.id) },
                    onLongClick = { toggle(detail.id) }
                )
            }
        }
    }

    @Composable
    private fun BottomBar() {
        val enabled = selected.isNotEmpty()
        val colors = MaterialTheme.colorScheme
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = rows.isNotEmpty() && selected.size == rows.size,
                    onCheckedChange = { checked ->
                        selected = if (checked) rows.map { it.id }.toSet() else emptySet()
                    }
                )
                Text(
                    stringResource(R.string.action_select_all),
                    color = colors.onSurface, fontSize = 14.sp
                )
            }
            Spacer(Modifier.weight(1f))
            OutlinedButton(enabled = enabled, onClick = { confirmDelete() }) {
                Text(stringResource(R.string.recycle_delete))
            }
            Spacer(Modifier.width(4.dp))
            Button(enabled = enabled, onClick = { confirmRestore() }) {
                Text(stringResource(R.string.recycle_rollback))
            }
        }
    }

    private fun toggle(id: Long) {
        selected = if (id in selected) selected - id else selected + id
    }

    /** 还原选中明细（原版 recycle_rollback_msg → recycle_rollback_success）。 */
    private fun confirmRestore() {
        val details = rows.filter { it.id in selected }
        if (details.isEmpty()) return
        showLedgerMessage(getText(R.string.recycle_rollback), getText(R.string.recycle_rollback_msg)) {
            lifecycleScope.launch {
                val dao = AppDatabase.get(this@RecycleActivity).detailDao()
                details.forEach { dao.restore(it.id) }
                selected = emptySet()
                toast(getString(R.string.recycle_rollback_success))
            }
        }
    }

    /** 彻底删除选中明细（不可恢复）。 */
    private fun confirmDelete() {
        val details = rows.filter { it.id in selected }
        if (details.isEmpty()) return
        showLedgerMessage(getText(R.string.recycle_delete), getText(R.string.recycle_delete_msg)) {
            lifecycleScope.launch {
                val dao = AppDatabase.get(this@RecycleActivity).detailDao()
                details.forEach { dao.deleteForever(it.id) }
                selected = emptySet()
                toast(getString(R.string.recycle_delete_success))
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        /** 回收站（已删除明细）入口。 */
        fun start(context: Context) {
            val intent = Intent(context, RecycleActivity::class.java)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
