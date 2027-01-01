package dev.shoreninth.rine.ui

import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.extra.CommonRemarkStore
import dev.shoreninth.rine.extra.ExtraPrefs
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun RemarkPanel(initial: String, close: () -> Unit, save: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { ExtraPrefs(context) }
    var common by remember { mutableStateOf(emptyList<String>()) }
    var history by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(context) {
        if (prefs.remarkCommon) common = runCatching { CommonRemarkStore.load(context).map { it.remark } }.getOrDefault(emptyList())
        if (prefs.remarkLink) history = runCatching { AppDatabase.get(context).detailDao().recentRemarks() }.getOrDefault(emptyList())
    }
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val keyword = value.text.trim()
    val suggestions = remember(keyword, common, history) {
        val recent = if (keyword.isNotEmpty() || !prefs.remarkLinkEmpty) history else emptyList()
        (common + recent).asSequence().filter { it.isNotBlank() && it != keyword && it.contains(keyword, true) }
            .distinct().take(15).toList()
    }
    val colors = MaterialTheme.colorScheme
    PickerPanel("备注", close, actions = { PickerLink("清空") { value = TextFieldValue() } }) {
        BasicTextField(value, { value = it }, modifier = Modifier.fillMaxWidth()
            .background(colors.surfaceContainer, RoundedCornerShape(18.dp)).padding(16.dp),
            minLines = 2, maxLines = 4, cursorBrush = SolidColor(colors.primary),
            textStyle = TextStyle(color = colors.onSurface, fontSize = 16.sp), decorationBox = { field ->
                Box {
                    if (value.text.isEmpty()) Text("填写备注", color = colors.onSurfaceVariant, fontSize = 16.sp)
                    field()
                }
            })
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 240.dp)) {
            items(suggestions) { text ->
                Text(text, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                    value = TextFieldValue(text, TextRange(text.length))
                }.padding(horizontal = 14.dp, vertical = 12.dp), color = colors.onSurface, fontSize = 15.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        PickerConfirm("保存") { close(); save(value.text) }
    }
}

@Composable
internal fun AmountPanel(
    title: String,
    initial: Double,
    close: () -> Unit,
    signed: Boolean = false,
    allowZero: Boolean = true,
    hint: String = "0.00",
    save: (Double) -> Unit
) {
    NumberInputPanel(
        title, if (initial == 0.0) "" else AmountUtils.trim(initial), close,
        hint = hint,
        keyboard = if (signed) KeyboardType.Text else KeyboardType.Decimal,
        error = "请输入有效金额",
        parse = { input ->
            val number = if (input.isEmpty() && allowZero) 0.0 else input.toDoubleOrNull()
            number?.takeIf { it.isFinite() && (signed || it >= 0) }
                ?.let { dev.shoreninth.rine.detail.extra.ExtraRounding.round(it) }
                ?.takeIf { allowZero || it != 0.0 }
        },
        save = save
    )
}

@Composable
internal fun PositiveIntPanel(title: String, initial: Int, error: String, close: () -> Unit, save: (Int) -> Unit) {
    NumberInputPanel(
        title, initial.toString(), close, hint = "请输入正整数", keyboard = KeyboardType.Number, error = error,
        parse = { input -> input.toIntOrNull()?.takeIf { it > 0 } }, save = save
    )
}

@Composable
internal fun <T : Any> NumberInputPanel(
    title: String,
    initial: String,
    close: () -> Unit,
    hint: String,
    keyboard: KeyboardType,
    error: String,
    parse: (String) -> T?,
    save: (T) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    var invalid by remember { mutableStateOf(false) }
    fun submit() {
        val number = parse(value.text)
        if (number == null) {
            invalid = true
            return
        }
        close()
        save(number)
    }
    PickerPanel(title, close, actions = { PickerLink("清空") { value = TextFieldValue(); invalid = false } }) {
        BasicTextField(value, { next ->
            val valid = next.text.all { it.isDigit() || (it == '.' && keyboard != KeyboardType.Number) ||
                (it == '-' && keyboard == KeyboardType.Text) }
            if (next.text.length <= 15 && valid) {
                value = next
                invalid = false
            }
        }, modifier = Modifier.fillMaxWidth().background(colors.surfaceContainer, RoundedCornerShape(18.dp)).padding(16.dp),
            singleLine = true, cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            textStyle = TextStyle(color = colors.onSurface, fontSize = 24.sp), decorationBox = { field ->
                Box {
                    if (value.text.isEmpty()) Text(hint, color = colors.onSurfaceVariant, fontSize = 17.sp)
                    field()
                }
            })
        if (invalid) Text(error, Modifier.padding(8.dp), color = colors.error, fontSize = 14.sp)
        PickerConfirm(onClick = ::submit)
    }
}

internal fun android.content.Context.inputLedgerText(
    title: CharSequence?, initial: String?, hint: CharSequence? = null, maxLength: Int = Int.MAX_VALUE,
    save: (String) -> Unit
) {
    showLedgerPicker { close ->
        var value by remember { mutableStateOf(TextFieldValue(initial.orEmpty(), TextRange(initial?.length ?: 0))) }
        val colors = MaterialTheme.colorScheme
        fun submit() {
            close()
            save(value.text.trim())
        }
        PickerPanel(title?.toString() ?: "编辑", close, actions = { PickerLink("清空") { value = TextFieldValue() } }) {
            BasicTextField(value, { if (it.text.length <= maxLength) value = it }, modifier = Modifier.fillMaxWidth()
                .background(colors.surfaceContainer, RoundedCornerShape(18.dp)).padding(16.dp),
                singleLine = true, cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                textStyle = TextStyle(color = colors.onSurface, fontSize = 17.sp), decorationBox = { field ->
                    Box {
                        if (value.text.isEmpty()) Text(hint?.toString() ?: "请输入内容", color = colors.onSurfaceVariant, fontSize = 17.sp)
                        field()
                    }
                })
            PickerConfirm(onClick = ::submit)
        }
    }
}

@Composable
internal fun MoneyField(label: String, value: String, maxLength: Int = 15, onChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(colors.surfaceContainer, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = colors.onSurface, fontSize = 16.sp)
        BasicTextField(value, { next ->
            if (next.length <= maxLength && next.count { it == '.' } <= 1 && next.all { it.isDigit() || it == '.' }) onChange(next)
        }, Modifier.weight(1f).padding(start = 8.dp), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), cursorBrush = SolidColor(colors.primary),
            textStyle = TextStyle(fontSize = 20.sp, color = colors.onSurface, textAlign = TextAlign.End))
    }
}
