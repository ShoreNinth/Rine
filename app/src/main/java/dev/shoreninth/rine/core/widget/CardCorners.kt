package dev.shoreninth.rine.core.widget

import com.google.android.material.card.MaterialCardView
import dev.shoreninth.rine.R

/**
 * 账户页「堆叠卡片」圆角（原版 base.adapter.XxGroupAdapter）：
 * - 分组头：展开时上 16dp / 下 4dp（与第一行接成一张卡），收起时四角 16dp；
 * - 账户行：组内非末项四角 4dp，末项上 4dp / 下 16dp。
 */
object CardCorners {

    fun groupCard(card: MaterialCardView, expanded: Boolean) {
        val radius = card.resources.getDimension(R.dimen.card_radius)
        val small = card.resources.getDimension(R.dimen.card_radius_small)
        if (expanded) {
            WidgetUtils.setCornerRadii(card, radius, radius, small, small)
        } else {
            card.radius = radius
        }
    }

    fun rowCard(card: MaterialCardView, isLastInGroup: Boolean) {
        val radius = card.resources.getDimension(R.dimen.card_radius)
        val small = card.resources.getDimension(R.dimen.card_radius_small)
        if (isLastInGroup) {
            WidgetUtils.setCornerRadii(card, small, small, radius, radius)
        } else {
            card.radius = small
        }
    }
}
