package dev.shoreninth.rine.ui

import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.color.DynamicColors
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.FontScaleHelper

/**
 * Compose 页面骨架（Material 3 Expressive）。
 *
 * 类名沿用历史 `GlassPage`，不再依赖 Miuix / Kyant 的玻璃与模糊能力：
 * 顶部为大标题折叠栏（[LargeFlexibleTopAppBar]）或普通小标题栏（[TopAppBar]），
 * 底部操作区由 [Scaffold] 负责 inset 分发。
 */
abstract class GlassPage : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(FontScaleHelper.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && Settings.get(this).dynamicTheme) {
            DynamicColors.applyToActivityIfAvailable(this)
        }
        enableEdgeToEdge()
        setContent { LedgerTheme { Content() } }
    }

    @Composable
    protected abstract fun Content()

    /** 可滚动的 Lazy 列表页：大标题会随内容滚动折叠。 */
    @Composable
    protected fun Page(
        title: String,
        actions: @Composable RowScope.() -> Unit = {},
        bottomBar: @Composable () -> Unit = {},
        content: LazyListScope.() -> Unit
    ) {
        val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        PageLayout(
            topBar = { LargeTopBar(title, actions, behavior) },
            bottomBar = bottomBar
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize()
                    .consumeWindowInsets(padding)
                    .imePadding()
                    .nestedScroll(behavior.nestedScrollConnection),
                contentPadding = padding
            ) { content() }
        }
    }

    /**
     * 由 Android View / RecyclerView 自己处理滚动与拖动排序的页面：
     * 内层不产生 Compose 嵌套滚动事件，因此使用固定的小标题栏，避免大标题长期占位。
     */
    @Composable
    protected fun ListPage(
        title: String,
        actions: @Composable RowScope.() -> Unit = {},
        content: @Composable ColumnScope.() -> Unit
    ) {
        PageLayout(
            topBar = { SmallTopBar(title, actions) },
            bottomBar = {}
        ) { padding ->
            Column(
                modifier = Modifier.fillMaxSize()
                    .consumeWindowInsets(padding)
                    .imePadding()
                    .padding(padding)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                content = content
            )
        }
    }

    @Composable
    private fun PageLayout(
        topBar: @Composable () -> Unit,
        bottomBar: @Composable () -> Unit,
        content: @Composable (PaddingValues) -> Unit
    ) {
        Scaffold(
            topBar = topBar,
            bottomBar = bottomBar,
            content = content
        )
    }

    @Composable
    private fun LargeTopBar(
        title: String,
        actions: @Composable RowScope.() -> Unit,
        scrollBehavior: TopAppBarScrollBehavior
    ) {
        LargeFlexibleTopAppBar(
            title = { BarTitle(title) },
            navigationIcon = { BackButton() },
            actions = actions,
            scrollBehavior = scrollBehavior
        )
    }

    @Composable
    private fun SmallTopBar(
        title: String,
        actions: @Composable RowScope.() -> Unit
    ) {
        TopAppBar(
            title = { BarTitle(title) },
            navigationIcon = { BackButton() },
            actions = actions
        )
    }

    @Composable
    private fun BarTitle(title: String) {
        Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

    @Composable
    private fun BackButton() {
        IconButton(onClick = { onBackPressedDispatcher.onBackPressed() }) {
            Icon(
                painter = painterResource(R.drawable.ic_ui_back),
                contentDescription = "返回",
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
