package dev.shoreninth.rine.extra

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.core.widget.WidgetUtils
import dev.shoreninth.rine.databinding.DetailIconListGroupItemBinding
import dev.shoreninth.rine.databinding.DetailIconListItemBinding
import dev.shoreninth.rine.databinding.DetailTypeIconActivityBinding
import dev.shoreninth.rine.misc.PhotoPickHelper

/**
 * 分类图标选择（原版 setting/type/TypeIconActivity，布局 detail_type_icon_activity.xml）。
 *
 * 数据：图标分组（原版 l3.b.a("餐饮") 等多组），新工程按可用的 drawable 资源组织：
 * - 「图标」：CategoryEntity.ICONS 里的 15 个内置 key（CategoryIcon.of 可直接映射）；
 * - 「更多图标」：res/drawable 里 ic_type_custom1..N（CategoryIcon.of 通过反射支持）。
 *
 * 交互：点图标 setResult(RESULT_OK, "result"=图标 key) 并关闭；
 * 「从相册选择」入口（tv_photo）走 [PhotoPickHelper] 裁剪后以 200×200 方形图标写库
 * （与分类/商家/角色/账户的图标入口同一口径，见 misc/PhotoPickHelper.squareIcon）。
 */
class TypeIconActivity : XxActivity() {

    private lateinit var binding: DetailTypeIconActivityBinding
    private lateinit var adapter: IconAdapter

    private var selectedKey: String? = null
    private lateinit var photoPicker: PhotoPickHelper

    override fun getAppBarLiftTargetView(view: View?): View? = binding.rvList

    override fun initContentView() {
        binding = DetailTypeIconActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.budget_create_icon)
        selectedKey = intent.getStringExtra(EXTRA_SELECTED)

        val rows = buildRows()
        adapter = IconAdapter(rows, selectedKey) { key -> save(key) }

        val gridLayoutManager = GridLayoutManager(this, SPAN_COUNT)
        gridLayoutManager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int =
                if (adapter.isHeader(position)) SPAN_COUNT else 1
        }
        binding.rvList.layoutManager = gridLayoutManager
        binding.rvList.setHasFixedSize(true)
        binding.rvList.adapter = adapter

        photoPicker = PhotoPickHelper.create(this, square = true, onPicked = { path ->
            if (!path.isNullOrEmpty()) save(path)
        })
        binding.tvPhoto.setOnClickListener { photoPicker.pickFromGallery() }
    }

    private fun save(key: String) {
        setResult(
            Activity.RESULT_OK,
            Intent().putExtra(RESULT_ICON, key)
        )
        finish()
    }

    /** 组装分组行：原版 TypeIconActivity 把十一个分类组去重后放进「图标」一组。 */
    private fun buildRows(): List<IconRow> {
        val rows = mutableListOf<IconRow>()
        rows.add(IconRow.Header(getString(R.string.icon)))
        TypeIconCatalog.ICON_DRAWABLES.forEach { name ->
            val res = drawableId(name)
            if (res != 0) rows.add(IconRow.Icon(name, res))
        }
        return rows
    }

    private fun drawableId(name: String): Int = try {
        R.drawable::class.java.fields.firstOrNull { it.name == name }?.getInt(null) ?: 0
    } catch (e: Exception) {
        0
    }

    /** 列表行：分组标题 / 图标。 */
    private sealed class IconRow {
        data class Header(val title: String) : IconRow()
        data class Icon(val key: String, val res: Int) : IconRow()
    }

    private class IconAdapter(
        private val rows: List<IconRow>,
        private val selected: String?,
        private val onClick: (String) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        fun isHeader(position: Int): Boolean = rows.getOrNull(position) is IconRow.Header

        override fun getItemCount(): Int = rows.size

        override fun getItemViewType(position: Int): Int =
            if (isHeader(position)) TYPE_HEADER else TYPE_ICON

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == TYPE_HEADER) {
                HeaderHolder(DetailIconListGroupItemBinding.inflate(inflater, parent, false))
            } else {
                IconHolder(DetailIconListItemBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val row = rows[position]) {
                is IconRow.Header -> (holder as HeaderHolder).binding.tvName.text = row.title
                is IconRow.Icon -> {
                    val binding = (holder as IconHolder).binding
                    binding.imgIcon.setImageResource(row.res)
                    binding.imgIcon.imageTintList = if (row.key == selected) {
                        ColorStateList.valueOf(WidgetUtils.colorPrimary(binding.root.context))
                    } else {
                        null
                    }
                    binding.root.setOnClickListener { onClick(row.key) }
                }
            }
        }

        private class HeaderHolder(val binding: DetailIconListGroupItemBinding) :
            RecyclerView.ViewHolder(binding.root)

        private class IconHolder(val binding: DetailIconListItemBinding) :
            RecyclerView.ViewHolder(binding.root)

        companion object {
            private const val TYPE_HEADER = 0
            private const val TYPE_ICON = 1
        }
    }

    companion object {
        private const val SPAN_COUNT = 5
        private const val CUSTOM_PREFIX = "ic_type_custom"

        /** 入参：当前选中的图标 key。 */
        const val EXTRA_SELECTED = "init"

        /** 出参（RESULT_OK）：选中的图标 key。 */
        const val RESULT_ICON = "result"

        fun create(context: Context, selected: String?): Intent =
            Intent(context, TypeIconActivity::class.java).putExtra(EXTRA_SELECTED, selected)

        /** 从 Fragment 打开并等待回调（原版 main/budget/e.java 等调用点）。 */
        @Suppress("DEPRECATION")
        fun startForResult(fragment: Fragment, selected: String?, requestCode: Int) {
            fragment.startActivityForResult(create(fragment.requireContext(), selected), requestCode)
        }

        /** 从 Activity 打开并等待回调。 */
        @Suppress("DEPRECATION")
        fun startForResult(activity: Activity, selected: String?, requestCode: Int) {
            activity.startActivityForResult(create(activity, selected), requestCode)
        }

        /** 直接打开（不需要回调时）。 */
        fun start(context: Context, selected: String? = null) {
            val intent = create(context, selected)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
