package dev.shoreninth.rine.manage

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.CategoryIcon
import dev.shoreninth.rine.core.util.CategoryIconBinder
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.extra.TypeIconCatalog
import dev.shoreninth.rine.misc.PhotoPickHelper
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.LedgerNotice
import dev.shoreninth.rine.ui.SmallTitle
import dev.shoreninth.rine.ui.SwitchPreference
import kotlinx.coroutines.launch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text

/** 一级和二级分类共用名称、颜色、内置图标及相册入口。 */
open class CategoryEditActivity : ManageEditActivity() {
    private val categoryId by lazy { intent.getLongExtra(EXTRA_CATEGORY_ID, 0L) }
    private val subId by lazy { intent.getLongExtra(EXTRA_SUB_ID, 0L) }
    private val creating get() = categoryId == 0L && subId == 0L
    private val isCategory get() = subId == 0L && parentId == 0L
    private var parentId = 0L
    private var parentName by mutableStateOf("")
    private var detailType by mutableIntStateOf(0)
    private var iconKey by mutableStateOf<String?>(null)
    private var tint by mutableIntStateOf(0)
    private var applyToChildren by mutableStateOf(false)
    private var onlyEditIcon = false
    private val icons = TypeIconCatalog.ICON_DRAWABLES.chunked(5)

    private val parentPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val id = result.data?.getLongExtra(BigTypeSelectActivity.RESULT_ID, -1L) ?: return@registerForActivityResult
        lifecycleScope.launch {
            db.categoryDao().find(id)?.let { parent ->
                parentId = parent.id
                parentName = parent.name
                detailType = parent.detailType
                tint = parent.tint.takeIf { it in 0..ManageColors.TINT_COUNT } ?: 0
            }
        }
    }
    private val photoPicker = PhotoPickHelper.create(this, square = true, onPicked = { path ->
        if (!path.isNullOrEmpty()) iconKey = path
    }, onError = { toast(this, getString(it)) })

    override suspend fun load(state: Bundle?) {
        detailType = intent.getIntExtra(EXTRA_DETAIL_TYPE, 0)
        parentId = intent.getLongExtra(EXTRA_PARENT_ID, 0L)
        if (categoryId > 0L) {
            val category = db.categoryDao().find(categoryId) ?: return finish()
            name = category.name
            iconKey = category.icon
            tint = category.tint
            detailType = category.detailType
        } else if (subId > 0L) {
            val sub = db.subCategoryDao().find(subId) ?: return finish()
            name = sub.name
            iconKey = sub.icon
            tint = sub.tint
            detailType = sub.detailType
            parentId = sub.categoryId
            onlyEditIcon = detailType == 3 || detailType == 4 ||
                (detailType == 2 && (name == ACCOUNT_TRANSFER || name == CREDIT_REPAY))
        }
        if (state != null) {
            parentId = state.getLong(EXTRA_PARENT_ID, parentId)
            iconKey = state.getString("icon")
            tint = state.getInt("tint")
            applyToChildren = state.getBoolean("children")
        }
        if (parentId > 0L) db.categoryDao().find(parentId)?.let { parent ->
            parentName = parent.name
            detailType = parent.detailType
            if (creating && state == null) tint = parent.tint
        }
        if (tint !in 0..ManageColors.TINT_COUNT) tint = 0
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong(EXTRA_PARENT_ID, parentId)
        outState.putString("icon", iconKey)
        outState.putInt("tint", tint)
        outState.putBoolean("children", applyToChildren)
        super.onSaveInstanceState(outState)
    }

    @Composable
    override fun Content() {
        val colors = MaterialTheme.colorScheme
        val focus = LocalFocusManager.current
        val showParent = !isCategory && (detailType == 0 || (detailType == 1 && Settings.get(this).showIncomeBig))
        Editor(if (creating) "新增类别" else "编辑类别", if (creating) "添加类别" else "保存修改",
            onPickIcon = { photoPicker.pickFromGallery() }) {
            item {
                NameCard("类别名称", readOnly = onlyEditIcon) { PreviewIcon() }
            }
            if (onlyEditIcon) item {
                LedgerNotice("当前类别仅支持修改图标", Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            }
            if (showParent) item {
                GroupCard(getString(R.string.detail_type_belone), parentName) {
                    parentPicker.launch(BigTypeSelectActivity.create(this@CategoryEditActivity, detailType, bookId))
                }
            }
            if (detailType == 0 || detailType == 1) item {
                SmallTitle("颜色")
                LedgerCard(Modifier.padding(horizontal = 16.dp)) {
                    ColorPalette()
                    if (categoryId > 0L) SwitchPreference(title = getString(R.string.detail_type_icon_bg_all),
                        checked = applyToChildren, onCheckedChange = { applyToChildren = it })
                }
            }
            item { SmallTitle(getString(R.string.icon)) }
            items(icons.size) { row ->
                val top = if (row == 0) 16.dp else 0.dp
                val bottom = if (row == icons.lastIndex) 16.dp else 0.dp
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    .background(colors.surfaceContainer, RoundedCornerShape(top, top, bottom, bottom))
                    .padding(horizontal = 8.dp).padding(top = top / 2, bottom = bottom / 2)) {
                    icons[row].forEachIndexed { column, key ->
                        val selected = key == iconKey
                        Box(Modifier.weight(1f).height(58.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (selected) colors.primary.copy(.12f) else Color.Transparent)
                            .selectable(selected) {
                                focus.clearFocus()
                                iconKey = key
                            }, Alignment.Center) {
                            Icon(painterResource(ManageIcons.categoryRes(key)), "图标 "+ (row * 5 + column + 1),
                                Modifier.size(25.dp), tint = if (selected) colors.primary else colors.onSurfaceVariant)
                        }
                    }
                    repeat(5 - icons[row].size) { Spacer(Modifier.weight(1f)) }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    @Composable
    private fun PreviewIcon() {
        val modifier = Modifier.size(44.dp)
        val key = iconKey
        if (CategoryIconBinder.isImage(key)) {
            AndroidView(factory = { ImageView(it) }, update = { CategoryIconBinder.bind(it, key) },
                modifier = modifier.clip(RoundedCornerShape(12.dp)))
        } else {
            val drawable = if (isCategory) ManageIcons.categoryRes(key)
                else CategoryIcon.ofOrNull(key) ?: CategoryIcon.ofSubItem(name.trim())
            Icon(painterResource(drawable), null,
                modifier.background(Color(ManageColors.background(this, detailType, tint)), CircleShape).padding(9.dp),
                tint = Color(ManageColors.content(this, detailType, tint)))
        }
    }

    @Composable
    private fun ColorPalette() {
        val colors = MaterialTheme.colorScheme
        val focus = LocalFocusManager.current
        val scroll = rememberLazyListState(initialFirstVisibleItemIndex = (tint - 1).coerceAtLeast(0))
        LaunchedEffect(parentName) { scroll.scrollToItem((tint - 1).coerceAtLeast(0)) }
        LazyRow(Modifier.fillMaxWidth(), state = scroll, contentPadding = PaddingValues(10.dp)) {
            items(ManageColors.TINT_COUNT + 1) { index ->
                val selected = tint == index
                val ring = if (selected) colors.primary else Color.Transparent
                val fill = if (index == 0) colors.onSurface.copy(.06f)
                    else Color(ManageColors.paletteBackground(this@CategoryEditActivity, index))
                Box(Modifier.size(48.dp).clip(CircleShape).selectable(selected) {
                    focus.clearFocus()
                    tint = index
                }.semantics { contentDescription = if (index == 0) "自动" else "颜色 $index" }
                    .padding(3.dp).border(2.dp, ring, CircleShape).padding(4.dp).background(fill, CircleShape),
                    Alignment.Center) {
                    if (index == 0) Text("自动", fontSize = 12.sp, color = colors.onSurfaceVariant)
                    else if (selected) Icon(painterResource(R.drawable.ic_ui_check), null, Modifier.size(18.dp),
                        tint = Color(ManageColors.content(this@CategoryEditActivity, detailType, index)))
                }
            }
        }
    }

    override suspend fun save(name: String) {
        if (name.isEmpty()) {
            toast(this, getString(R.string.detail_select_type_add_hint))
            return
        }
        if (isCategory) saveCategory(name) else saveSub(name)
    }

    private suspend fun saveCategory(name: String) {
        val siblings = db.categoryDao().list(detailType).forBook(bookId) { it.bookId }
        if (siblings.any { it.name == name && it.id != categoryId }) {
            toast(this, getString(R.string.detail_select_type_add_error_name))
            return
        }
        val editing = categoryId > 0L
        val entity = if (editing) db.categoryDao().find(categoryId) ?: CategoryEntity() else CategoryEntity()
        entity.bookId = if (entity.bookId > 0L) entity.bookId else bookId
        entity.detailType = detailType
        entity.name = name
        entity.icon = iconKey
        entity.tint = tint
        if (editing) {
            db.categoryDao().update(entity)
            // 原版明细读的是分类实体名称，改名后旧明细立即显示新名字；这里同步冗余字段。
            db.detailDao().updateTypeName(entity.id, name)
        } else {
            entity.order = (siblings.maxOfOrNull { it.order } ?: -1L) + 1L
            entity.id = db.categoryDao().insert(entity)
        }
        if (editing && applyToChildren) {
            db.subCategoryDao().listByCategory(entity.id).forEach { sub ->
                sub.tint = tint
                db.subCategoryDao().update(sub)
            }
        }
        deliverResult(entity.id)
    }

    private suspend fun saveSub(name: String) {
        val existing = if (subId > 0L) db.subCategoryDao().find(subId) else null
        // 注意：entity 与 existing 是同一个实例，下面会改写 categoryId，所以旧值必须先存下来。
        val oldParentId = existing?.categoryId ?: 0L
        val targetParentId = if (parentId > 0L) parentId else oldParentId
        if (targetParentId == 0L) {
            toast(this, getString(R.string.detail_select_type_add_error))
            return
        }
        val parent = db.categoryDao().find(targetParentId)
        val parentDetailType = parent?.detailType ?: detailType
        val siblings = db.subCategoryDao().listByCategory(targetParentId)
        if (siblings.any { it.name == name && it.id != subId }) {
            toast(this, getString(R.string.detail_select_type_add_error_name))
            return
        }
        val entity = existing ?: SubCategoryEntity()
        entity.categoryId = targetParentId
        entity.bookId = if (entity.bookId > 0L) entity.bookId else bookId
        entity.detailType = parentDetailType
        entity.name = name
        entity.icon = iconKey ?: name
        entity.tint = tint
        if (subId > 0L) {
            val movedParent = existing != null && oldParentId != targetParentId
            db.subCategoryDao().update(entity)
            db.detailDao().updateItemTypeName(entity.id, name)
            // 换了所属大类：明细里的 typeId/typeName 也要跟着换（原版 h5/a.java:33-62 一并回写）。
            if (movedParent && parent != null) {
                db.detailDao().updateItemTypeParent(entity.id, parent.id, parent.name)
            }
        } else {
            entity.order = (siblings.maxOfOrNull { it.order } ?: -1L) + 1L
            entity.id = db.subCategoryDao().insert(entity)
        }
        deliverResult(entity.id)
    }

    private fun deliverResult(id: Long) {
        setResult(RESULT_OK, Intent().putExtra(RESULT_ID, id))
        finish()
    }

    companion object {
        private const val RESULT_ID = "result"

        /** 转账维度中只允许改图标的两个内置二级分类（原版按名称硬编码判断）。 */
        private const val ACCOUNT_TRANSFER = "账户互转"
        private const val CREDIT_REPAY = "信用还款"

        internal const val EXTRA_CATEGORY_ID = "category_id"
        internal const val EXTRA_SUB_ID = "sub_id"
        internal const val EXTRA_PARENT_ID = "parent_id"
        internal const val EXTRA_DETAIL_TYPE = "detail_type"
        internal const val EXTRA_BOOK_ID = "book_id"

        fun createForCategory(context: Context, categoryId: Long): Intent =
            Intent(context, CategoryEditActivity::class.java)
                .putExtra(EXTRA_CATEGORY_ID, categoryId)

        fun createCategory(context: Context, detailType: Int, bookId: Long = 0L): Intent =
            Intent(context, CategoryEditActivity::class.java)
                .putExtra(EXTRA_DETAIL_TYPE, detailType)
                .putExtra(EXTRA_BOOK_ID, bookId)

        fun createForSub(context: Context, subId: Long): Intent =
            Intent(context, CategoryEditActivity::class.java)
                .putExtra(EXTRA_SUB_ID, subId)

        fun createSub(context: Context, categoryId: Long, detailType: Int, bookId: Long = 0L): Intent =
            Intent(context, CategoryEditActivity::class.java)
                .putExtra(EXTRA_PARENT_ID, categoryId)
                .putExtra(EXTRA_DETAIL_TYPE, detailType)
                .putExtra(EXTRA_BOOK_ID, bookId)
    }
}
