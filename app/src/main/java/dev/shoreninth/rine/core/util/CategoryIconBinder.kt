package dev.shoreninth.rine.core.util

import android.content.Context
import android.net.Uri
import android.widget.ImageView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.CenterCrop
import com.bumptech.glide.load.resource.bitmap.CircleCrop
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.widget.WidgetUtils

/**
 * 分类 / 商家自定义图标渲染，对齐原版 `l3.b.f/i/j`：
 *
 * - 原版 `icon` 以 `.jpg`/`.png` 结尾时视为图片路径，清掉圆形背景与 padding 后用 Glide 铺满；
 * - 其余值是内置图标 key，仍走 [CategoryIcon] 的 drawable 映射。
 *
 * 我方新选择的图片写到应用私有目录，返回绝对路径（不带 `file:`），与原版字段格式一致。
 */
object CategoryIconBinder {

    /** 兼容旧数据里可能带上的 `file:` 前缀。 */
    const val FILE_PREFIX = "file:"

    fun isImage(icon: String?): Boolean {
        if (icon.isNullOrEmpty()) return false
        val path = icon.removePrefix(FILE_PREFIX)
        return path.endsWith(".png", ignoreCase = true) || path.endsWith(".jpg", ignoreCase = true) ||
            path.endsWith(".jpeg", ignoreCase = true)
    }

    fun pathOf(icon: String?): String? = icon?.removePrefix(FILE_PREFIX)?.takeIf { isImage(it) }

    /**
     * 渲染图标。
     *
     * @return true 表示渲染的是自定义图片（调用方不要再给 ImageView 设 tint）
     */
    fun bind(view: ImageView, icon: String?, builtInRes: Int = CategoryIcon.of(icon)): Boolean {
        val path = pathOf(icon)
        if (path != null) {
            val round = Settings.get(view.context).roundCategoryIcon
            view.setPadding(0, 0, 0, 0)
            view.background = null
            view.imageTintList = null
            Glide.with(view)
                .load(java.io.File(path))
                .transform(if (round) CircleCrop() else CenterCrop())
                .into(view)
            return true
        }
        try {
            Glide.with(view).clear(view)
        } catch (_: Throwable) {
            // 页面销毁后忽略
        }
        view.setImageResource(builtInRes)
        return false
    }

    /** 手动和自动记账的分类标题共用图标，切回内置图标时还原自定义图片移除的底色与留白。 */
    fun bindEntryIcon(view: ImageView, key: String?, name: String) {
        if (bind(view, key, CategoryIcon.ofOrNull(key) ?: CategoryIcon.ofSubItem(name))) return
        if (view.background == null) {
            val padding = WidgetUtils.dp(view.context, 8f)
            view.setBackgroundResource(R.drawable.ot_tile)
            view.setPadding(padding, padding, padding, padding)
        }
    }

    /** 把相册/裁剪结果复制到私有目录，返回原版风格的绝对路径。 */
    fun importFromUri(context: Context, uri: Uri): String? = try {
        val dir = java.io.File(context.filesDir, "category_icons").apply { mkdirs() }
        val file = java.io.File(dir, "icon_" + System.currentTimeMillis() + ".png")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        if (file.exists() && file.length() > 0L) file.absolutePath else null
    } catch (_: Throwable) {
        null
    }
}
