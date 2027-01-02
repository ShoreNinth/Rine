package dev.shoreninth.rine.setting

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard

/**
 * 字体大小（原版 com.cxincx.xxjz.setting.SettingFontScaleActivity，布局 setting_font_scale_activity.xml）。
 *
 * 滑块 9 ~ 13 对应 0.9f ~ 1.3f；示例文字按比例缩放并显示档位名（小号/标准/大号/超大/特大）。
 * 原版用 px 直接乘缩放（16f * scale textSize），这里用 dp 转 sp 保持同一语义，
 * 避免页面上下文的 fontScale（LedgerPage attachBaseContext 已应用）造成二次缩放。
 * 拖动时实时保存，未返回就退出应用也不会丢（原版 onStop 兜底）。
 */
class FontScaleActivity : LedgerPage() {

    private val settings by lazy { Settings.get(this) }
    private var sliderValue by mutableFloatStateOf(10f)

    override fun onStart() {
        super.onStart()
        sliderValue = SettingOptions.fontScaleSlider(settings.fontScale).toFloat()
    }

    override fun onStop() {
        super.onStop()
        settings.fontScale = SettingOptions.fontScaleValue(sliderValue.toInt())
    }

    @Composable
    override fun Content() {
        val scale = SettingOptions.fontScaleValue(sliderValue.toInt())
        val colors = MaterialTheme.colorScheme
        val density = LocalDensity.current
        // 原版：tv1 = 16px*scale、tv2 = 14px*scale、tv3 = 11px*scale、档位名 = 18px*scale
        fun px(size: Float) = with(density) { (size * scale).dp.toSp() }

        Page(getString(R.string.setting_font_scale)) {
            item {
                Column(
                    Modifier.fillParentMaxHeight(0.72f).fillMaxWidth().padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("示例文本", fontSize = px(16f), color = colors.onSurface)
                    Text("拖动滑块可设置字体大小", Modifier.padding(top = 16.dp),
                        fontSize = px(14f), color = colors.onSurface)
                    Text("应用内所有文字会同步缩放", Modifier.padding(top = 16.dp),
                        fontSize = px(11f), color = colors.onSurfaceVariant)
                }
            }
            item {
                LedgerCard(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 64.dp)) {
                    Text(
                        SettingOptions.fontScaleName(scale),
                        Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        textAlign = TextAlign.Center,
                        fontSize = px(18f), fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface
                    )
                    Row(
                        Modifier.padding(horizontal = 4.dp).padding(bottom = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(painterResource(R.drawable.ic_format_font_size_decrease), null)
                        Slider(
                            value = sliderValue,
                            onValueChange = { value ->
                                sliderValue = value
                                settings.fontScale = SettingOptions.fontScaleValue(value.toInt())
                            },
                            valueRange = 9f..13f,
                            steps = 3,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                        )
                        Image(painterResource(R.drawable.ic_format_font_size_increase), null)
                    }
                }
            }
        }
    }
}
