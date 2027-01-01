package dev.shoreninth.rine.main.entry

import android.widget.ImageView
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import dev.shoreninth.rine.account.AccountTypes
import dev.shoreninth.rine.core.util.AccountIconBinder
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.detail.extra.ComboSplitter
import dev.shoreninth.rine.extra.ExtraAccountTypes
import dev.shoreninth.rine.ui.*
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R

private const val KEY_STYLE = "account_style"
private const val KEY_BALANCE = "account_select_show_amount"

/** 手动记账与自动确认共用的账户选择器，保留单栏、双栏和组合付款。 */
@Composable
internal fun EntryAccounts(
    accounts: List<AccountEntity>,
    currentId: Long,
    total: Double,
    initial: List<MultiAccountEntry>,
    close: () -> Unit,
    onPick: (AccountEntity) -> Unit,
    onCombo: ((List<MultiAccountEntry>) -> Unit)?,
    onAdd: (() -> Unit)? = null,
    allowColumns: Boolean = true,
    emptyText: String = stringResource(R.string.auto_no_account),
    fixedTotal: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val scope = rememberCoroutineScope()
    var showBalance by remember { mutableStateOf(false) }
    var columns by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(emptyMap<Int, Boolean>()) }
    var groupNames by remember { mutableStateOf(emptyMap<Int, String>()) }
    var groupOrder by remember { mutableStateOf(emptyList<Int>()) }
    var query by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableIntStateOf(Int.MIN_VALUE) }
    var multiple by remember { mutableStateOf(onCombo != null && initial.isNotEmpty()) }
    var parts by remember { mutableStateOf(initial.toList()) }
    var editing by remember { mutableStateOf<AccountEntity?>(null) }
    LaunchedEffect(db) {
        showBalance = db.appConfigDao().get(KEY_BALANCE)?.toBoolean() ?: true
        columns = allowColumns && db.appConfigDao().get(KEY_STYLE) == "1"
        expanded = ExtraAccountTypes.loadGroupExpand(db)
        groupNames = ExtraAccountTypes.load(db).associate { it.id.toInt() to it.name }
        groupOrder = ExtraAccountTypes.loadGroupOrder(db)
    }
    val byType = remember(accounts) { accounts.groupBy { if (it.isHide) -1 else it.type } }
    val groups = remember(accounts, groupOrder) {
        ExtraAccountTypes.sortGroups(byType.keys.filter { it != -1 }, groupOrder) + listOfNotNull((-1).takeIf { it in byType })
    }
    fun groupName(type: Int) = if (type == -1) context.getString(R.string.account_hidden)
        else groupNames[type] ?: AccountTypes.nameOf(context, type)
    fun update(items: List<MultiAccountEntry>) {
        parts = items
        onCombo?.invoke(items)
    }
    val edit = editing
    if (edit != null) {
        val other = parts.filterNot { it.accountId == edit.id }
        val amount = parts.firstOrNull { it.accountId == edit.id }?.amount
            ?: if (other.isEmpty() && !fixedTotal) 0.0 else (total - ComboSplitter.sum(other)).coerceAtLeast(0.0)
        AmountPanel(edit.name, amount, { editing = null }, allowZero = !fixedTotal) { value ->
            val replacement = MultiAccountEntry(edit.id, value)
            update(if (parts.size == other.size) parts + replacement
                else parts.map { if (it.accountId == edit.id) replacement else it })
        }
        return
    }
    val currentGroup = selectedGroup.takeIf { it in groups } ?: groups.firstOrNull()
    val twoPane = columns && query.isBlank() && groups.size > 1
    val visible = when {
        query.isNotBlank() -> accounts.filter { it.name.contains(query.trim(), true) }
        twoPane -> byType[currentGroup].orEmpty()
        else -> accounts
    }
    PickerPanel("账户", close, closeLabel = if (onCombo == null) "取消" else "关闭", actions = {
        RoundAction(if (showBalance) R.drawable.ic_ui_eye_off else R.drawable.ic_ui_eye,
            if (showBalance) "隐藏余额" else "显示余额") {
            showBalance = !showBalance
            scope.launch { db.appConfigDao().put(AppConfigEntity(key = KEY_BALANCE, value = showBalance.toString())) }
        }
        if (allowColumns && groups.size > 1) RoundAction(R.drawable.ic_ui_grid, "切换列表样式") {
            columns = !columns
            scope.launch { db.appConfigDao().put(AppConfigEntity(key = KEY_STYLE, value = if (columns) "1" else "0")) }
        }
        if (onAdd != null) RoundAction(R.drawable.ic_ui_add, "添加账户") { close(); onAdd() }
    }) {
        if (onCombo != null) {
            LedgerSegments(listOf("单选", "组合"), if (multiple) 1 else 0, Modifier.padding(bottom = 10.dp)) {
                // 选定新账户时再替换组合，切换标签不会清零金额。
                multiple = it == 1
            }
        }
        PickerSearch("账户", query) { query = it }
        if (multiple) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (parts.isEmpty()) Text(stringResource(R.string.account_multi_none), Modifier.padding(8.dp),
                    fontSize = 13.sp, color = colors.onSurfaceVariant)
                parts.forEach { part ->
                    val name = accounts.firstOrNull { it.id == part.accountId }?.name.orEmpty()
                    PickerChip(name + " " + AmountUtils.display(part.amount, false) + " ×", true) { update(parts - part) }
                }
            }
        }
        Row(Modifier.weight(1f, fill = false).heightIn(max = 395.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (twoPane) LazyColumn(Modifier.width(94.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(groups) { type ->
                    PickerChip(groupName(type), type == currentGroup, Modifier.fillMaxWidth()) { selectedGroup = type }
                }
            }
            LazyColumn(Modifier.weight(1f)) {
                if (visible.isEmpty()) item {
                    Text(if (query.isBlank()) emptyText else "没有匹配项", Modifier.fillMaxWidth()
                        .clickable(enabled = onAdd != null) { close(); onAdd?.invoke() }.padding(18.dp),
                        color = colors.onSurfaceVariant, fontSize = 15.sp)
                }
                val separated = query.isBlank() && !twoPane
                val sections = if (separated) groups else listOf(Int.MIN_VALUE)
                sections.forEach { type ->
                    val rows = if (separated) byType[type].orEmpty() else visible
                    val open = !separated || (expanded[type] ?: (type != -1 || groups.size == 1))
                    if (separated) item {
                        val amount = if (showBalance) AmountUtils.display(rows.filter { it.isRecordNetAssets }.sumOf { it.balance }, false) else ""
                        LedgerGroup(groupName(type), rows.size, open, amount) {
                            expanded = expanded + (type to !open)
                            scope.launch { ExtraAccountTypes.saveGroupExpand(db, expanded) }
                        }
                    }
                    if (open) items(rows, key = { it.id }) { account ->
                        val checked = if (multiple) parts.any { it.accountId == account.id }
                            else parts.isEmpty() && currentId == account.id
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(17.dp))
                            .background(if (checked) colors.primary.copy(.09f) else colors.surfaceContainer)
                            .clickable {
                                if (multiple) editing = account else { close(); onPick(account) }
                            }.padding(13.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            AndroidView(factory = { ImageView(it) }, modifier = Modifier.size(30.dp),
                                update = { AccountIconBinder.bind(it, account) })
                            Text(account.name, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Medium,
                                color = if (checked) colors.primary else colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (showBalance) AmountLabel(AmountUtils.display(account.balance, false),
                                Modifier.widthIn(max = if (twoPane) 85.dp else 135.dp), 14.sp)
                            if (checked) Icon(painterResource(R.drawable.ic_ui_check), "已选择", Modifier.size(19.dp), tint = colors.primary)
                        }
                    }
                }
            }
        }
        if (multiple) PickerConfirm("完成", close)
    }
}
