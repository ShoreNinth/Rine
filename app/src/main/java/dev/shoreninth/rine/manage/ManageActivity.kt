package dev.shoreninth.rine.manage

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.databinding.DetailTypeManageActivityBinding
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerNotice
import dev.shoreninth.rine.ui.PickerSearch
import dev.shoreninth.rine.ui.chooseOne
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme

/** 列表复用设置页的导航与搜索框，保留 RecyclerView 的长按排序及分组选择。 */
abstract class ManageActivity : LedgerPage() {
    protected val binding by lazy { DetailTypeManageActivityBinding.inflate(layoutInflater) }
    protected var pageTitle by mutableStateOf("")
    protected var transferTip by mutableStateOf<String?>(null)
    protected var batchMode by mutableStateOf(false)
    protected open val pageActions: List<Pair<String, () -> Unit>> get() = emptyList()
    protected open val searchable: Boolean get() = true
    private var searching by mutableStateOf(false)
    private var query by mutableStateOf("")
    protected val keyword: String get() = query.trim()

    protected open fun applyFilter() = Unit
    protected open fun exitMode() = Unit

    private fun toggleSearch() {
        searching = !searching
        if (!searching) {
            query = ""
            applyFilter()
        }
    }

    @Composable
    final override fun Content() {
        val choosing = batchMode || transferTip != null
        BackHandler(enabled = choosing || searching) {
            if (choosing) exitMode() else toggleSearch()
        }
        ListPage(pageTitle, actions = {
            if (searchable) {
                IconButton(onClick = ::toggleSearch) {
                    Icon(painterResource(R.drawable.ic_ui_search), if (searching) "关闭搜索" else "搜索",
                        Modifier.size(23.dp), tint = MaterialTheme.colorScheme.onSurface)
                }
            }
            val options = pageActions
            if (options.isNotEmpty()) {
                IconButton(onClick = {
                    chooseOne("更多操作", options.map { it.first }, -1) { options[it].second() }
                }) {
                    Icon(painterResource(R.drawable.ic_ui_more), "更多操作", Modifier.size(23.dp),
                        tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }) {
            if (searching) {
                val focus = remember { FocusRequester() }
                PickerSearch(pageTitle.removeSuffix("管理"), query, Modifier.focusRequester(focus)) {
                    query = it
                    applyFilter()
                }
                LaunchedEffect(focus) { focus.requestFocus() }
            }
            transferTip?.let { LedgerNotice(it, Modifier.padding(bottom = 10.dp)) }
            AndroidView(factory = { binding.root }, modifier = Modifier.fillMaxWidth().weight(1f))
        }
    }
}
