package dev.shoreninth.rine.detail.widget

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.ViewGroup
import com.google.android.material.chip.ChipGroup
import dev.shoreninth.rine.R

/**
 * 明细页功能 Chip 组（原版 com.cxincx.xxjz.detail.widget.DetailActionChipGroup）。
 *
 * 类型 0..7：0 基础功能、1 分类、2 成员、3 账户、4 标签、
 * 5 优惠/手续费/利息（同一类型出 3 个 chip）、6 还款日期、7 其他。
 *
 * 原版 chip 的显示顺序与隐藏状态来自全局配置 `x9.d.s()`（DetailActionConfig）：
 * 记账页从 ConfigEntity.detailAction（JSON，见 manage/DetailActionConfigActivity）解析出
 * type -> Config(order, hide) 后传给 [buildChips]，与原版 b(int,int) 里 setConfig 一致。
 */
open class DetailActionChipGroup @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : ChipGroup(context, attrs, defStyleAttr) {

    var chip0: DetailActionChip? = null
        private set
    var chip1: DetailActionChip? = null
        private set
    var chip2: DetailActionChip? = null
        private set
    var chip3: DetailActionChip? = null
        private set
    var chip4: DetailActionChip? = null
        private set
    var chipPreferentialNone: DetailActionChip? = null
        private set
    var chipHandlingFee: DetailActionChip? = null
        private set
    var chipInterest: DetailActionChip? = null
        private set
    var chip6: DetailActionChip? = null
        private set
    var chip7: DetailActionChip? = null
        private set

    /** 创建某个类型的 chip（原版 b(int,int)）；configs 为真实配置，缺省时 order = type。 */
    fun createChip(
        type: Int,
        subType: Int,
        configs: Map<Int, DetailActionChip.Config> = emptyMap()
    ): DetailActionChip {
        val chip = LayoutInflater.from(context)
            .inflate(R.layout.detail_action_chip_view, this, false) as DetailActionChip
        chip.config = configs[type] ?: DetailActionChip.Config(order = type)
        when (type) {
            0 -> chip0 = chip
            1 -> chip1 = chip
            2 -> chip2 = chip
            3 -> chip3 = chip
            4 -> chip4 = chip
            5 -> when (subType) {
                0 -> {
                    chip.setText(R.string.detail_create_preferential_none)
                    chipPreferentialNone = chip
                }
                2 -> {
                    chip.setText(R.string.detail_create_handling_fee)
                    chipHandlingFee = chip
                }
                3 -> {
                    chip.setText(R.string.detail_create_interest)
                    chipInterest = chip
                }
            }
            6 -> {
                chip.setText(R.string.detail_create_borrow_date_repay)
                chip6 = chip
            }
            7 -> chip7 = chip
            else -> throw IllegalArgumentException("chip type error: $type $subType")
        }
        return chip
    }

    /** 按类型顺序创建全部 chip 并添加到组里（原版 c(boolean)）。 */
    fun buildChips(skipType1: Boolean, configs: Map<Int, DetailActionChip.Config> = emptyMap()) {
        val chips = ArrayList<DetailActionChip>()
        for (type in 0..7) {
            if (skipType1 && type == 1) continue
            if (type == 5) {
                chips.add(createChip(type, 0, configs))
                chips.add(createChip(type, 2, configs))
                chips.add(createChip(type, 3, configs))
            } else {
                chips.add(createChip(type, 0, configs))
            }
        }
        chips.sort()
        chips.forEach { addView(it) }
    }

    // ---- 原版方法名 / 字段名（页面代码移植期保留） ----

    /** 原版 b(int, int)。 */
    fun b(
        type: Int,
        subType: Int,
        configs: Map<Int, DetailActionChip.Config> = emptyMap()
    ): DetailActionChip = createChip(type, subType, configs)

    /** 原版 c(boolean)。 */
    fun c(skipType1: Boolean, configs: Map<Int, DetailActionChip.Config> = emptyMap()) =
        buildChips(skipType1, configs)

    /** 原版字段 l：类型 0。 */
    @Suppress("PropertyName")
    val l: DetailActionChip? get() = chip0

    /** 原版字段 m：类型 1。 */
    @Suppress("PropertyName")
    val m: DetailActionChip? get() = chip1

    /** 原版字段 n：类型 2。 */
    @Suppress("PropertyName")
    val n: DetailActionChip? get() = chip2

    /** 原版字段 p：类型 3。 */
    @Suppress("PropertyName")
    val p: DetailActionChip? get() = chip3

    /** 原版字段 o：类型 4。 */
    @Suppress("PropertyName")
    val o: DetailActionChip? get() = chip4

    /** 原版字段 q：无优惠（类型 5 / 子类型 0）。 */
    @Suppress("PropertyName")
    val q: DetailActionChip? get() = chipPreferentialNone

    /** 原版字段 r：手续费（类型 5 / 子类型 2）。 */
    @Suppress("PropertyName")
    val r: DetailActionChip? get() = chipHandlingFee

    /** 原版字段 s：利息（类型 5 / 子类型 3）。 */
    @Suppress("PropertyName")
    val s: DetailActionChip? get() = chipInterest

    /** 原版字段 t：类型 6。 */
    @Suppress("PropertyName")
    val t: DetailActionChip? get() = chip6

    /** 原版字段 u：类型 7。 */
    @Suppress("PropertyName")
    val u: DetailActionChip? get() = chip7
}
