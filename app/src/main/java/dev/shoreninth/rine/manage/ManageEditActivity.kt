package dev.shoreninth.rine.manage

import android.os.Bundle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.ui.Choice
import dev.shoreninth.rine.ui.ChoicePanel
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.FormButtons
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.showLedgerPicker
import kotlinx.coroutines.launch
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text

/** 账本管理下的表单统一处理加载、名称输入和底部提交。 */
abstract class ManageEditActivity : LedgerPage() {
    protected val db by lazy { AppDatabase.get(this) }
    protected val bookId by lazy { intent.getLongExtra("book_id", 0L).takeIf { it > 0 } ?: manageBookId(this) }
    protected var name by mutableStateOf("")
    private var ready by mutableStateOf(false)
    private var saving by mutableStateOf(false)
    private var focusOnOpen = false

    protected abstract suspend fun load(state: Bundle?)
    protected abstract suspend fun save(name: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val state = savedInstanceState?.takeIf { it.containsKey("name") }
            load(state)
            if (state != null) name = state.getString("name").orEmpty()
            focusOnOpen = state == null && name.isEmpty()
            ready = true
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (ready) outState.putString("name", name)
        super.onSaveInstanceState(outState)
    }

    @Composable
    protected fun Editor(
        title: String,
        button: String,
        onPickIcon: (() -> Unit)? = null,
        onDelete: (() -> Unit)? = null,
        content: LazyListScope.() -> Unit
    ) {
        val focus = LocalFocusManager.current
        Page(title, bottomBar = {
            if (ready) FormButtons(if (saving) "正在保存…" else button,
                delete = if (saving) null else onDelete,
                secondaryButton = {
                    if (onPickIcon != null) FilledTonalButton(
                        onClick = {
                            focus.clearFocus()
                            onPickIcon()
                        },
                        modifier = Modifier.weight(1.7f)
                    ) {
                        Text(getString(R.string.vip_text_icon))
                    }
                }) {
                focus.clearFocus()
                submit { save(name.trim()) }
            }
        }) {
            if (ready) content()
        }
    }

    protected fun submit(action: suspend () -> Unit) {
        if (saving) return
        saving = true
        lifecycleScope.launch {
            try {
                action()
            } finally {
                saving = false
            }
        }
    }

    @Composable
    protected fun NameCard(
        label: String,
        readOnly: Boolean = false,
        maxLength: Int = 30,
        preview: @Composable (() -> Unit)? = null
    ) {
        InputCard(label, name, { if (it.length <= maxLength) name = it }, readOnly,
            autoFocus = focusOnOpen, preview = preview)
    }

    @Composable
    protected fun InputCard(
        label: String,
        value: String,
        onValueChange: (String) -> Unit,
        readOnly: Boolean = false,
        autoFocus: Boolean = false,
        keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        preview: @Composable (() -> Unit)? = null
    ) {
        val colors = MaterialTheme.colorScheme
        val focus = LocalFocusManager.current
        val requester = remember { FocusRequester() }
        LedgerCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                preview?.invoke()
                Column(Modifier.weight(1f)) {
                    Text(label, color = colors.onSurfaceVariant, fontSize = 14.sp)
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        readOnly = readOnly,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().focusRequester(requester).padding(top = 6.dp),
                        keyboardOptions = keyboardOptions,
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                        cursorBrush = SolidColor(colors.primary),
                        textStyle = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Medium, color = colors.onSurface),
                        decorationBox = { field ->
                            Box {
                                if (value.isEmpty()) Text("请输入$label", fontSize = 17.sp, color = colors.onSurfaceVariant)
                                field()
                            }
                        }
                    )
                }
            }
        }
        LaunchedEffect(requester) {
            if (autoFocus && !readOnly) {
                focusOnOpen = false
                requester.requestFocus()
            }
        }
    }

    @Composable
    internal fun GroupPicker(groups: List<Choice>, selected: Long, choose: (Long) -> Unit) {
        if (groups.isEmpty()) return
        val current = groups.firstOrNull { it.id == selected }
        GroupCard(getString(R.string.detail_tag_belong), current?.name.orEmpty()) {
            showLedgerPicker { close ->
                ChoicePanel(getString(R.string.detail_tag_group_select), groups, listOf(selected), close) { ids, _ ->
                    choose(ids.single())
                }
            }
        }
    }

    @Composable
    protected fun GroupCard(title: String, value: String, onClick: () -> Unit) {
        val focus = LocalFocusManager.current
        LedgerCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            ArrowPreference(title = title, endActions = {
                Text(value, Modifier.widthIn(max = 154.dp).padding(end = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
            }, onClick = {
                focus.clearFocus()
                onClick()
            })
        }
    }
}
