package dev.shoreninth.rine.core.base

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.viewbinding.ViewBinding
import dev.shoreninth.rine.ui.LedgerTheme

/**
 * 纯 Compose Fragment 基类：沿用 [XxFragment] 的 onShow/onHide/onBackPressed 生命周期契约，
 * 让 [dev.shoreninth.rine.main.MainActivity] 的 invalidationTracker 刷新与返回键分发无需改动。
 *
 * 通过匿名 [ViewBinding] 让 root 直接指向 [ComposeView]；子类只需实现 [Content]。
 */
abstract class ComposeFragment : XxFragment<ViewBinding>() {

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): ViewBinding {
        val composeView = ComposeView(inflater.context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            // 必须显式指定 this@ComposeFragment.Content()，否则在 ComposeView.apply 作用域内会解析到 ComposeView.Content() 导致无限递归 StackOverflowError
            setContent { LedgerTheme { this@ComposeFragment.Content() } }
        }
        return object : ViewBinding {
            override fun getRoot(): View = composeView
        }
    }

    @Composable
    protected abstract fun Content()

    override fun initView(savedInstanceState: Bundle?) = Unit
}
