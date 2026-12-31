package dev.shoreninth.rine.misc

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.JsonParser
import dev.shoreninth.rine.data.AppDatabase
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 账单图片的存储与 JSON 编解码（原版 DetailPhotoModel + h4.b 图片目录的裁剪版）。
 *
 * 约定：
 * - 图片保存在 getExternalFilesDir/photo；
 * - [dev.shoreninth.rine.data.entity.DetailEntity.img] 存 JSON，兼容两种历史格式：
 *   原版对象格式 {"s":["a.jpg","b.jpg"]}，以及数组格式 ["a.jpg","b.jpg"]；
 * - 新写入统一用原版对象格式，保证与旧数据/导出兼容。
 */
object DetailPhotoStore {

    const val PHOTO_DIR = "photo"

    private val gson = Gson()

    private data class PhotoModel(val s: List<String>)

    /** 图片目录（不存在时创建）。 */
    fun photoDir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(base, PHOTO_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /** 新建一个不重名的图片文件。 */
    fun newPhotoFile(context: Context): File {
        val dir = photoDir(context)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        var file = File(dir, "img_$stamp.jpg")
        var index = 1
        while (file.exists()) {
            file = File(dir, "img_${stamp}_$index.jpg")
            index++
        }
        return file
    }

    /** 解析 DetailEntity.img。 */
    fun read(img: String?): MutableList<String> {
        val text = img?.trim().orEmpty()
        if (text.isEmpty() || text == "null") return mutableListOf()
        return try {
            when {
                text.startsWith("[") -> {
                    val array = gson.fromJson(text, Array<String>::class.java)
                    array?.filter { it.isNotBlank() }?.toMutableList() ?: mutableListOf()
                }
                text.startsWith("{") -> {
                    val array = JsonParser.parseString(text).asJsonObject.getAsJsonArray("s")
                        ?: return mutableListOf()
                    array.mapNotNull { if (it.isJsonPrimitive) it.asString else null }
                        .filter { it.isNotBlank() }
                        .toMutableList()
                }
                else -> mutableListOf(text)
            }
        } catch (ignored: Exception) {
            mutableListOf()
        }
    }

    /** 序列化为 DetailEntity.img；空列表返回 null（与原版清空图片一致）。 */
    fun encode(images: List<String>): String? {
        val list = images.filter { it.isNotBlank() }
        return if (list.isEmpty()) null else gson.toJson(PhotoModel(list))
    }

    /** 把数据库里的图片项解析成 Glide 可加载的模型：File / Uri / URL 字符串。 */
    fun resolve(context: Context, entry: String): Any? {
        if (entry.isBlank()) return null
        if (entry.startsWith("http://", true) || entry.startsWith("https://", true)) return entry
        if (entry.startsWith("content://") || entry.startsWith("file://")) return Uri.parse(entry)
        val direct = File(entry)
        return if (direct.isAbsolute) direct else File(photoDir(context), entry)
    }

    /** 把图片列表写回明细（detailId <= 0 或未变化时直接返回）。 */
    suspend fun saveDetail(context: Context, detailId: Long, images: List<String>): Boolean {
        if (detailId <= 0L) return false
        val db = AppDatabase.get(context)
        val detail = db.detailDao().findById(detailId) ?: return false
        val encoded = encode(images)
        if (detail.img == encoded) return false
        detail.img = encoded
        detail.lastUpdateTime = System.currentTimeMillis()
        db.detailDao().update(detail)
        return true
    }

    /** 分享前把图片复制到 cache 目录（FileProvider 已覆盖 cache 根目录）。 */
    fun cacheCopy(context: Context, entry: String): File? {
        val model = resolve(context, entry) ?: return null
        val target = File(context.cacheDir, "misc_share_${System.currentTimeMillis()}.jpg")
        return try {
            val input = when (model) {
                is File -> FileInputStream(model)
                is Uri -> context.contentResolver.openInputStream(model)
                else -> null
            } ?: return null
            input.use { source ->
                target.outputStream().use { output -> source.copyTo(output) }
            }
            target
        } catch (ignored: Exception) {
            target.delete()
            null
        }
    }
}
