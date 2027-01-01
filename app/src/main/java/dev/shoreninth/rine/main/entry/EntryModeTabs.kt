package dev.shoreninth.rine.main.entry

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.ui.LedgerSegments

@Composable
internal fun EntryModeTabs(selectedMode: Int, onSelect: (Int) -> Unit) {
    val tabs = listOf(
        stringResource(R.string.speeding),
        stringResource(R.string.income),
        stringResource(R.string.transfer),
        stringResource(R.string.borrow)
    )
    val icons = listOf(R.drawable.ic_ui_expense, R.drawable.ic_ui_income, R.drawable.ic_ui_swap, R.drawable.ic_ui_loan)
    LedgerSegments(tabs, selectedMode,
        Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp), icons, onSelect)
}
