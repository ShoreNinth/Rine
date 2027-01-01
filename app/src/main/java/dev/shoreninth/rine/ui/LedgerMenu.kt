package dev.shoreninth.rine.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R

@Composable
internal fun MenuGlyph(icon: Int, accent: Color) {
    Box(Modifier.size(32.dp).background(accent, RoundedCornerShape(10.dp)), Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(21.dp), tint = Color.White)
    }
}

@Composable
private fun MenuCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
internal fun LedgerMenu(days: Int, onChoose: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val blue = Color(0xFF2975F4)
    val iris = Color(0xFF7764DF)
    val teal = Color(0xFF0DA38B)
    val coral = Color(0xFFEB704F)
    @Composable
    fun Entry(id: Int, label: Int, icon: Int, accent: Color) {
        Row(Modifier.fillMaxWidth().clickable { onChoose(id) }.padding(horizontal = 15.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            MenuGlyph(icon, accent)
            Text(stringResource(label), Modifier.weight(1f), color = colors.onSurface, fontSize = 16.sp)
        }
    }
    LazyColumn(Modifier.fillMaxSize().clip(RoundedCornerShape(topEnd = 30.dp, bottomEnd = 30.dp))
        .background(colors.surface).systemBarsPadding(), contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Image(painterResource(R.drawable.oentap_logo), null, Modifier.size(56.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.oen_brand), color = colors.onSurface,
                        fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
                    Text(stringResource(R.string.user_use_day, days), Modifier.padding(top = 3.dp),
                        color = colors.onSurfaceVariant, fontSize = 14.sp)
                }
            }
        }
        item {
            MenuCard {
                Entry(R.id.navigation_auto, R.string.notify_channel_auto_create, R.drawable.ic_ui_bolt, blue)
                Entry(R.id.navigation_cycle, R.string.cycle_title, R.drawable.ic_ui_cycle, iris)
                Entry(R.id.navigation_bx, R.string.bx_action_name, R.drawable.ic_ui_receipt, teal)
                Entry(R.id.navigation_pre, R.string.pre_title, R.drawable.ic_ui_swap, coral)
            }
        }
        item {
            MenuCard {
                Entry(R.id.navigation_export, R.string.menu_export, R.drawable.ic_ui_archive, blue)
                Entry(R.id.navigation_backup, R.string.menu_backup, R.drawable.ic_ui_cloud, teal)
                Entry(R.id.navigation_recycle, R.string.menu_recycle, R.drawable.ic_ui_trash, Color(0xFF74849F))
            }
        }
        item {
            MenuCard {
                Entry(R.id.navigation_setting, R.string.menu_setting, R.drawable.ic_ui_tune, Color(0xFF607493))
                Entry(R.id.navigation_feedback, R.string.menu_feedback, R.drawable.ic_ui_help, iris)
                Entry(R.id.navigation_vip, R.string.menu_vip_active, R.drawable.ic_ui_info, blue)
            }
        }
    }
}
