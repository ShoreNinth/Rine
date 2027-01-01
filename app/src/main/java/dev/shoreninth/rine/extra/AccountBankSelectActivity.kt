package dev.shoreninth.rine.extra

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import androidx.appcompat.widget.SearchView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.account.AccountEditActivity
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.ui.BasicComponent
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.ledgerContent

/** 添加账户时选择银行或网络账户，搜索词也可以直接作为自定义名称。 */
class AccountBankSelectActivity : XxActivity() {
    private lateinit var content: ComposeView
    private var query by mutableStateOf("")
    private var type = 0
    private var typeName = ""
    private var all: List<ExtraBankItem> = emptyList()

    override fun initContentView() {
        content = ComposeView(this)
        setContentView(content)
    }

    override fun initView(savedInstanceState: Bundle?) {
        type = intent.getIntExtra(EXTRA_TYPE, 0)
        val names = resources.getStringArray(R.array.account_type_name)
        typeName = names.getOrElse(type) { "" }
        // 原版 AccountBankSelectActivity.initView：setActionBarTitle(account_create_title, typeName)
        setActionBarTitle(getString(R.string.account_create_title, typeName))
        toolbar.title = getString(R.string.account_create_title, typeName)
        all = ExtraBanks.listOf(type)
        if (all.isEmpty()) {
            finish()
            return
        }
        content.ledgerContent { BankList() }
    }

    @Composable
    private fun BankList() {
        val state = rememberLazyListState()
        val sections = remember(query) {
            all.dropLast(1).filter { it.name.contains(query, ignoreCase = true) }
                .groupBy { it.initial }.toList()
        }
        val positions = remember(sections) {
            sections.mapIndexedNotNull { index, (letter, _) -> letter?.let { it to index } }.toMap()
        }
        val indexed = query.isEmpty() && positions.isNotEmpty()
        var indexedLetter by remember(query) { mutableStateOf<Char?>(null) }
        LaunchedEffect(query) {
            state.scrollToItem(0)
            state.interactionSource.interactions.collect {
                if (it is DragInteraction.Start) indexedLetter = null
            }
        }
        Box(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            LazyColumn(
                state = state,
                modifier = Modifier.fillMaxSize().padding(end = if (indexed) 32.dp else 0.dp),
                contentPadding = PaddingValues(start = 14.dp, end = 12.dp, bottom = 20.dp)
            ) {
                items(sections, key = { it.first?.toString() ?: "other" }) { (letter, banks) ->
                    if (indexed && letter != null) {
                        Text(letter.toString(), Modifier.padding(start = 12.dp, top = 10.dp, bottom = 6.dp),
                            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    } else {
                        Spacer(Modifier.height(10.dp))
                    }
                    LedgerCard { banks.forEach { BankRow(it) } }
                }
                item { LedgerCard(Modifier.padding(top = 12.dp)) { BankRow(all.last()) } }
            }
            if (indexed) {
                // 末尾几组可能无法滚到顶部，优先高亮用户实际点中的字母。
                val visible = if (state.canScrollForward) sections.getOrNull(state.firstVisibleItemIndex)?.first
                    else positions.keys.last()
                BankIndex(positions, indexedLetter ?: visible) {
                    indexedLetter = sections[it].first
                    state.requestScrollToItem(it)
                }
            }
        }
    }

    @Composable
    private fun BankRow(bank: ExtraBankItem) {
        BasicComponent(title = bank.name, onClick = { select(bank) }, startAction = {
            Image(painterResource(ExtraAccountIcons.bankDrawable(type, bank.id)), null,
                Modifier.padding(end = 6.dp).size(30.dp))
        }, insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp))
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.common_action_menu_search_view, menu)
        val view = menu.findItem(R.id.action_search)?.actionView as? SearchView ?: return true
        view.queryHint = getString(R.string.action_search)
        view.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean = false
            override fun onQueryTextChange(newText: String?): Boolean {
                query = newText?.trim().orEmpty()
                return true
            }
        })
        return true
    }

    private fun select(item: ExtraBankItem) {
        val custom = item.id == all.last().id
        val name = if (custom) query else item.name
        val iconRes = if (custom) ExtraAccountIcons.defaultOfType(type)
        else ExtraAccountIcons.bankDrawable(type, item.id)
        AccountEditActivity.start(this, type, iconRes, name, typeName)
        finish()
    }

    companion object {
        private const val EXTRA_TYPE = "init"

        fun create(context: Context, type: Int): Intent =
            Intent(context, AccountBankSelectActivity::class.java).putExtra(EXTRA_TYPE, type)

        fun start(context: Context, type: Int) {
            context.startActivity(create(context, type))
        }
    }
}

@Composable
private fun BoxScope.BankIndex(positions: Map<Char, Int>, current: Char?, jump: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var pressed by remember { mutableStateOf<Char?>(null) }
    val letters = 'A'..'Z'
    Column(
        Modifier.align(Alignment.CenterEnd).padding(end = 4.dp, top = 8.dp, bottom = 8.dp)
            .width(34.dp).heightIn(max = 624.dp).fillMaxHeight()
            .background(colors.surfaceContainer, CircleShape).padding(vertical = 8.dp)
            .pointerInput(positions) {
                fun select(y: Float) {
                    val letter = 'A' + (y * 26 / size.height).toInt().coerceIn(0, 25)
                    if (letter == pressed) return
                    pressed = letter
                    positions[letter]?.let(jump)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    try {
                        select(down.position.y)
                        drag(down.id) { change ->
                            change.consume()
                            select(change.position.y)
                        }
                    } finally {
                        pressed = null
                    }
                }
            }, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        for (letter in letters) {
            val position = positions[letter]
            val active = letter == (pressed ?: current) && position != null
            val action = if (position == null) Modifier else Modifier.semantics {
                onClick("跳至 $letter") {
                    jump(position)
                    true
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().then(action), contentAlignment = Alignment.Center) {
                if (active) Spacer(Modifier.size(22.dp).background(colors.primary, CircleShape))
                Text(letter.toString(), fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium,
                    color = when {
                        active -> colors.onPrimary
                        position == null -> colors.onSurface.copy(alpha = 0.26f)
                        else -> colors.onSurface
                    })
            }
        }
    }
    pressed?.takeIf { it in positions }?.let { letter ->
        Box(Modifier.align(Alignment.Center).size(68.dp).background(colors.primary, CircleShape),
            contentAlignment = Alignment.Center) {
            Text(letter.toString(), fontSize = 32.sp, color = colors.onPrimary, fontWeight = FontWeight.SemiBold)
        }
    }
}
