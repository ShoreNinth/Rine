package dev.shoreninth.rine.manage

import android.os.Bundle
import androidx.compose.runtime.Composable
import dev.shoreninth.rine.R

abstract class GroupNameEditActivity : ManageEditActivity() {
    private val groupId by lazy { intent.getLongExtra(EXTRA_GROUP_ID, 0L) }

    protected abstract val createTitleRes: Int
    protected abstract val editTitleRes: Int

    protected abstract suspend fun loadName(groupId: Long): String?

    protected abstract suspend fun isNameDuplicated(groupId: Long, name: String): Boolean

    protected abstract suspend fun persist(groupId: Long, name: String)

    override suspend fun load(state: Bundle?) {
        if (state == null && groupId > 0L) name = loadName(groupId) ?: return finish()
    }

    @Composable
    override fun Content() {
        val editing = groupId > 0L
        Editor(getString(if (editing) editTitleRes else createTitleRes), if (editing) "保存修改" else "添加分组") {
            item { NameCard(getString(R.string.detail_tag_group_name)) }
        }
    }

    override suspend fun save(name: String) {
        if (name.isEmpty()) {
            toast(this, getString(R.string.detail_tag_group_add_msg))
            return
        }
        if (isNameDuplicated(groupId, name)) {
            toast(this, getString(R.string.detail_tag_group_add_error_name))
            return
        }
        persist(groupId, name)
        finish()
    }

    companion object {
        internal const val EXTRA_GROUP_ID = "group_id"
        internal const val EXTRA_BOOK_ID = "book_id"
    }
}
