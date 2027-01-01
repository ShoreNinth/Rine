package dev.shoreninth.rine.manage

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.widget.HsvColorPickerView
import dev.shoreninth.rine.ui.PickerConfirm
import dev.shoreninth.rine.ui.PickerPanel
import dev.shoreninth.rine.ui.showLedgerPicker

/**
 * 标签自定义颜色取色器。
 *
 * 原版 setting.tag.TagEditActivity 的「自定义颜色」项打开 com.flask.colorpicker 的花色色轮
 * （TagEditActivity.d.java：标题 detail_tag_color_custom_title、确定 action_confirm、取消 action_cancel）。
 * 本工程不引入该第三方库，改用自绘的 HSV 色板 + 十六进制输入复刻同样的交互与取值
 * （结果仍是 ARGB int，与 TagEntity.color > 8 的口径一致）。
 */
internal object TagColorDialog {

    fun show(context: Context, initialColor: Int, onPicked: (Int) -> Unit) {
        context.showLedgerPicker { close ->
            var value by remember { mutableStateOf(hexOf(initialColor)) }
            val color = parseHex(value)
            val colors = MaterialTheme.colorScheme
            PickerPanel(context.getString(R.string.detail_tag_color_custom_title), close) {
                Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
                    .background(colors.surfaceContainer, RoundedCornerShape(20.dp)).padding(16.dp)) {
                    AndroidView(factory = { HsvColorPickerView(it).apply {
                        setColorSilently(initialColor)
                        onColorChanged = { picked -> value = hexOf(picked) }
                    } }, update = { picker ->
                        if (color != null && color != picker.color) picker.setColorSilently(color)
                    }, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(32.dp).background(Color(color ?: initialColor), CircleShape))
                        BasicTextField(value, { if (it.length <= 7) value = it }, singleLine = true,
                            textStyle = TextStyle(fontSize = 18.sp, color = colors.onSurface),
                            modifier = Modifier.weight(1f).padding(start = 14.dp).background(colors.surface, RoundedCornerShape(14.dp))
                                .padding(13.dp))
                    }
                    if (color == null) Text("请输入六位十六进制色值", Modifier.padding(top = 8.dp), color = colors.error)
                }
                PickerConfirm {
                    if (color != null) {
                        close()
                        onPicked(color)
                    }
                }
            }
        }
    }

    /** ARGB -> "#RRGGBB"（原版取色器下方的十六进制输入框）。 */
    private fun hexOf(argb: Int): String = "#" + String.format("%06X", argb and 0xFFFFFF)

    private fun parseHex(text: String): Int? {
        val raw = text.trim().removePrefix("#")
        if (raw.length != 6 || raw.any { it.digitToIntOrNull(16) == null }) return null
        val value = raw.toIntOrNull(16) ?: return null
        return (0xFF000000.toInt()) or value
    }
}
