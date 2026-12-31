package dev.shoreninth.rine.core.util

import android.widget.ImageView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.CircleCrop
import com.bumptech.glide.load.resource.bitmap.CenterCrop
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.entity.AccountEntity

/**
 * 账户图标渲染。
 *
 * 原版 `AccountEntity.icon` 可以是内置图标 key，也可以是图片文件路径
 * （以 `.jpg`/`.png` 结尾）——图片走 Glide，且受 `icon_round_account`
 * （我方 `roundAccountIcon`）控制是否裁成圆形。
 *
 * 我方约定：图片图标的 `icon` 以 `file:` 开头，后接绝对路径。
 */
object AccountIconBinder {

    const val FILE_PREFIX = "file:"

    /** 是否是该账户的「自定义图片图标」。 */
    fun isImage(account: AccountEntity?): Boolean {
        val key = account?.icon ?: return false
        return key.startsWith(FILE_PREFIX) || key.endsWith(".jpg") || key.endsWith(".png")
    }

    /** 自定义图片图标的实际文件；不存在时返回 null。 */
    fun resolveImageFile(context: android.content.Context, key: String?): java.io.File? {
        if (key.isNullOrEmpty()) return null
        val file = if (key.startsWith(FILE_PREFIX)) {
            java.io.File(key.removePrefix(FILE_PREFIX))
        } else if (key.endsWith(".jpg") || key.endsWith(".png")) {
            java.io.File(context.filesDir, key)
        } else {
            return null
        }
        return file.takeIf { it.exists() && it.length() > 0 }
    }

    fun bind(view: ImageView, account: AccountEntity?) {
        if (account != null && isImage(account)) {
            val file = resolveImageFile(view.context, account.icon)
            if (file != null) {
                val round = Settings.get(view.context).roundAccountIcon
                val transform = if (round) CircleCrop() else CenterCrop()
                Glide.with(view)
                    .load(file)
                    .transform(transform)
                    .into(view)
                return
            }
        }
        // 内置图标：直接按资源绘制（清掉可能残留的 Glide 请求）
        try {
            Glide.with(view).clear(view)
        } catch (_: Throwable) {
            // 页面已销毁时忽略
        }
        view.setImageResource(dev.shoreninth.rine.extra.ExtraAccountIcons.of(view.resources, account))
    }

    /** 把相册/裁剪输出的图片复制到应用私有目录，返回 `file:` 形式的 icon 值。 */
    fun importFromPath(context: android.content.Context, path: String?): String? {
        if (path.isNullOrEmpty()) return null
        return try {
            val src = java.io.File(path)
            if (!src.exists()) return null
            val dir = java.io.File(context.filesDir, "account_icons").apply { mkdirs() }
            val file = java.io.File(dir, "icon_" + System.currentTimeMillis() + ".png")
            src.inputStream().use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
            if (file.exists() && file.length() > 0) FILE_PREFIX + file.absolutePath else null
        } catch (_: Throwable) {
            null
        }
    }

    /** 把相册图片复制到应用私有目录，返回 `file:` 形式的 icon 值。 */
    fun importFromUri(context: android.content.Context, uri: android.net.Uri): String? {
        return try {
            val dir = java.io.File(context.filesDir, "account_icons").apply { mkdirs() }
            val file = java.io.File(dir, "icon_" + System.currentTimeMillis() + ".png")
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
            if (file.exists() && file.length() > 0) FILE_PREFIX + file.absolutePath else null
        } catch (_: Throwable) {
            null
        }
    }
}
