package dev.shoreninth.rine.manage

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.room.withTransaction
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.misc.PhotoPickHelper
import dev.shoreninth.rine.ui.PickerConfirm
import dev.shoreninth.rine.ui.PickerPanel
import dev.shoreninth.rine.ui.showLedgerPicker

class MemberEditActivity : ManageEditActivity() {
    private val memberId by lazy { intent.getLongExtra(EXTRA_MEMBER_ID, 0L) }
    private val photos = ManageIcons.memberPhotos
    private var iconKey by mutableStateOf(photos.first().key)
    private val photoPicker = PhotoPickHelper.create(this, square = true, onPicked = { path ->
        if (!path.isNullOrEmpty()) iconKey = path
    }, onError = { toast(this, getString(it)) })

    override suspend fun load(state: Bundle?) {
        if (state != null) {
            iconKey = state.getString("icon") ?: photos.first().key
        } else if (memberId > 0L) {
            val member = db.memberDao().find(memberId)
            if (member == null || member.isDelete) {
                toast(this, getString(R.string.error_entity_null))
                finish()
                return
            }
            name = member.name
            iconKey = member.icon?.takeIf { it.isNotEmpty() } ?: photos.first().key
        } else {
            val count = db.memberDao().all().count { it.bookId == bookId }
            iconKey = photos[count % photos.size].key
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("icon", iconKey)
        super.onSaveInstanceState(outState)
    }

    @Composable
    override fun Content() {
        val colors = MaterialTheme.colorScheme
        val focus = LocalFocusManager.current
        val editing = memberId > 0L
        Editor(if (editing) "编辑角色" else "新增角色", if (editing) "保存修改" else "添加角色") {
            item {
                Box(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 18.dp), Alignment.Center) {
                    Box(
                        Modifier.size(100.dp).clip(RoundedCornerShape(15.dp)).clickable(role = Role.Button) {
                            focus.clearFocus()
                            showIconPicker()
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP } },
                            update = { ManageIcons.applyMember(it, iconKey) },
                            modifier = Modifier.size(94.dp).clip(CircleShape)
                        )
                        Box(
                            Modifier.align(Alignment.BottomEnd).size(30.dp).background(colors.surface, CircleShape)
                                .padding(2.dp).background(colors.primary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(painterResource(R.drawable.ic_ui_edit), "选择角色头像", Modifier.size(16.dp), tint = colors.onPrimary)
                        }
                    }
                }
            }
            item { NameCard(getString(R.string.detail_member_name)) }
        }
    }

    private fun showIconPicker() {
        showLedgerPicker { close ->
            PickerPanel(getString(R.string.detail_member_icon_title), close) {
                val colors = MaterialTheme.colorScheme
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).selectableGroup()
                    .background(colors.surfaceContainer, RoundedCornerShape(20.dp)).padding(8.dp)) {
                    photos.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { photo ->
                                val selected = iconKey == photo.key
                                val fill = if (selected) colors.primary.copy(.15f) else colors.surfaceContainer
                                Box(Modifier.weight(1f).padding(4.dp).clip(RoundedCornerShape(16.dp))
                                    .background(fill).selectable(selected, role = Role.RadioButton) {
                                        iconKey = photo.key
                                        close()
                                    }.padding(10.dp), Alignment.Center) {
                                    Image(painterResource(photo.drawable), photo.description,
                                        Modifier.size(54.dp).clip(CircleShape))
                                }
                            }
                        }
                    }
                }
                PickerConfirm("从相册选择") {
                    close()
                    photoPicker.pickFromGallery()
                }
            }
        }
    }

    override suspend fun save(name: String) {
        if (name.isEmpty()) {
            toast(this, getString(R.string.detail_member_add_hint))
            return
        }
        val photo = iconKey
        val error = db.withTransaction {
            val dao = db.memberDao()
            val members = dao.all().filter { it.bookId == bookId || it.bookId == 0L }
            if (members.any { it.name == name && it.id != memberId }) {
                return@withTransaction R.string.detail_member_add_error_name
            }
            if (memberId > 0L) {
                val existing = members.find { it.id == memberId } ?: return@withTransaction R.string.error_entity_null
                dao.update(existing.copy(bookId = bookId, name = name, icon = photo))
            } else {
                val siblings = members.filter { it.bookId == bookId }
                dao.insert(MemberEntity(bookId = bookId, name = name, icon = photo,
                    order = (siblings.maxOfOrNull { it.order } ?: -1L) + 1L, isDefault = siblings.isEmpty()))
            }
            null
        }
        if (error != null) toast(this, getString(error)) else finish()
    }

    companion object {
        internal const val EXTRA_MEMBER_ID = "member_id"
        internal const val EXTRA_BOOK_ID = "book_id"

        fun getIntentForCreate(context: Context, bookId: Long): Intent =
            Intent(context, MemberEditActivity::class.java).putExtra(EXTRA_BOOK_ID, bookId)

        fun getIntentForEdit(context: Context, memberId: Long, bookId: Long): Intent =
            Intent(context, MemberEditActivity::class.java)
                .putExtra(EXTRA_BOOK_ID, bookId)
                .putExtra(EXTRA_MEMBER_ID, memberId)
    }
}
