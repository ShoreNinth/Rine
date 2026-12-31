package dev.shoreninth.rine.transfer.export

import android.content.Context
import com.google.gson.Gson
import dev.shoreninth.rine.transfer.TransferPrefs

/**
 * 导出字段配置，逐项对齐原版 4.0.8 的 `setting/export/vm/ExportConfig`。
 *
 * 原版把这份配置序列化后存在 AppConfigEntity（表 app_config，键 `export_config`）；
 * 本工程为避免改动 data 包与 DAO，改存 SharedPreferences（见 [TransferPrefs.exportConfigJson]），
 * 语义一致：默认全选，「高级设置 - 导出的字段」勾选后立即生效。
 */
data class ExportConfig(
    var book: Boolean = true,
    var date: Boolean = true,
    var type: Boolean = true,
    var itemType: Boolean = true,
    var amount: Boolean = true,
    var account: Boolean = true,
    var preferential: Boolean = true,
    var refund: Boolean = true,
    var currency: Boolean = true,
    var shop: Boolean = true,
    var member: Boolean = true,
    var bx: Boolean = true,
    var include: Boolean = true,
    var budget: Boolean = true,
    var tag: Boolean = true,
    var remark: Boolean = true,
    var picture: Boolean = true,
    var link: Boolean = true
) {

    /** 字段开关（下标与 [labels] 一一对应）。 */
    fun values(): BooleanArray = booleanArrayOf(
        book, date, type, itemType, amount, account, preferential, refund, currency,
        shop, member, bx, include, budget, tag, remark, picture, link
    )

    /** 按 export_config 数组下标改写单个字段（高级设置里的「导出的字段」多选框）。 */
    fun set(index: Int, value: Boolean) {
        when (index) {
            0 -> book = value
            1 -> date = value
            2 -> type = value
            3 -> itemType = value
            4 -> amount = value
            5 -> account = value
            6 -> preferential = value
            7 -> refund = value
            8 -> currency = value
            9 -> shop = value
            10 -> member = value
            11 -> bx = value
            12 -> include = value
            13 -> budget = value
            14 -> tag = value
            15 -> remark = value
            16 -> picture = value
            17 -> link = value
        }
    }

    fun applyValues(checked: BooleanArray) {
        book = checked.getOrElse(0) { true }
        date = checked.getOrElse(1) { true }
        type = checked.getOrElse(2) { true }
        itemType = checked.getOrElse(3) { true }
        amount = checked.getOrElse(4) { true }
        account = checked.getOrElse(5) { true }
        preferential = checked.getOrElse(6) { true }
        refund = checked.getOrElse(7) { true }
        currency = checked.getOrElse(8) { true }
        shop = checked.getOrElse(9) { true }
        member = checked.getOrElse(10) { true }
        bx = checked.getOrElse(11) { true }
        include = checked.getOrElse(12) { true }
        budget = checked.getOrElse(13) { true }
        tag = checked.getOrElse(14) { true }
        remark = checked.getOrElse(15) { true }
        picture = checked.getOrElse(16) { true }
        link = checked.getOrElse(17) { true }
    }

    /** 至少保留一个字段，否则导出的表格没有内容。 */
    fun isValid(): Boolean = values().any { it }

    companion object {
        /** 与 res/values/arrays.xml 的 `export_config` 一致（字段勾选弹窗用）。 */
        val labels: List<String> = listOf(
            "账本", "日期", "大类", "小类", "金额", "账户", "优惠", "退款", "币种",
            "商家", "角色", "报销", "收支统计设置", "预算统计设置", "标签", "备注", "图片名", "关联标记"
        )

        private val gson = Gson()

        /** 读取配置（读不到或解析失败时返回默认全选）。 */
        fun load(context: Context): ExportConfig {
            val json = TransferPrefs.get(context).exportConfigJson ?: return ExportConfig()
            return try {
                gson.fromJson(json, ExportConfig::class.java) ?: ExportConfig()
            } catch (e: Exception) {
                ExportConfig()
            }
        }

        fun save(context: Context, config: ExportConfig) {
            TransferPrefs.get(context).exportConfigJson = gson.toJson(config)
        }

        /** 字段名 -> 中文标签（导出说明 / 调试用）。 */
        fun describe(config: ExportConfig): String {
            val list = ArrayList<String>()
            val values = config.values()
            labels.forEachIndexed { index, label ->
                if (values.getOrElse(index) { false }) list.add(label)
            }
            return list.joinToString("、")
        }
    }
}
