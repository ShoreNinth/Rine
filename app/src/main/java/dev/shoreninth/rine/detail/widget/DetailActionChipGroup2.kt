package dev.shoreninth.rine.detail.widget

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.google.android.material.chip.ChipGroup
import dev.shoreninth.rine.R

/**
 * 自动记账页面的功能 Chip 组（原版 com.cxincx.xxjz.detail.widget.DetailActionChipGroup2）。
 *
 * 类型 8..15：8 报销、9 退款、10 分期、11 预收、12 自定义、13 转入报销、
 * 14 转入退款支出、15 转入预收支出。
 */
open class DetailActionChipGroup2 @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : ChipGroup(context, attrs, defStyleAttr) {

    var chip8: DetailActionChip? = null
        private set
    var chip9: DetailActionChip? = null
        private set
    var chip10: DetailActionChip? = null
        private set
    var chip11: DetailActionChip? = null
        private set
    var chip12: DetailActionChip? = null
        private set
    var chip13: DetailActionChip? = null
        private set
    var chip14: DetailActionChip? = null
        private set
    var chip15: DetailActionChip? = null
        private set

    /** 创建 8..15 号 chip（原版 b(boolean)），includeAuto 为 true 时含 13..15。 */
    fun buildChips(includeAuto: Boolean, configs: Map<Int, DetailActionChip.Config> = emptyMap()) {
        val chips = ArrayList<DetailActionChip>()
        val maxType = if (includeAuto) 15 else 12
        for (type in 8..maxType) {
            val chip = LayoutInflater.from(context)
                .inflate(R.layout.detail_action_chip_view, this, false) as DetailActionChip
            // 原版默认配置（DetailActionConfig.a()）里 11 号"预收入"排到最前、其余 order+1
            chip.config = configs[type]
                ?: DetailActionChip.Config(order = if (type == 11) 8 else type + 1)
            chip.visibility = View.GONE
            when (type) {
                8 -> {
                    chip.setText(R.string.bx_none)
                    chip8 = chip
                }
                9 -> {
                    chip.setText(R.string.detail_refund_amount_none)
                    chip9 = chip
                }
                10 -> {
                    chip.setText(R.string.cycle_installment_none)
                    chip.updateTextColor(false)
                    chip10 = chip
                }
                11 -> {
                    chip.setText(R.string.pre_income_none)
                    chip11 = chip
                }
                12 -> chip12 = chip
                13 -> {
                    chip13 = chip
                    chip.setText(R.string.auto_income_to_bx)
                    chip.updateTextColor(false)
                }
                14 -> {
                    chip14 = chip
                    chip.setText(R.string.auto_income_to_refund_speeding)
                    chip.updateTextColor(false)
                }
                else -> {
                    chip15 = chip
                    chip.setText(R.string.auto_income_to_pre_speeding)
                    chip.updateTextColor(false)
                }
            }
            chips.add(chip)
        }
        chips.sort()
        chips.forEach { addView(it) }
    }

    // ---- 原版方法名 / 字段名（页面代码移植期保留） ----

    /** 原版 b(boolean)。 */
    fun b(includeAuto: Boolean, configs: Map<Int, DetailActionChip.Config> = emptyMap()) =
        buildChips(includeAuto, configs)

    /** 原版字段 l：类型 8。 */
    @Suppress("PropertyName")
    val l: DetailActionChip? get() = chip8

    /** 原版字段 m：类型 9。 */
    @Suppress("PropertyName")
    val m: DetailActionChip? get() = chip9

    /** 原版字段 n：类型 10。 */
    @Suppress("PropertyName")
    val n: DetailActionChip? get() = chip10

    /** 原版字段 o：类型 11。 */
    @Suppress("PropertyName")
    val o: DetailActionChip? get() = chip11

    /** 原版字段 p：类型 12。 */
    @Suppress("PropertyName")
    val p: DetailActionChip? get() = chip12

    /** 原版字段 q：类型 13。 */
    @Suppress("PropertyName")
    val q: DetailActionChip? get() = chip13

    /** 原版字段 r：类型 14。 */
    @Suppress("PropertyName")
    val r: DetailActionChip? get() = chip14

    /** 原版字段 s：类型 15。 */
    @Suppress("PropertyName")
    val s: DetailActionChip? get() = chip15
}
