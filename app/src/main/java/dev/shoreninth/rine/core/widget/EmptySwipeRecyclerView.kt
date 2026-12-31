package dev.shoreninth.rine.core.widget

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.recyclerview.widget.RecyclerView

/**
 * 带空布局的 RecyclerView（原版 com.cxincx.base.widget.EmptySwipeRecyclerView）。
 *
 * 原版继承 `com.yanzhenjie.recyclerview.SwipeRecyclerView`；本工程未引入
 * `com.yanzhenjie:recyclerview-swipe` 依赖，因此改为继承 [RecyclerView]，
 * 空布局逻辑完整保留；原版也未调用 setSwipeMenuCreator，无侧滑菜单行为差异。
 */
open class EmptySwipeRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : RecyclerView(context, attrs, defStyleAttr) {

    /** 空状态处理回调（原版 com.cxincx.base.widget.e）。 */
    fun interface EmptyHandler {
        fun onEmptyStateChanged(empty: Boolean)
    }

    private var emptyView: View? = null
    private var emptyCount: Int = -1
    private var emptyHandler: EmptyHandler? = null
    private var emptyListener: EmptyHandler? = null

    /** 原版 SwipeRecyclerView 的 header 数量；新工程没有 header 机制，固定 0。 */
    private val headerCount: Int = 0

    /** 原版 SwipeRecyclerView 的 footer 数量；新工程没有 footer 机制，固定 0。 */
    private val footerCount: Int = 0

    private val observer: RecyclerView.AdapterDataObserver = object : RecyclerView.AdapterDataObserver() {
        override fun onChanged() = checkIfEmpty()
        override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = checkIfEmpty()
        override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = checkIfEmpty()
    }

    fun checkIfEmpty() {
        val currentAdapter = getAdapter() ?: return
        val placeholder = emptyView ?: return
        val empty = if (emptyCount == -1) {
            currentAdapter.itemCount == headerCount + footerCount
        } else {
            currentAdapter.itemCount == emptyCount
        }
        val handler = emptyHandler
        if (handler != null) {
            handler.onEmptyStateChanged(empty)
            return
        }
        placeholder.visibility = if (empty) View.VISIBLE else View.GONE
        visibility = if (empty) View.GONE else View.VISIBLE
        emptyListener?.onEmptyStateChanged(empty)
    }

    override fun setAdapter(adapter: Adapter<*>?) {
        try {
            getAdapter()?.unregisterAdapterDataObserver(observer)
        } catch (ignored: IllegalStateException) {
            // 原版同样忽略：adapter 未注册时会抛 IllegalStateException
        }
        super.setAdapter(adapter)
        adapter?.registerAdapterDataObserver(observer)
        checkIfEmpty()
    }

    fun setEmptyListener(listener: EmptyHandler?) {
        emptyListener = listener
    }

    fun setEmptyView(view: View?) {
        emptyView = view
        checkIfEmpty()
    }

    fun setEmptyView(view: View?, handler: EmptyHandler?) {
        emptyView = view
        emptyHandler = handler
        checkIfEmpty()
    }

    fun setEmptyView(view: View?, emptyItemCount: Int) {
        emptyView = view
        emptyCount = emptyItemCount
        checkIfEmpty()
    }

    /**
     * 同时指定 handler 与「空态行数」。
     *
     * 原版 SwipeRecyclerView 的 header 不计入 adapter.itemCount，所以「只有 header」时
     * itemCount == 0；本工程没有 header 机制，顶部过滤行是 adapter 的一行，只有它时
     * itemCount == 1。用 handler 分支时也必须给 emptyCount，否则永远判不到空。
     */
    fun setEmptyView(view: View?, emptyItemCount: Int, handler: EmptyHandler?) {
        emptyView = view
        emptyCount = emptyItemCount
        emptyHandler = handler
        checkIfEmpty()
    }
}