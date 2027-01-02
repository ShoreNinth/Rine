package dev.shoreninth.rine.extra

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.misc.PhotoPickHelper
import dev.shoreninth.rine.ui.BookArtwork
import dev.shoreninth.rine.ui.LedgerPage
import java.io.File

class BookCoverActivity : LedgerPage() {
    private lateinit var photoPicker: PhotoPickHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        photoPicker = PhotoPickHelper.create(this, onPicked = { path ->
            if (!path.isNullOrEmpty()) File(path).name.takeIf { it.isNotEmpty() }?.let(::save)
        })
    }

    @Composable
    override fun Content() {
        val colors = MaterialTheme.colorScheme
        val current = intent.getStringExtra(EXTRA_CURRENT).orEmpty().let { if (it == "home0") "" else it }
        val names = listOf("晴空", "储蓄罐", "光影立柱")
        Page("账本封面") {
            itemsIndexed(ExtraBookCover.list) { index, key ->
                val frame = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(23.dp)).background(colors.surfaceContainer)
                if (key == "c") {
                    Row(frame.clickable { photoPicker.pickFromGallery() }.padding(17.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(painterResource(R.drawable.ic_ui_camera), null, Modifier.size(24.dp), tint = colors.primary)
                        Text("从相册选择", Modifier.weight(1f), fontSize = 16.sp, color = colors.onSurface)
                        Icon(painterResource(R.drawable.ic_ui_arrow), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                    }
                } else {
                    Box(frame.clickable { save(key) }.height(138.dp)) {
                        BookArtwork(key, Modifier.matchParentSize())
                        Row(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xA9102346), Color.Transparent)))
                            .padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(names[index], Modifier.weight(1f), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                            if (key == current) Icon(painterResource(R.drawable.ic_ui_check), "已选择",
                                Modifier.size(32.dp).background(colors.primary, CircleShape).padding(6.dp), tint = colors.onPrimary)
                        }
                    }
                }
            }
        }
    }

    private fun save(key: String) {
        setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_RESULT, key))
        finish()
    }

    companion object {
        const val EXTRA_RESULT = "result"
        private const val EXTRA_CURRENT = "current"

        fun createIntent(context: Context): Intent = Intent(context, BookCoverActivity::class.java)

        fun start(activity: Activity, requestCode: Int, current: String? = null) {
            activity.startActivityForResult(createIntent(activity).putExtra(EXTRA_CURRENT, current), requestCode)
        }
    }
}
