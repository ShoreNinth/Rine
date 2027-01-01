package dev.shoreninth.rine.manage

import android.content.Context
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.CategoryIcon
import dev.shoreninth.rine.core.util.CategoryIconBinder
import dev.shoreninth.rine.core.widget.WidgetUtils
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.data.entity.TagEntity
import dev.shoreninth.rine.databinding.DetailShopListItemBinding
import dev.shoreninth.rine.databinding.DetailTagListItemBinding
import dev.shoreninth.rine.databinding.DetailTypeManageListItemBinding
import dev.shoreninth.rine.extra.ExtraBookCover
import dev.shoreninth.rine.ui.chooseOne
import dev.shoreninth.rine.ui.showLedgerMessage
import java.io.File

/** 数据管理模块（分类 / 标签 / 商家 / 成员 / 账本）共用的界面辅助。 */

/** 当前账本 id；未初始化时退回默认账本（原版默认账本固定 id=1）。 */
internal fun manageBookId(context: Context): Long =
    Settings.get(context).currentBookId.takeIf { it > 0 } ?: 1L

/**
 * 只保留属于 [bookId] 的数据；若当前账本没有任何数据则退回「全局数据（bookId=0）」。
 * 原版按 bookId 分区，这里保持同样的可观察行为。
 */
internal fun <T> List<T>.forBook(bookId: Long, bookIdOf: (T) -> Long): List<T> {
    val strict = filter { bookIdOf(it) == bookId }
    return if (strict.isNotEmpty()) strict else filter { bookIdOf(it) == 0L }
}

internal fun toast(context: Context, text: CharSequence?) {
    if (text.isNullOrEmpty()) return
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

/** 统一的确认弹窗（原版 widget.dialog.d 的常用形态）。 */
internal fun confirm(
    context: Context,
    title: CharSequence?,
    message: CharSequence?,
    positive: CharSequence,
    onConfirm: () -> Unit
) {
    context.showLedgerMessage(title, message, positive, onConfirm = onConfirm)
}

/** 列表弹窗（操作项 / 分组选择）。 */
internal fun choose(
    context: Context,
    title: CharSequence?,
    items: Array<CharSequence>,
    onSelected: (Int) -> Unit
) {
    context.chooseOne(title ?: "请选择", items.toList(), -1, onSelected)
}

/** 打开页面后自动聚焦输入框并弹出键盘（原版 kotlin.collections.z.n）。 */
internal fun focusInput(editText: EditText) {
    editText.requestFocus()
    editText.post {
        val manager = editText.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        manager?.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT)
    }
}

/** 分类/标签/图标配色（复刻原版 l3.b.c() / l3.b.d() / TagEntity.g()）。 */
internal object ManageColors {

    /** 分类背景色可选数量（1..14，0 表示默认色）。 */
    const val TINT_COUNT = 14

    private val TINT_BG = intArrayOf(
        R.color.type_1, R.color.type_2, R.color.type_3, R.color.type_4, R.color.type_5,
        R.color.type_6, R.color.type_7, R.color.type_8, R.color.type_9, R.color.type_10,
        R.color.type_11, R.color.type_12, R.color.type_13, R.color.type_14
    )

    private val TINT_ON = intArrayOf(
        R.color.on_type_1, R.color.on_type_2, R.color.on_type_3, R.color.on_type_4, R.color.on_type_5,
        R.color.on_type_6, R.color.on_type_7, R.color.on_type_8, R.color.on_type_9, R.color.on_type_10,
        R.color.on_type_11, R.color.on_type_12, R.color.on_type_13, R.color.on_type_14
    )

    private val TAG = intArrayOf(
        R.color.tag_1, R.color.tag_2, R.color.tag_3, R.color.tag_4,
        R.color.tag_5, R.color.tag_6, R.color.tag_7, R.color.tag_8
    )

    /** 圆形图标底色。 */
    fun background(context: Context, detailType: Int, tint: Int): Int {
        if (tint in 1..TINT_COUNT) return ContextCompat.getColor(context, TINT_BG[tint - 1])
        return when (detailType) {
            0 -> ContextCompat.getColor(context, R.color.icon_bg_red)
            1 -> ContextCompat.getColor(context, R.color.icon_bg_green)
            else -> ContextCompat.getColor(context, R.color.md_theme_surfaceVariant)
        }
    }

    /** 圆形图标前景色。 */
    fun content(context: Context, detailType: Int, tint: Int): Int {
        if (tint in 1..TINT_COUNT) return ContextCompat.getColor(context, TINT_ON[tint - 1])
        return when (detailType) {
            0 -> ContextCompat.getColor(context, R.color.icon_type_red)
            1 -> ContextCompat.getColor(context, R.color.icon_type_green)
            else -> WidgetUtils.colorPrimary(context)
        }
    }

    /** 色板选中项底色（0 号是「默认」，返回 0 表示不填色）。 */
    fun paletteBackground(context: Context, index: Int): Int =
        if (index in 1..TINT_COUNT) ContextCompat.getColor(context, TINT_BG[index - 1]) else 0

    /** 色板选中项前景色。 */
    fun paletteContent(context: Context, index: Int, detailType: Int): Int =
        if (index in 1..TINT_COUNT) ContextCompat.getColor(context, TINT_ON[index - 1])
        else content(context, detailType, 0)

    /** 标签色：1..8 为内置色板，其它取值直接当 ARGB 使用（原版自定义颜色）。 */
    fun tagColor(context: Context, color: Int): Int {
        val index = if (color == 0) 1 else color
        if (index in 1..8) return ContextCompat.getColor(context, TAG[index - 1])
        return index
    }

}

/** 图标资源映射（复刻原版 l3.b / utils.b 的图标表）。 */
internal object ManageIcons {

    /** 分类图标候选（与 CategoryEntity.ICONS 一致）。 */
    val CATEGORY_KEYS: List<String> = CategoryEntity.ICONS

    data class MemberPhoto(val key: String, @DrawableRes val drawable: Int, val description: String)

    /** 按选择器的顺序排列，沿用已有角色的存储键。 */
    val memberPhotos = listOf(
        MemberPhoto("m3", R.drawable.ic_member_photo_3, "草莓蛋糕和咖啡"),
        MemberPhoto("m2", R.drawable.ic_member_photo_2, "向日葵"),
        MemberPhoto("m8", R.drawable.ic_member_photo_8, "绿植"),
        MemberPhoto("m7", R.drawable.ic_member_photo_7, "牛角面包"),
        MemberPhoto("m1", R.drawable.ic_member_photo_1, "海上帆船"),
        MemberPhoto("m6", R.drawable.ic_member_photo_6, "蓝天下的房子"),
        MemberPhoto("m5", R.drawable.ic_member_photo_5, "椰树沙滩"),
        MemberPhoto("m4", R.drawable.ic_member_photo_4, "白色小狗"),
        MemberPhoto("m9", R.drawable.ic_member_photo_9, "城市建筑")
    )

    /** 当前封面候选。旧 homeN 由 [ExtraBookCover] 兼容映射。 */
    val BOOK_COVERS: List<String> = listOf("home0", "home_savings", "home_columns")

    fun coverRes(icon: String?): Int = ExtraBookCover.drawableOf(icon)

    /** 一级分类图标（icon 字段存枚举名）。 */
    fun categoryRes(icon: String?): Int = CategoryIcon.of(icon)

    /** 二级分类图标：icon 存的是图标 key 或（默认数据里）分类名。 */
    fun subCategoryRes(sub: SubCategoryEntity): Int {
        // 图标可能是内置 key、drawable 资源名或图片路径；未知时回退到按分类名匹配
        CategoryIcon.ofOrNull(sub.icon)?.let { return it }
        return CategoryIcon.ofSubItem(sub.name)
    }

    /** 给圆形图标控件上色：图标 + bg_circle 底色。 */
    private fun apply(view: ImageView, res: Int, detailType: Int, tint: Int) {
        val context = view.context
        val padding = context.resources.getDimensionPixelOffset(R.dimen.icon_padding)
        view.setPadding(padding, padding, padding, padding)
        view.setImageDrawable(
            WidgetUtils.tintedDrawable(context, res, ManageColors.content(context, detailType, tint))
        )
        view.background = WidgetUtils.tintedDrawable(
            context, R.drawable.bg_circle, ManageColors.background(context, detailType, tint)
        )
    }

    /** 图标值可能是图片路径（原版 l3.b.i/j），图片直接铺满，内置图标才上圆底。 */
    fun applyIcon(view: ImageView, icon: String?, res: Int, detailType: Int, tint: Int) {
        if (!CategoryIconBinder.bind(view, icon, res)) apply(view, res, detailType, tint)
    }

    /** 成员头像：内置 m1..m9，也支持相册选来的图片路径（原版 MemberIconActivity 的「从相册中选择」）。 */
    fun applyMember(view: ImageView, icon: String?) {
        val path = CategoryIconBinder.pathOf(icon)
        if (path == null) {
            val photo = memberPhotos.firstOrNull { it.key == icon } ?: memberPhotos.first()
            CategoryIconBinder.bind(view, null, photo.drawable)
        } else {
            Glide.with(view).load(File(path)).circleCrop().error(memberPhotos.first().drawable).into(view)
        }
    }

    fun applyShop(view: ImageView, icon: String?) {
        val drawable = CategoryIcon.ofOrNull(icon) ?: R.drawable.ic_ui_store
        applyIcon(view, icon, drawable, 2, 0)
    }

    fun applyCategory(view: ImageView, category: CategoryEntity) =
        applyIcon(view, category.icon, categoryRes(category.icon), category.detailType, category.tint)

    fun applySubCategory(view: ImageView, sub: SubCategoryEntity) =
        applyIcon(view, sub.icon, subCategoryRes(sub), sub.detailType, sub.tint)
}

/** 长按拖动排序（ItemTouchHelper，仅支持上下移动）。 */
internal object ManageDrag {

    fun attach(
        recyclerView: RecyclerView,
        canDrag: (Int) -> Boolean = { true },
        onMove: (from: Int, to: Int) -> Unit
    ) {
        val callback = object : ItemTouchHelper.Callback() {

            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                val position = viewHolder.bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION || !canDrag(position)) return 0
                return makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION || from == to) return false
                if (!canDrag(from) || !canDrag(to)) return false
                onMove(from, to)
                recyclerView.adapter?.notifyItemMoved(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun isLongPressDragEnabled(): Boolean = true

            override fun isItemViewSwipeEnabled(): Boolean = false
        }
        ItemTouchHelper(callback).attachToRecyclerView(recyclerView)
    }
}


/** 批量模式下显示勾选框并同步选中态（原版 BaseManageChildAdapter.updateCheckBox）。 */
private fun bindSelectionCheck(checkBox: android.widget.CompoundButton, id: Long, selection: ManageSelection?) {
    if (selection == null) {
        checkBox.visibility = View.GONE
        return
    }
    checkBox.visibility = View.VISIBLE
    checkBox.isChecked = selection.contains(id)
}

/** 二级分类行（detail_type_manage_list_item）。 */
internal fun bindSubCategoryRow(
    binding: DetailTypeManageListItemBinding,
    entity: SubCategoryEntity,
    selection: ManageSelection? = null
) {
    binding.tvName.text = entity.name
    ManageIcons.applySubCategory(binding.imgIcon, entity)
    bindSelectionCheck(binding.ckb, entity.id, selection)
    binding.imgMove.visibility = View.GONE
    binding.imgCommonly.visibility = View.GONE
}

/** 标签行（detail_tag_list_item，左侧 # 图标按标签色着色）。 */
internal fun bindTagRow(binding: DetailTagListItemBinding, tag: TagEntity, selection: ManageSelection? = null) {
    binding.tvName.text = tag.name
    WidgetUtils.setCompoundDrawableStart(
        binding.tvName, R.drawable.ic_ui_tag, ManageColors.tagColor(binding.root.context, tag.color)
    )
    bindSelectionCheck(binding.ckb, tag.id, selection)
    binding.imgMove.visibility = View.GONE
}

/** 商家行（detail_shop_list_item）。 */
internal fun bindShopRow(binding: DetailShopListItemBinding, shop: ShopEntity, selection: ManageSelection? = null) {
    binding.tvName.text = shop.name
    ManageIcons.applyShop(binding.img, shop.icon)
    bindSelectionCheck(binding.ckb, shop.id, selection)
    binding.imgMove.visibility = View.GONE
}
