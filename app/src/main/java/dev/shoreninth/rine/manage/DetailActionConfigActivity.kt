package dev.shoreninth.rine.manage

import android.os.Bundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.lifecycleScope
import com.google.gson.Gson
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.ConfigEntity
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerNotice
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 记账选项（明细操作按钮）配置的持久化模型，JSON 形状与原版 DetailActionConfig 一致。 */
internal class DetailActionItemModel() {
    var type: Int = 0
    var order: Int = 0
    var hide: Boolean = false

    constructor(type: Int) : this() {
        this.type = type
        this.order = type
    }
}

internal class DetailActionGroupModel {
    var items: MutableList<DetailActionItemModel> = mutableListOf()
}

internal class DetailActionConfigModel {
    var list: MutableList<DetailActionGroupModel> = mutableListOf()
}

/**
 * 记账选项配置（原版 setting.DetailActionSettingActivity，布局 detail_action_setting_activity.xml）：
 * 两排共 16 个明细操作按钮：点击整行切换是否显示，按住行尾图标上下拖动排序，配置落在 ConfigEntity.detailAction。
 *
 * 迁移说明：列表改为 Compose 行（行高 56dp 对齐原版 detail_action_order_item）；
 * 拖动排序沿用 HomeSetting 的 detectDragGesturesAfterLongPress 模式，从行尾排序图标起拖（对齐原版提示）。
 */
class DetailActionConfigActivity : LedgerPage() {

    private val gson = Gson()
    private val rows = mutableStateListOf<Row>()
    private var config = DetailActionConfigModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch { load() }
    }

    private suspend fun load() {
        val stored = AppDatabase.get(this).configDao().get()?.detailAction
        val parsed = if (stored.isNullOrEmpty()) null else try {
            gson.fromJson(stored, DetailActionConfigModel::class.java)
        } catch (e: Exception) {
            null
        }
        config = if (parsed == null || parsed.list.isEmpty() || parsed.list.all { it.items.isEmpty() }) {
            defaultConfig()
        } else {
            parsed
        }
        rebuildRows()
    }

    private fun defaultConfig(): DetailActionConfigModel {
        val model = DetailActionConfigModel()
        val first = DetailActionGroupModel()
        for (type in 0..7) first.items.add(DetailActionItemModel(type))
        val second = DetailActionGroupModel()
        for (type in 8..15) {
            val item = DetailActionItemModel(type)
            item.order = if (type == 11) 8 else type + 1
            second.items.add(item)
        }
        model.list.add(first)
        model.list.add(second)
        return model
    }

    private fun rebuildRows() {
        rows.clear()
        config.list.forEachIndexed { groupIndex, group ->
            rows.add(Row.Header(groupIndex))
            group.items.forEachIndexed { itemIndex, _ -> rows.add(Row.Item(groupIndex, itemIndex)) }
        }
        // 底部提示条（原版由 SwipeRecyclerView.addFooterView 加入）
        rows.add(Row.Footer)
    }

    /** 只允许同组内移动（原版两组按钮各自排序）；返回是否移动成功。 */
    private fun moveRow(from: Int, to: Int): Boolean {
        val fromRow = rows.getOrNull(from) as? Row.Item ?: return false
        val toRow = rows.getOrNull(to) as? Row.Item ?: return false
        if (fromRow.groupIndex != toRow.groupIndex) return false
        val items = config.list.getOrNull(fromRow.groupIndex)?.items ?: return false
        if (fromRow.itemIndex !in items.indices || toRow.itemIndex !in items.indices) return false
        items.add(toRow.itemIndex, items.removeAt(fromRow.itemIndex))
        items.forEachIndexed { index, item -> item.order = index }
        rebuildRows()
        persist()
        return true
    }

    private fun persist() {
        lifecycleScope.launch {
            val db = AppDatabase.get(this@DetailActionConfigActivity)
            val entity = db.configDao().get() ?: ConfigEntity()
            entity.detailAction = gson.toJson(config)
            db.configDao().save(entity)
        }
    }

    private sealed class Row {
        class Header(val groupIndex: Int) : Row()
        class Item(val groupIndex: Int, val itemIndex: Int) : Row()
        object Footer : Row()
    }

    @Composable
    override fun Content() {
        val names = rememberNames()
        val density = LocalDensity.current
        // 行高 56dp + 行距 2dp（原版 ListSpacing 2dp）
        val stepPx = with(density) { 58.dp.toPx() }
        var draggingIndex by remember { mutableIntStateOf(-1) }
        var dragOffset by remember { mutableFloatStateOf(0f) }

        ListPage(stringResource(R.string.detail_action_title)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp)
            ) {
                rows.forEachIndexed { index, row ->
                    when (row) {
                        is Row.Header -> GroupHeader(row.groupIndex)
                        is Row.Footer -> LedgerNotice(
                            "按住右侧的排序图标，上下拖动调整顺序",
                            Modifier.padding(vertical = 8.dp),
                            icon = R.drawable.ic_ui_tune
                        )
                        is Row.Item -> {
                            val item = config.list.getOrNull(row.groupIndex)?.items?.getOrNull(row.itemIndex)
                            if (item != null) {
                                ActionRow(
                                    name = names.getOrNull(item.type) ?: item.type.toString(),
                                    visible = !item.hide,
                                    dragging = index == draggingIndex,
                                    dragOffset = if (index == draggingIndex) dragOffset else 0f,
                                    onClick = {
                                        // 原版整行点击切换显示/隐藏；rebuildRows 触发重组刷新勾选框
                                        item.hide = !item.hide
                                        rebuildRows()
                                        persist()
                                    },
                                    onDragStart = {
                                        draggingIndex = index
                                        dragOffset = 0f
                                    },
                                    onDragDelta = { deltaY ->
                                        if (draggingIndex < 0) return@ActionRow
                                        dragOffset += deltaY
                                        val shift = (dragOffset / stepPx).roundToInt()
                                        if (shift != 0) {
                                            val target = (draggingIndex + shift).coerceIn(0, rows.size - 1)
                                            if (target != draggingIndex && moveRow(draggingIndex, target)) {
                                                dragOffset -= (target - draggingIndex) * stepPx
                                                draggingIndex = target
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        draggingIndex = -1
                                        dragOffset = 0f
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun rememberNames(): Array<String> =
        remember { resources.getStringArray(R.array.detail_action_name) }

    /** 分组标题（原版 account_list_group 布局的标题行）。 */
    @Composable
    private fun GroupHeader(groupIndex: Int) {
        Text(
            stringResource(R.string.detail_action_group, groupIndex + 1),
            Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }

    /** 明细操作行：56dp 高，勾选框（不可点）+ 名称 + 拖动图标，整行点击切换显示。 */
    @Composable
    private fun ActionRow(
        name: String,
        visible: Boolean,
        dragging: Boolean,
        dragOffset: Float,
        onClick: () -> Unit,
        onDragStart: () -> Unit,
        onDragDelta: (Float) -> Unit,
        onDragEnd: () -> Unit
    ) {
        val currentOnDragStart by rememberUpdatedState(onDragStart)
        val currentOnDragDelta by rememberUpdatedState(onDragDelta)
        val currentOnDragEnd by rememberUpdatedState(onDragEnd)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest
            else MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 1.dp)
                .zIndex(if (dragging) 1f else 0f)
                .graphicsLayer { translationY = if (dragging) dragOffset else 0f }
                .clickable(onClick = onClick)
        ) {
            Row(
                Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 原版 ckb 不可点击（clickable=false），由整行点击切换显示/隐藏
                Checkbox(checked = visible, onCheckedChange = null)
                Text(
                    name,
                    Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 15.sp,
                    maxLines = 1
                )
                Icon(
                    painterResource(R.drawable.ic_sort), "拖动排序",
                    Modifier
                        .padding(horizontal = 16.dp)
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { currentOnDragStart() },
                                onDrag = { change, drag ->
                                    change.consume()
                                    currentOnDragDelta(drag.y)
                                },
                                onDragEnd = { currentOnDragEnd() },
                                onDragCancel = { currentOnDragEnd() }
                            )
                        },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
