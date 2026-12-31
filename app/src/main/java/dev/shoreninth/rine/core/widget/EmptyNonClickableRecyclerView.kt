package dev.shoreninth.rine.core.widget

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.recyclerview.widget.RecyclerView

/**
 * 不可点击 + 空布局的 RecyclerView（原版 com.cxincx.base.widget.EmptyNonClickableRecyclerView）。
 */
open class EmptyNonClickableRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : NonClickableRecyclerView(context, attrs, defStyleAttr) {

    private var emptyView: View? = null
    private var emptyCount: Int = 0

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
    }

    override fun setAdapter(adapter: Adapter<*>?) {
        getAdapter()?.unregisterAdapterDataObserver(observer)
        super.setAdapter(adapter)
        adapter?.registerAdapterDataObserver(observer)
        checkIfEmpty()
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