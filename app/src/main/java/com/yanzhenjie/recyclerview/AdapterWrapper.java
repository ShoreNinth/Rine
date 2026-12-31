package com.yanzhenjie.recyclerview;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.collection.SparseArrayCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;
import java.util.List;

/* loaded from: classes2.dex */
class AdapterWrapper extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int BASE_ITEM_TYPE_FOOTER = 200000;
    private static final int BASE_ITEM_TYPE_HEADER = 100000;
    private RecyclerView.Adapter mAdapter;
    private LayoutInflater mInflater;
    public e mOnItemClickListener;
    public f mOnItemLongClickListener;
    private g mOnItemMenuClickListener;
    private i mSwipeMenuCreator;
    private SparseArrayCompat<View> mHeaderViews = new SparseArrayCompat<>();
    private SparseArrayCompat<View> mFootViews = new SparseArrayCompat<>();

    public static class ViewHolder extends RecyclerView.ViewHolder {
        public ViewHolder(View view) {
            super(view);
        }
    }

    public AdapterWrapper(Context context, RecyclerView.Adapter adapter) {
        this.mInflater = LayoutInflater.from(context);
        this.mAdapter = adapter;
    }

    private int getContentItemCount() {
        return this.mAdapter.getItemCount();
    }

    private Class<?> getSupperClass(Class<?> cls) {
        Class<?> superclass = cls.getSuperclass();
        return (superclass == null || superclass.equals(Object.class)) ? cls : getSupperClass(superclass);
    }

    public void addFooterView(View view) {
        this.mFootViews.put(getFooterCount() + BASE_ITEM_TYPE_FOOTER, view);
    }

    public void addFooterViewAndNotify(View view) {
        addFooterView(view);
        notifyItemInserted(((getHeaderCount() + getContentItemCount()) + getFooterCount()) - 1);
    }

    public void addHeaderView(View view) {
        this.mHeaderViews.put(getHeaderCount() + BASE_ITEM_TYPE_HEADER, view);
    }

    public void addHeaderViewAndNotify(View view) {
        addHeaderView(view);
        notifyItemInserted(getHeaderCount() - 1);
    }

    public int getFooterCount() {
        return this.mFootViews.size();
    }

    public int getHeaderCount() {
        return this.mHeaderViews.size();
    }

    public int getItemCount() {
        return getHeaderCount() + getContentItemCount() + getFooterCount();
    }

    public long getItemId(int i10) {
        if (isHeaderOrFooter(i10)) {
            return (-i10) - 1;
        }
        return this.mAdapter.getItemId(i10 - getHeaderCount());
    }

    public int getItemViewType(int i10) {
        return isHeader(i10) ? this.mHeaderViews.keyAt(i10) : isFooter(i10) ? this.mFootViews.keyAt((i10 - getHeaderCount()) - getContentItemCount()) : this.mAdapter.getItemViewType(i10 - getHeaderCount());
    }

    public RecyclerView.Adapter getOriginAdapter() {
        return this.mAdapter;
    }

    public boolean isFooter(int i10) {
        return i10 >= getHeaderCount() + getContentItemCount();
    }

    public boolean isHeader(int i10) {
        return i10 >= 0 && i10 < getHeaderCount();
    }

    public boolean isHeaderOrFooter(RecyclerView.ViewHolder viewHolder) {
        if (viewHolder instanceof ViewHolder) {
            return true;
        }
        return isHeaderOrFooter(viewHolder.getAdapterPosition());
    }

    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        this.mAdapter.onAttachedToRecyclerView(recyclerView);
        RecyclerView.LayoutManager layoutManager = recyclerView.getLayoutManager();
        if (layoutManager instanceof GridLayoutManager) {
            final GridLayoutManager gridLayoutManager = (GridLayoutManager) layoutManager;
            final GridLayoutManager.SpanSizeLookup spanSizeLookup = gridLayoutManager.getSpanSizeLookup();
            gridLayoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() { // from class: com.yanzhenjie.recyclerview.AdapterWrapper.3
                public int getSpanSize(int i10) {
                    if (AdapterWrapper.this.isHeaderOrFooter(i10)) {
                        return gridLayoutManager.getSpanCount();
                    }
                    GridLayoutManager.SpanSizeLookup spanSizeLookup2 = spanSizeLookup;
                    if (spanSizeLookup2 != null) {
                        return spanSizeLookup2.getSpanSize(i10);
                    }
                    return 1;
                }
            });
        }
    }

    public final void onBindViewHolder(@NonNull RecyclerView.ViewHolder viewHolder, int i10) {
        if (isHeaderOrFooter(i10)) {
            return;
        }
        this.mAdapter.onBindViewHolder(viewHolder, i10 - getHeaderCount());
    }

    @NonNull
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup viewGroup, int i10) {
        View view = (View) this.mHeaderViews.get(i10);
        if (view != null) {
            return new ViewHolder(view);
        }
        View view2 = (View) this.mFootViews.get(i10);
        if (view2 != null) {
            return new ViewHolder(view2);
        }
        RecyclerView.ViewHolder viewHolderOnCreateViewHolder = this.mAdapter.onCreateViewHolder(viewGroup, i10);
        if (this.mOnItemClickListener != null) {
            viewHolderOnCreateViewHolder.itemView.setOnClickListener(new a(this, viewHolderOnCreateViewHolder));
        }
        if (this.mOnItemLongClickListener != null) {
            viewHolderOnCreateViewHolder.itemView.setOnLongClickListener(new b(this, viewHolderOnCreateViewHolder));
        }
        return viewHolderOnCreateViewHolder;
    }

    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        this.mAdapter.onDetachedFromRecyclerView(recyclerView);
    }

    public boolean onFailedToRecycleView(@NonNull RecyclerView.ViewHolder viewHolder) {
        if (isHeaderOrFooter(viewHolder)) {
            return false;
        }
        return this.mAdapter.onFailedToRecycleView(viewHolder);
    }

    public void onViewAttachedToWindow(@NonNull RecyclerView.ViewHolder viewHolder) {
        if (!isHeaderOrFooter(viewHolder)) {
            this.mAdapter.onViewAttachedToWindow(viewHolder);
            return;
        }
        android.view.ViewGroup.LayoutParams layoutParams = viewHolder.itemView.getLayoutParams();
        if (layoutParams instanceof StaggeredGridLayoutManager.LayoutParams) {
                ((StaggeredGridLayoutManager.LayoutParams) layoutParams).setFullSpan(true);
        }
    }

    public void onViewDetachedFromWindow(@NonNull RecyclerView.ViewHolder viewHolder) {
        if (isHeaderOrFooter(viewHolder)) {
            return;
        }
        this.mAdapter.onViewDetachedFromWindow(viewHolder);
    }

    public void onViewRecycled(@NonNull RecyclerView.ViewHolder viewHolder) {
        if (isHeaderOrFooter(viewHolder)) {
            return;
        }
        this.mAdapter.onViewRecycled(viewHolder);
    }

    public void registerAdapterDataObserver(@NonNull RecyclerView.AdapterDataObserver adapterDataObserver) {
        super.registerAdapterDataObserver(adapterDataObserver);
    }

    public void removeFooterViewAndNotify(View view) {
        int iIndexOfValue = this.mFootViews.indexOfValue(view);
        if (iIndexOfValue == -1) {
            return;
        }
        this.mFootViews.removeAt(iIndexOfValue);
        notifyItemRemoved(getHeaderCount() + getContentItemCount() + iIndexOfValue);
    }

    public void removeHeaderViewAndNotify(View view) {
        int iIndexOfValue = this.mHeaderViews.indexOfValue(view);
        if (iIndexOfValue == -1) {
            return;
        }
        this.mHeaderViews.removeAt(iIndexOfValue);
        notifyItemRemoved(iIndexOfValue);
    }

    public final void setHasStableIds(boolean z4) {
        super.setHasStableIds(z4);
    }

    public void setOnItemClickListener(e eVar) {
        this.mOnItemClickListener = eVar;
    }

    public void setOnItemLongClickListener(f fVar) {
        this.mOnItemLongClickListener = fVar;
    }

    public void setOnItemMenuClickListener(g gVar) {
        this.mOnItemMenuClickListener = gVar;
    }

    public void setSwipeMenuCreator(i iVar) {
    }

    public void unregisterAdapterDataObserver(@NonNull RecyclerView.AdapterDataObserver adapterDataObserver) {
        super.unregisterAdapterDataObserver(adapterDataObserver);
    }

    @SuppressLint({"WrongConstant"})
    public final void onBindViewHolder(@NonNull RecyclerView.ViewHolder viewHolder, int i10, @NonNull List<Object> list) {
        if (isHeaderOrFooter(viewHolder)) {
            return;
        }
        View view = viewHolder.itemView;
        boolean z4 = view instanceof SwipeMenuLayout;
        this.mAdapter.onBindViewHolder(viewHolder, i10 - getHeaderCount(), list);
    }

    public boolean isHeaderOrFooter(int i10) {
        return isHeader(i10) || isFooter(i10);
    }
}