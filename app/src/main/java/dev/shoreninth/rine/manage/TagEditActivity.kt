package dev.shoreninth.rine.manage

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.TagEntity
import dev.shoreninth.rine.data.entity.TagGroupEntity
import dev.shoreninth.rine.ui.Choice
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.preference.ArrowPreference

class TagEditActivity : ManageEditActivity() {
    private val tagId by lazy { intent.getLongExtra(EXTRA_TAG_ID, 0L) }
    private var color by mutableIntStateOf(1)

    private var groupId by mutableLongStateOf(0L)
    private var groups = emptyList<TagGroupEntity>()

    override suspend fun load(state: Bundle?) {
        groups = db.tagGroupDao().all().forBook(bookId) { it.bookId }
        if (state != null) {
            groupId = state.getLong(EXTRA_GROUP_ID)
            color = state.getInt("color", 1)
        } else if (tagId > 0L) {
            val tag = db.tagDao().find(tagId) ?: return finish()
            name = tag.name
            color = if (tag.color == 0) 1 else tag.color
            groupId = tag.groupId
        } else {
            groupId = intent.getLongExtra(EXTRA_GROUP_ID, 0L)
        }
        if (groupId == 0L) groupId = groups.firstOrNull()?.id ?: 0L
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong(EXTRA_GROUP_ID, groupId)
        outState.putInt("color", color)
        super.onSaveInstanceState(outState)
    }

    @Composable
    override fun Content() {
        val editing = tagId > 0L
        val focus = LocalFocusManager.current
        Editor(if (editing) "编辑标签" else "新增标签", if (editing) "保存修改" else "添加标签") {
            item {
                NameCard(getString(R.string.detail_tag_name)) {
                    Icon(painterResource(R.drawable.ot_tag), null, Modifier.size(32.dp),
                        tint = Color(ManageColors.tagColor(this@TagEditActivity, color)))
                }
            }
            item { GroupPicker(groups.map { Choice(it.id, it.name) }, groupId) { groupId = it } }
            item {
                SmallTitle("颜色")
                Card(Modifier.padding(horizontal = 16.dp)) {
                    LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(10.dp)) {
                        items(8) { index ->
                            val id = index + 1
                            val fill = Color(ManageColors.tagColor(this@TagEditActivity, id))
                            Box(Modifier.size(48.dp).clip(CircleShape).selectable(color == id) {
                                focus.clearFocus()
                                color = id
                            }.semantics { contentDescription = "颜色 $id" }.padding(7.dp).background(fill, CircleShape),
                                Alignment.Center) {
                                if (color == id) Icon(painterResource(R.drawable.ot_check), null, Modifier.size(20.dp), tint = Color.White)
                            }
                        }
                    }
                    ArrowPreference(title = getString(R.string.detail_tag_color_custom), endActions = {
                        if (color !in 1..8) Spacer(Modifier.size(24.dp).background(Color(color), CircleShape))
                    }, onClick = {
                        focus.clearFocus()
                        TagColorDialog.show(this@TagEditActivity, ManageColors.tagColor(this@TagEditActivity, color)) { color = it }
                    })
                }
            }
        }
    }

    override suspend fun save(name: String) {
        if (name.isEmpty()) {
            toast(this, getString(R.string.detail_tag_add_msg))
            return
        }
        val all = db.tagDao().all()
        if (all.any { it.name == name && it.id != tagId && (it.bookId == bookId || it.bookId == 0L) }) {
            toast(this, getString(R.string.detail_tag_add_error_name))
            return
        }
        val tag = if (tagId > 0L) db.tagDao().find(tagId) ?: return finish() else TagEntity()
        if (tag.bookId == 0L) tag.bookId = bookId
        tag.name = name
        tag.groupId = groupId
        tag.color = color
        if (tagId > 0L) {
            db.withTransaction {
                db.tagDao().update(tag)
                refreshDetailTagNames(db, tag.id, name)
            }
        } else {
            tag.order = (all.filter { it.groupId == groupId }.maxOfOrNull { it.order } ?: -1L) + 1L
            db.tagDao().insert(tag)
        }
        setResult(RESULT_OK)
        finish()
    }

    /** 标签改名后刷新明细里冗余的 tagName（原版明细通过 ToMany 关联实时取名字）。 */
    private suspend fun refreshDetailTagNames(
        db: dev.shoreninth.rine.data.AppDatabase,
        tagId: Long,
        newName: String
    ) {
        val tagNames = runCatching { db.tagDao().all().associate { it.id to it.name } }.getOrDefault(emptyMap())
            .toMutableMap()
        tagNames[tagId] = newName
        val rows = runCatching { db.detailDao().listByTagLike("%" + tagId + "%") }.getOrDefault(emptyList())
        rows.forEach { detail ->
            if (!detail.tagIds.contains(tagId)) return@forEach
            val names = detail.tagIds.mapNotNull { tagNames[it] }
            if (names.isEmpty()) return@forEach
            db.detailDao().update(detail.copy(tagName = names.joinToString(",")))
        }
    }

    companion object {
        internal const val EXTRA_TAG_ID = "tag_id"
        internal const val EXTRA_GROUP_ID = "group_id"
        internal const val EXTRA_BOOK_ID = "book_id"

        fun getIntentForCreate(context: Context, bookId: Long, groupId: Long): Intent =
            Intent(context, TagEditActivity::class.java)
                .putExtra(EXTRA_BOOK_ID, bookId)
                .putExtra(EXTRA_GROUP_ID, groupId)

        fun getIntentForEdit(context: Context, tagId: Long, bookId: Long): Intent =
            Intent(context, TagEditActivity::class.java)
                .putExtra(EXTRA_BOOK_ID, bookId)
                .putExtra(EXTRA_TAG_ID, tagId)
    }
}
