package dev.shoreninth.rine.core.widget

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.recyclerview.widget.RecyclerView

/**
 * 带空布局的 RecyclerView（原版 com.cxincx.base.widget.EmptyRecyclerView）。
 *
 * 数据为空（itemCount == emptyCount，默认 0）时隐藏列表、显示 [setEmptyView] 指定的占位视图。
 */
open class EmptyRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : RecyclerView(context, attrs, defStyleAttr) {

    /** 空数据回调，对应原版 com.cxincx.base.widget.d。 */
    fun interface EmptyListener {
        fun onEmptyStateChanged(empty: Boolean)
    }

    private var emptyView: View? = null
    private var emptyCount: Int = 0
    private var emptyListener: EmptyListener? = null

    private val observer: RecyclerView.AdapterDataObserver = object : RecyclerView.AdapterDataObserver() {
        override fun onChanged() = checkIfEmpty()
        override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = checkIfEmpty()
        override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = checkIfEmpty()
    }

    private fun checkIfEmpty() {
        val currentAdapter = getAdapter() ?: return
        val placeholder = emptyView ?: return
        val empty = currentAdapter.itemCount == emptyCount
        placeholder.visibility = if (empty) View.VISIBLE else View.GONE
        visibility = if (empty) View.GONE else View.VISIBLE
        emptyListener?.onEmptyStateChanged(empty)
    }

    override fun setAdapter(adapter: Adapter<*>?) {
        getAdapter()?.unregisterAdapterDataObserver(observer)
        super.setAdapter(adapter)
        adapter?.registerAdapterDataObserver(observer)
        checkIfEmpty()
    }

    fun setEmptyListener(listener: EmptyListener?) {
        emptyListener = listener
    }

    fun setEmptyView(view: View?) {
        emptyView = view
        checkIfEmpty()
    }

    fun setEmptyView(view: View?, emptyItemCount: Int) {
        emptyView = view
        emptyCount = emptyItemCount
        checkIfEmpty()
    }
}