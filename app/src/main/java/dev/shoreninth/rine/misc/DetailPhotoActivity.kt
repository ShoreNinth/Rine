package dev.shoreninth.rine.misc

import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.chooseOne
import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetDialog
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.DetailPhotoActivityBinding
import dev.shoreninth.rine.databinding.DetailPhotoSortDialogBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch

/**
 * 明细图片查看（原版 detail/DetailPhotoActivity，布局 detail_photo_activity.xml）。
 *
 * - PhotoViewPager 左右滑动 + PageIndicatorView 指示器 + 大图双指/双击缩放（PhotoZoomView）；
 * - 可编辑时右上菜单：添加（拍照/相册 + UCrop 裁剪）、删除当前图片、分享；
 * - FAB 打开「图片管理」底部弹窗：点击切换大图、长按拖动排序（detail_photo_sort_dialog.xml）；
 * - 图片来自 DetailEntity.img（JSON），变更立即写回数据库。
 *
 * 与原版一致的行为：
 * - 「自动删除相册原图」（image_auto_delete）由 PhotoPickHelper 统一实现（选图/拍照后询问删除源文件）；
 * - 删除图片只从列表移除、不删除磁盘文件（避免误删用户相册/文件）。
 */
class DetailPhotoActivity : XxActivity() {

    private lateinit var binding: DetailPhotoActivityBinding

    private val images = mutableListOf<String>()
    private var detailId = 0L
    private var editable = true
    private var initialIndex = 0
    private var started = false
    private var lastSaved: String? = null

    private lateinit var pagerAdapter: PhotoPagerAdapter
    private lateinit var picker: PhotoPickHelper

    override fun initContentView() {
        binding = DetailPhotoActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun getAppBarLiftTargetView(view: View?): View? = null

    override fun initView(savedInstanceState: Bundle?) {
        // 原版 Manifest label = setting_item_show_image（图片）
        toolbar.title = getString(R.string.setting_item_show_image)
        detailId = intent.getLongExtra(EXTRA_DETAIL_ID, 0L)
        editable = intent.getBooleanExtra(EXTRA_EDITABLE, true)
        initialIndex = intent.getIntExtra(EXTRA_INDEX, 0)
        // 必须在 Activity STARTED 之前注册 ActivityResultLauncher，故放在 initView 里创建
        picker = PhotoPickHelper.create(
            this,
            onPicked = { path -> if (!path.isNullOrEmpty()) addImage(path) },
            onError = { res -> toast(getString(res)) }
        )
        val initialImages = intent.getStringArrayListExtra(EXTRA_IMAGES)
        if (!initialImages.isNullOrEmpty()) {
            images.addAll(initialImages)
            setup()
        } else if (detailId > 0L) {
            lifecycleScope.launch {
                val detail = AppDatabase.get(this@DetailPhotoActivity).detailDao().findById(detailId)
                images.addAll(DetailPhotoStore.read(detail?.img))
                setup()
            }
        } else {
            finish()
        }
    }

    override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
        // 原版 DetailPhotoActivity：可编辑时才有「添加 / 删除 / 分享」三项
        if (editable) menuInflater.inflate(R.menu.activity_menu_photo, menu)
        return true
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            R.id.action_add -> {
                showAddDialog()
                true
            }
            R.id.action_delete -> {
                confirmDelete()
                true
            }
            R.id.action_share -> {
                // 原版 DetailPhotoActivity.showShareDialog：弹「分享 / 保存至相册」两项
                showShareDialog()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun setup() {
        if (started || isFinishingOrDestroyed()) return
        started = true
        if (images.isEmpty()) {
            finish()
            return
        }
        lastSaved = DetailPhotoStore.encode(images)

        // 菜单在 onCreateOptionsMenu 里声明：setupToolbar() 已经 setSupportActionBar，
        // 这里再 toolbar.inflateMenu 会被 ActionBar 覆盖（同 DetailListActivity 的注释）。
        invalidateOptionsMenu()

        pagerAdapter = PhotoPagerAdapter()
        binding.viewpager.adapter = pagerAdapter
        binding.viewpager.addOnPageChangeListener(object : ViewPager.SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) {
                updateIndicator()
            }
        })
        binding.viewpager.currentItem = initialIndex.coerceIn(0, images.lastIndex)
        binding.indicator.setViewPager(binding.viewpager)
        binding.indicator.setCount(images.size)
        updateIndicator()
        binding.fab.setOnClickListener { showSortDialog() }
    }

    /**
     * 原版 detail/q0.java ImageAdapter 单击：隐藏/显示顶栏、页码指示器与 FAB；隐藏时根布局转黑
     * （对应原版 appBarLayout 的 slide_out_to_top 与根布局 setBackgroundColor(MEASURED_STATE_MASK)）。
     */
    private fun toggleChrome() {
        val hide = appBarLayout.visibility == View.VISIBLE
        val target = if (hide) View.GONE else View.VISIBLE
        appBarLayout.visibility = target
        binding.indicator.visibility = target
        binding.fab.visibility = target
        binding.root.setBackgroundColor(if (hide) Color.BLACK else Color.TRANSPARENT)
    }

    // ===== 图片操作 =====

    private fun addImage(path: String) {
        images.add(path)
        pagerAdapter.notifyDataSetChanged()
        binding.viewpager.setCurrentItem(images.lastIndex, true)
        updateIndicator()
        saveIfNeeded()
    }

    private fun confirmDelete() {
        if (images.isEmpty()) return
        showLedgerMessage(getText(R.string.action_delete), getText(R.string.detail_photo_delete)) { deleteCurrent() }
    }

    private fun deleteCurrent() {
        val index = binding.viewpager.currentItem
        if (index !in images.indices) return
        images.removeAt(index)
        pagerAdapter.notifyDataSetChanged()
        if (images.isEmpty()) {
            saveIfNeeded()
            finish()
            return
        }
        binding.viewpager.setCurrentItem(index.coerceAtMost(images.lastIndex), false)
        updateIndicator()
        saveIfNeeded()
    }

    private fun showAddDialog() {
        // 原版 dialog.d.k(activity, c.detail_photo_select_items)：无标题的列表弹窗
        chooseOne("添加图片", resources.getStringArray(R.array.detail_photo_select_items).toList(), -1) { which ->
            when (which) {
                0 -> picker.takePhoto()
                else -> picker.pickFromGallery()
            }
        }
    }

    /** 原版 DetailPhotoActivity.showShareDialog + arrays detail_photo_share：分享 / 保存至相册。 */
    private fun showShareDialog() {
        val items = resources.getStringArray(R.array.detail_photo_share)
        chooseOne("图片操作", items.toList(), -1) { which ->
            if (which == 0) {
                shareCurrent()
            } else {
                saveCurrentToAlbum()
            }
        }
    }

    /**
     * 原版 f0.java case10 的 else 分支：非 http 图片走 MediaStore 存相册。
     * 本地图片文件直接复制进相册；http 图片先下载再存（本工程封面/明细图都是本地文件，
     * http 分支复用同一条 File 路径，下载失败按保存失败提示）。
     */
    private fun saveCurrentToAlbum() {
        val entry = images.getOrNull(binding.viewpager.currentItem) ?: return
        lifecycleScope.launch {
            val file = DetailPhotoStore.cacheCopy(this@DetailPhotoActivity, entry)
            if (file == null) {
                toast(getString(R.string.detail_photo_alarm_error))
                return@launch
            }
            val saved = kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching { saveToGallery(file) }.getOrNull()
            }
            // 原版保存成功无专门文案（走 Toaster 的通用提示），这里复用既有「保存成功」
            toast(
                if (saved != null) getString(R.string.save_success)
                else getString(R.string.detail_photo_save_camera_fail, "")
            )
        }
    }

    /** 把图片文件写进系统相册（Pictures/一点记），返回相册里的 uri。 */
    private fun saveToGallery(file: java.io.File): android.net.Uri? {
        val resolver = contentResolver
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, file.name)
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                put(
                    android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                    android.os.Environment.DIRECTORY_PICTURES + "/" + getString(R.string.app_name)
                )
            }
        }
        val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return null
        resolver.openOutputStream(uri)?.use { output ->
            file.inputStream().use { input -> input.copyTo(output) }
        } ?: return null
        return uri
    }

    private fun shareCurrent() {
        val entry = images.getOrNull(binding.viewpager.currentItem) ?: return
        val file = DetailPhotoStore.cacheCopy(this, entry)
        if (file == null) {
            toast(getString(R.string.detail_photo_alarm_error))
            return
        }
        val authority = packageName + ".fileprovider"
        val uri = try {
            FileProvider.getUriForFile(this, authority, file)
        } catch (e: Exception) {
            toast(getString(R.string.detail_photo_alarm_error))
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(intent, getString(R.string.base_action_share)))
        } catch (e: Exception) {
            toast(getString(R.string.detail_photo_alarm_error))
        }
    }

    private fun updateIndicator() {
        if (!::pagerAdapter.isInitialized) return
        binding.indicator.setCount(images.size)
        binding.indicator.setSelection(binding.viewpager.currentItem)
        binding.indicator.visibility = if (images.size > 1) View.VISIBLE else View.GONE
    }

    /** 变更立即写回 DetailEntity.img（detailId<=0 表示只是预览/由调用方接收结果）。 */
    private fun saveIfNeeded() {
        if (detailId <= 0L) return
        val snapshot = images.toList()
        val encoded = DetailPhotoStore.encode(snapshot)
        if (encoded == lastSaved) return
        lastSaved = encoded
        val context = applicationContext
        lifecycleScope.launch(Dispatchers.IO + NonCancellable) {
            DetailPhotoStore.saveDetail(context, detailId, snapshot)
        }
    }

    // ===== 排序弹窗 =====

    private fun showSortDialog() {
        if (images.isEmpty()) return
        val dialog = BottomSheetDialog(this)
        val sortBinding = DetailPhotoSortDialogBinding.inflate(layoutInflater)
        dialog.setContentView(sortBinding.root)
        val sortAdapter = SortAdapter { index ->
            binding.viewpager.setCurrentItem(index.coerceIn(0, images.lastIndex), false)
            dialog.dismiss()
        }
        sortBinding.rvList.layoutManager = GridLayoutManager(this, 4)
        sortBinding.rvList.adapter = sortAdapter

        val callback = object : ItemTouchHelper.Callback() {
            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                val position = viewHolder.bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION || position !in images.indices) return 0
                return makeMovementFlags(
                    ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
                    0
                )
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from !in images.indices || to !in images.indices || from == to) return false
                images.add(to, images.removeAt(from))
                sortAdapter.notifyItemMoved(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun isLongPressDragEnabled(): Boolean = true

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                pagerAdapter.notifyDataSetChanged()
                updateIndicator()
                saveIfNeeded()
            }
        }
        ItemTouchHelper(callback).attachToRecyclerView(sortBinding.rvList)
        dialog.show()
    }

    // ===== 生命周期 =====

    override fun onPause() {
        saveIfNeeded()
        super.onPause()
    }

    @Suppress("DEPRECATION")
    override fun finish() {
        saveIfNeeded()
        if (detailId <= 0L && started) {
            setResult(RESULT_OK, Intent().putStringArrayListExtra(EXTRA_RESULT, ArrayList(images)))
        }
        super.finish()
        overridePendingTransition(0, R.anim.photo_out)
    }

    private fun toast(message: CharSequence) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    // ===== 大图适配器 =====

    private inner class PhotoPagerAdapter : PagerAdapter() {

        override fun getCount(): Int = images.size

        override fun isViewFromObject(view: View, obj: Any): Boolean = view === obj

        override fun instantiateItem(container: ViewGroup, position: Int): Any {
            val view = PhotoZoomView(container.context)
            view.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            // 原版 detail/q0.java 单击切换沉浸、detail/p0.java 长按弹分享
            view.onSingleTap = { toggleChrome() }
            view.onLongPress = { shareCurrent() }
            val entry = images.getOrNull(position)
            val model = if (entry == null) null else DetailPhotoStore.resolve(this@DetailPhotoActivity, entry)
            Glide.with(view)
                .load(model)
                .placeholder(R.drawable.ic_image_outline)
                .error(R.drawable.ic_image_outline)
                .into(view)
            container.addView(view)
            return view
        }

        override fun destroyItem(container: ViewGroup, position: Int, obj: Any) {
            container.removeView(obj as View)
        }

        override fun getItemPosition(obj: Any): Int = PagerAdapter.POSITION_NONE
    }

    private inner class SortAdapter(private val onItemClick: (Int) -> Unit) :
        RecyclerView.Adapter<SortHolder>() {

        override fun getItemCount(): Int = images.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SortHolder {
            val size = ((resources.displayMetrics.widthPixels - dp(2) * 5) / 4).coerceAtLeast(dp(48))
            val image = ImageView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(size, size)
                scaleType = ImageView.ScaleType.CENTER_CROP
                setPadding(dp(2), dp(2), dp(2), dp(2))
            }
            return SortHolder(image)
        }

        override fun onBindViewHolder(holder: SortHolder, position: Int) {
            val entry = images.getOrNull(position) ?: return
            Glide.with(holder.image)
                .load(DetailPhotoStore.resolve(this@DetailPhotoActivity, entry))
                .placeholder(R.drawable.ic_image_outline)
                .error(R.drawable.ic_image_outline)
                .into(holder.image)
            holder.image.setOnClickListener {
                val index = holder.bindingAdapterPosition
                if (index != RecyclerView.NO_POSITION) onItemClick(index)
            }
        }
    }

    private class SortHolder(val image: ImageView) : RecyclerView.ViewHolder(image)

    companion object {
        const val EXTRA_IMAGES = "init"
        const val EXTRA_INDEX = "init2"
        const val EXTRA_DETAIL_ID = "init3"
        const val EXTRA_EDITABLE = "init4"
        const val EXTRA_RESULT = "result"

        fun createIntent(
            context: Context,
            images: ArrayList<String>,
            index: Int,
            detailId: Long,
            editable: Boolean
        ): Intent = Intent(context, DetailPhotoActivity::class.java)
            .putStringArrayListExtra(EXTRA_IMAGES, images)
            .putExtra(EXTRA_INDEX, index)
            .putExtra(EXTRA_DETAIL_ID, detailId)
            .putExtra(EXTRA_EDITABLE, editable)

        /** 从明细的 img 字段直接打开（原版 DetailPhotoActivity.start）。 */
        fun start(
            context: Context,
            detail: DetailEntity,
            index: Int = 0,
            editable: Boolean = true,
            view: View? = null
        ) {
            val images = ArrayList(DetailPhotoStore.read(detail.img))
            if (images.isEmpty()) return
            val intent = createIntent(context, images, index, detail.id, editable)
            if (context !is Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return
            }
            if (view != null && view.width > 0 && view.height > 0) {
                try {
                    val options = ActivityOptions.makeScaleUpAnimation(view, 0, 0, view.width, view.height)
                    context.startActivity(intent, options.toBundle())
                    return
                } catch (ignored: Exception) {
                    // 动画参数异常时退回普通启动
                }
            }
            context.startActivity(intent)
        }

        /** 只有明细 id 时打开（图片在页面内异步读取）。 */
        fun startByDetail(context: Context, detailId: Long, index: Int = 0, editable: Boolean = true) {
            val intent = Intent(context, DetailPhotoActivity::class.java)
                .putExtra(EXTRA_DETAIL_ID, detailId)
                .putExtra(EXTRA_INDEX, index)
                .putExtra(EXTRA_EDITABLE, editable)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
