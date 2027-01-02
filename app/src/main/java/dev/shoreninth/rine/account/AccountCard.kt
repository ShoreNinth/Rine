package dev.shoreninth.rine.account

import android.widget.ImageView
import android.widget.TextView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import dev.shoreninth.rine.core.util.AccountIconBinder
import dev.shoreninth.rine.ui.AmountLabel
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import dev.shoreninth.rine.R
import dev.shoreninth.rine.ui.LedgerCard

@Composable
internal fun AccountCard(row: AccountRow, balance: String, code: String, hidden: Boolean, masked: Boolean,
    onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val account = row.account
    val muted = colors.onSurfaceVariant
    val credit = AccountTypes.isCredit(account.type)
    val reminder = AccountSubTitle.expire(context, account, colors.error.toArgb(), muted.toArgb())
    val extra = when {
        hidden -> null
        credit -> AccountSubTitle.creditAvailable(context, account, row.balance, code)
        AccountTypes.isBorrow(account.type) -> AccountSubTitle.borrow(context, row.balance, code)
        else -> null
    }
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier.clickable(onClick = onClick)
    }
    LedgerCard(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth().then(clickModifier)
            .padding(horizontal = 15.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            AndroidView(factory = { ImageView(it) }, update = { AccountIconBinder.bind(it, account) },
                modifier = Modifier.size(42.dp).background(colors.primary.copy(.07f), CircleShape).padding(6.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(account.name, Modifier.weight(1f), fontSize = 16.sp, color = colors.onSurface,
                        fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (!hidden) AmountLabel(balance, Modifier.weight(1f), color = if (account.isRecordNetAssets)
                        colors.onSurface else muted, align = TextAlign.End)
                }
                if (!account.remark.isNullOrEmpty() || extra != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(account.remark.orEmpty(), Modifier.weight(1f), fontSize = 13.sp, color = muted,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (extra != null) Text(extra, fontSize = 13.sp, color = muted)
                    }
                }
                // 还款和到期提醒保留模型生成的逾期强调色。
                val repayment = if (credit) AccountSubTitle.credit(context, account, row.sumRepay, code,
                    colors.error.toArgb(), hidden) else null
                listOfNotNull(repayment, reminder).forEach { message ->
                    AndroidView(factory = { TextView(it).apply { textSize = 13f } }, update = {
                        it.setTextColor(muted.toArgb())
                        it.text = message
                    })
                }
                if (masked || account.showCreditFeeMark) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOfNotNull(R.string.account_item_mask.takeIf { masked },
                            R.string.credit_fee_info_not_completed.takeIf { account.showCreditFeeMark }).forEach {
                            Text(stringResource(it), Modifier.background(colors.primary.copy(.08f), RoundedCornerShape(7.dp))
                                .padding(horizontal = 7.dp, vertical = 3.dp), fontSize = 12.sp, color = colors.primary)
                        }
                    }
                }
            }
        }
    }
}
