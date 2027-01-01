package dev.shoreninth.rine.extra

import android.content.Context
import android.widget.ImageView
import com.bumptech.glide.Glide
import dev.shoreninth.rine.R
import dev.shoreninth.rine.misc.DetailPhotoStore
import java.io.File

/** 账本模板（原版 book/m：名称 = h4.b.F(type)、封面 = h4.b.z(type)、副标题 = 传入的说明）。 */
data class ExtraBookTemplate(
    /** 模板 id（原版 h4.b 的 type：0 日常 / 1 空白 / 2 生意 / 3 旅行 / 4 人情 / 5 宝宝 / 6 汽车）。 */
    val type: Int,
    val name: String,
    val subName: String,
    /** 封面 key（home0 / home_savings / home_columns）。 */
    val cover: String
)

object ExtraBookTemplates {

    /** 顺序与原版 BookTemplateActivity.initViewModel 一致。 */
    val list: List<ExtraBookTemplate> = listOf(
        ExtraBookTemplate(0, "日常账本", "餐饮、交通、购物、居家、医疗、教育等", "home0"),
        ExtraBookTemplate(2, "生意账本", "进货采购、人工支出、店面租金等", "home_columns"),
        ExtraBookTemplate(4, "人情账本", "礼金红包、物品、孝敬、请客等", "home_savings"),
        ExtraBookTemplate(3, "旅行账本", "旅游团费、酒店住宿、吃喝、交通出行等", "home0"),
        ExtraBookTemplate(5, "宝宝账本", "宝宝生活、宝宝服饰、宝宝玩具等", "home_savings"),
        ExtraBookTemplate(6, "汽车账本", "油费电费、保养维修、车款车贷等", "home_columns"),
        ExtraBookTemplate(1, "空白账本", "无内置收支类别", "home0")
    )

    fun of(type: Int): ExtraBookTemplate =
        list.firstOrNull { it.type == type } ?: list.first()

    /** 原版 h4.b.F：模板名。 */
    fun nameOf(type: Int): String = when (type) {
        2 -> "生意账本"
        1 -> "空白账本"
        3 -> "旅行账本"
        4 -> "人情账本"
        5 -> "宝宝账本"
        6 -> "汽车账本"
        else -> "日常账本"
    }

    fun coverOf(type: Int): String = of(type).cover
}

/**
 * 账本封面（AccountBookEntity.icon 里存的就是这里的 key）。
 *
 * 口径与原版 utils/b.m(context, str, imageView) 一致：
 * - 空 → home0，"c" → 选取自定义图片，"home" 前缀标识内置封面。
 * - 其它值当作图片文件名，从 getExternalFilesDir/photo 加载（自定义封面）。
 */
object ExtraBookCover {

    // 旧账本仍可能保存 home1..home17，统一映射到新的玻璃封面。
    val list = listOf("", "home_savings", "home_columns", "c")

    fun artwork(key: String?, default: Int = R.drawable.oentap_azure): Int? = when (key) {
        null, "", "home0" -> default
        "home_savings" -> R.drawable.oentap_savings
        "home_columns" -> R.drawable.oentap_columns
        else -> legacyArtwork(key)
    }

    /** 旧 homeN 封面按序号循环映射到三张新封面，保留旧账本的封面差异。 */
    private fun legacyArtwork(key: String): Int? {
        if (!key.startsWith("home")) return null
        val index = key.removePrefix("home").toIntOrNull() ?: return null
        return when (index % 3) {
            0 -> R.drawable.oentap_azure
            1 -> R.drawable.oentap_savings
            else -> R.drawable.oentap_columns
        }
    }

    /** 封面对应的 drawable；文件封面返回占位图。 */
    fun drawableOf(key: String?): Int = when {
        key == "c" -> R.drawable.ic_ui_cover_picker
        else -> artwork(key) ?: R.drawable.ic_custom_cover
    }

    /** 是否是「自定义图片封面」。 */
    fun isCustomImage(key: String?): Boolean =
        !key.isNullOrEmpty() && key != "c" && !key.startsWith("home") &&
            !key.startsWith("http")

    /** 把封面画到 ImageView：内置封面走 drawable，自定义图片走 src（Glide）。 */
    fun load(context: Context, key: String?, imageView: ImageView) {
        if (!isCustomImage(key) && key?.startsWith("http") != true) {
            Glide.with(imageView).load(drawableOf(key)).centerCrop().into(imageView)
            return
        }
        val model: Any? = if (key!!.startsWith("http")) {
            key
        } else {
            val file = File(DetailPhotoStore.photoDir(context), key)
            if (file.exists()) file else null
        }
        if (model == null) {
            imageView.setImageResource(R.drawable.ic_custom_cover)
            return
        }
        Glide.with(imageView)
            .load(model)
            .placeholder(R.drawable.ic_custom_cover)
            .error(R.drawable.ic_custom_cover)
            .centerCrop()
            .into(imageView)
    }
}
