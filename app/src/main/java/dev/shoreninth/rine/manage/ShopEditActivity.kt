package dev.shoreninth.rine.manage

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.room.withTransaction
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.ShopGroupEntity
import dev.shoreninth.rine.misc.PhotoPickHelper
import dev.shoreninth.rine.ui.Choice

class ShopEditActivity : ManageEditActivity() {
    private val shopId by lazy { intent.getLongExtra(EXTRA_SHOP_ID, 0L) }
    private var icon by mutableStateOf<String?>(null)
    private val photoPicker = PhotoPickHelper.create(this, square = true, onPicked = { path ->
        if (!path.isNullOrEmpty()) icon = path
    }, onError = { toast(this, getString(it)) })

    private var groupId by mutableLongStateOf(0L)
    private var groups = emptyList<ShopGroupEntity>()

    override suspend fun load(state: Bundle?) {
        groups = db.shopGroupDao().all().forBook(bookId) { it.bookId }
        if (state != null) {
            groupId = state.getLong(EXTRA_GROUP_ID)
            icon = state.getString("icon")
        } else if (shopId > 0L) {
            val shop = db.shopDao().find(shopId) ?: return finish()
            name = shop.name
            icon = shop.icon
            groupId = shop.groupId
        } else {
            name = intent.getStringExtra(EXTRA_NAME).orEmpty().take(30)
            groupId = intent.getLongExtra(EXTRA_GROUP_ID, 0L)
        }
        if (groupId == 0L) groupId = groups.firstOrNull()?.id ?: 0L
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong(EXTRA_GROUP_ID, groupId)
        outState.putString("icon", icon)
        super.onSaveInstanceState(outState)
    }

    @Composable
    override fun Content() {
        val editing = shopId > 0L
        Editor(if (editing) "编辑商家" else "新增商家", if (editing) "保存修改" else "添加商家",
            onPickIcon = { photoPicker.pickFromGallery() }) {
            item {
                NameCard(getString(R.string.detail_shop_name)) {
                    AndroidView(factory = { ImageView(it) }, update = { ManageIcons.applyShop(it, icon) },
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                            .semantics { contentDescription = "商家图标" }.clickable { photoPicker.pickFromGallery() })
                }
            }
            item { GroupPicker(groups.map { Choice(it.id, it.name) }, groupId) { groupId = it } }
        }
    }

    override suspend fun save(name: String) {
        if (name.isEmpty()) {
            toast(this, getString(R.string.detail_shop_add_hint))
            return
        }
        if (name == getString(R.string.detail_shop_none)) {
            toast(this, getString(R.string.detail_shop_add_error_name2))
            return
        }
        val all = db.shopDao().all()
        if (all.any { it.name == name && it.id != shopId && (it.bookId == bookId || it.bookId == 0L) }) {
            toast(this, getString(R.string.detail_shop_add_error_name))
            return
        }
        val shop = if (shopId > 0L) db.shopDao().find(shopId) ?: return finish() else ShopEntity()
        if (shop.bookId == 0L) shop.bookId = bookId
        shop.name = name
        shop.groupId = groupId
        shop.icon = icon
        if (shopId > 0L) {
            db.withTransaction {
                db.shopDao().update(shop)
                db.detailDao().updateShopName(shop.id, name)
            }
        } else {
            shop.order = (all.filter { it.groupId == groupId }.maxOfOrNull { it.order } ?: -1L) + 1L
            db.shopDao().insert(shop)
        }
        finish()
    }

    companion object {
        internal const val EXTRA_SHOP_ID = "shop_id"
        internal const val EXTRA_GROUP_ID = "group_id"
        internal const val EXTRA_BOOK_ID = "book_id"
        internal const val EXTRA_NAME = "shop_name"

        fun getIntentForCreate(context: Context, bookId: Long, groupId: Long, name: String = ""): Intent =
            Intent(context, ShopEditActivity::class.java)
                .putExtra(EXTRA_BOOK_ID, bookId)
                .putExtra(EXTRA_GROUP_ID, groupId)
                .putExtra(EXTRA_NAME, name)

        fun getIntentForEdit(context: Context, shopId: Long, bookId: Long): Intent =
            Intent(context, ShopEditActivity::class.java)
                .putExtra(EXTRA_BOOK_ID, bookId)
                .putExtra(EXTRA_SHOP_ID, shopId)
    }
}
