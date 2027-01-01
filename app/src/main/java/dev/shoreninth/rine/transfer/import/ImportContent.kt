package dev.shoreninth.rine.transfer.import

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SmallTitle
import dev.shoreninth.rine.ui.SwitchPreference

private val sources = listOf(ImportSource.WECHAT, ImportSource.ALIPAY, ImportSource.LCH,
    ImportSource.XXJZ, ImportSource.OTHER, ImportSource.CUSTOM)

@Composable
internal fun ImportContent(
    source: ImportSource,
    onSource: (ImportSource) -> Unit,
    bookName: String,
    onlyIncomeExpense: Boolean,
    onFilter: (Boolean) -> Unit,
    externalName: String?,
    parsing: Boolean,
    onBook: () -> Unit,
    onImport: () -> Unit,
    onTemplate: () -> Unit,
    onManage: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val isBackup = source == ImportSource.LCH
    val group = Modifier.padding(horizontal = 14.dp).fillMaxWidth()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            SmallTitle("账单来源")
            LedgerCard(group) {
                Column(Modifier.selectableGroup().padding(6.dp)) {
                    for (item in sources) {
                        SourceRow(item, item == source, !parsing) { onSource(item) }
                    }
                }
            }
        }
        item {
            Text(stringResource(source.tipRes), group.padding(horizontal = 7.dp, vertical = 13.dp),
                color = colors.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp)
            if (!isBackup) {
                if (externalName != null) {
                    Text(stringResource(R.string.import_uri_tip, externalName), group.padding(bottom = 10.dp),
                        color = colors.primary, fontSize = 15.sp)
                }
                LedgerCard(group) {
                    ArrowPreference(title = "导入至", summary = bookName, enabled = !parsing, onClick = onBook)
                    if (source == ImportSource.WECHAT || source == ImportSource.ALIPAY) {
                        SwitchPreference(title = stringResource(R.string.import_only_type), checked = onlyIncomeExpense,
                            enabled = !parsing, onCheckedChange = onFilter)
                    }
                    if (source == ImportSource.CUSTOM) {
                        ArrowPreference(title = stringResource(R.string.import_get_file), enabled = !parsing,
                            onClick = onTemplate)
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
            Button(onClick = onImport, modifier = group, enabled = !parsing) {
                Text(stringResource(source.buttonRes), fontWeight = FontWeight.SemiBold)
            }
            LedgerCard(group.padding(top = 14.dp)) {
                ArrowPreference(title = stringResource(R.string.import_manage_title), onClick = onManage)
            }
        }
    }
}

@Composable
private fun SourceRow(source: ImportSource, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val (icon, tint) = when (source) {
        ImportSource.WECHAT -> R.drawable.ic_ui_chat to Color(0xFF15AA68)
        ImportSource.ALIPAY -> R.drawable.ic_ui_wallet to Color(0xFF2889FC)
        ImportSource.LCH -> R.drawable.ic_ui_archive to Color(0xFF5968EA)
        ImportSource.XXJZ -> R.drawable.ic_ui_sheet to Color(0xFF13A49D)
        ImportSource.OTHER -> R.drawable.ic_ui_book to Color(0xFFF08B32)
        ImportSource.CUSTOM -> R.drawable.ic_ui_template to Color(0xFF8F6ADE)
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(if (selected) colors.primary.copy(alpha = 0.10f) else Color.Transparent)
        .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(33.dp).background(tint, RoundedCornerShape(11.dp)), Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(21.dp), tint = Color.White)
        }
        Text(stringResource(source.titleRes), Modifier.weight(1f), fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) colors.primary else colors.onSurface)
        if (selected) Icon(painterResource(R.drawable.ic_ui_check), null, Modifier.size(24.dp), tint = colors.primary)
    }
}
