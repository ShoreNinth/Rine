package com.yanzhenjie.recyclerview;

import android.util.SparseBooleanArray;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;
import com.yanzhenjie.recyclerview.ExpandableAdapter.ViewHolder;
import java.util.ArrayList;
import java.util.List;

/* loaded from: classes2.dex */
public abstract class ExpandableAdapter<VH extends ViewHolder> extends RecyclerView.Adapter<VH> {
    private static final int TYPE_CHILD = 20000000;
    private static final int TYPE_PARENT = 10000000;
    private final SparseBooleanArray mExpandItemArray = new SparseBooleanArray();
    private final List<Integer> mParentViewType = new ArrayList();

    public static abstract class ViewHolder extends RecyclerView.ViewHolder {
        private ExpandableAdapter mAdapter;

        public ViewHolder(@NonNull View view, ExpandableAdapter expandableAdapter) {
            super(view);
            this.mAdapter = expandableAdapter;
        }

        public final int childItemPosition() {
            if (isParentItem()) {
                throw new IllegalStateException("This item is not a child item.");
            }
            return this.mAdapter.getChildItemPosition(getAdapterPosition());
        }

        public final boolean isParentExpanded() {
            return this.mAdapter.isExpanded(parentItemPosition());
        }

        public final boolean isParentItem() {
            return this.mAdapter.isParentItem(getAdapterPosition());
        }

        public final int parentItemPosition() {
            return this.mAdapter.getParentItemPosition(getAdapterPosition());
        }
    }

    private int positionFromChildPosition(int i10, int i11) {
        int iParentItemCount = parentItemCount();
        int iChildItemCount = 0;
        for (int i12 = 0; i12 < iParentItemCount; i12++) {
            iChildItemCount++;
            if (i10 == i12) {
                if (i11 < childItemCount(i10)) {
                    return ((i11 + 1) + iChildItemCount) - 1;
                }
                throw new IllegalStateException("The child position is invalid: " + i11);
            }
            if (isExpanded(i12)) {
                iChildItemCount = childItemCount(i12) + iChildItemCount;
            }
        }
        throw new IllegalStateException("The parent position is invalid: " + i10);
    }

    private int positionFromParentPosition(int i10) {
        int iParentItemCount = parentItemCount();
        int iChildItemCount = 0;
        for (int i11 = 0; i11 < iParentItemCount; i11++) {
            int i12 = iChildItemCount + 1;
            if (i10 == i11) {
                return iChildItemCount;
            }
            iChildItemCount = isExpanded(i11) ? childItemCount(i11) + i12 : i12;
        }
        throw new IllegalStateException("The parent position is invalid: " + i10);
    }

    public abstract void bindChildHolder(@NonNull VH vh, int i10, int i11);

    public void bindChildHolder(@NonNull VH vh, int i10, int i11, @NonNull List<Object> list) {
        bindChildHolder(vh, i10, i11);
    }

    public abstract void bindParentHolder(@NonNull VH vh, int i10);

    public void bindParentHolder(@NonNull VH vh, int i10, @NonNull List<Object> list) {
        bindParentHolder(vh, i10);
    }

    public abstract int childItemCount(int i10);

    public int childItemViewType(int i10, int i11) {
        return TYPE_CHILD;
    }

    public final void collapseParent(int i10) {
        if (isExpanded(i10)) {
            this.mExpandItemArray.append(i10, false);
            notifyItemRangeRemoved(positionFromParentPosition(i10) + 1, childItemCount(i10));
        }
    }

    public abstract VH createChildHolder(@NonNull ViewGroup viewGroup, int i10);

    public abstract VH createParentHolder(@NonNull ViewGroup viewGroup, int i10);

    public final void expandParent(int i10) {
        if (isExpanded(i10)) {
            return;
        }
        this.mExpandItemArray.append(i10, true);
        notifyItemRangeInserted(positionFromParentPosition(i10) + 1, childItemCount(i10));
    }

    public final int getChildItemPosition(int i10) {
        int iChildItemCount;
        int iParentItemCount = parentItemCount();
        int iChildItemCount2 = 0;
        for (int i11 = 0; i11 < iParentItemCount; i11++) {
            iChildItemCount2++;
            if (isExpanded(i11) && i10 < (iChildItemCount2 = iChildItemCount2 + (iChildItemCount = childItemCount(i11)))) {
                return iChildItemCount - (iChildItemCount2 - i10);
            }
        }
        return -1;
    }

    public final int getItemCount() {
        int iParentItemCount = parentItemCount();
        int iChildItemCount = iParentItemCount;
        for (int i10 = 0; i10 < iParentItemCount; i10++) {
            if (isExpanded(i10)) {
                iChildItemCount += childItemCount(i10);
            }
        }
        return iChildItemCount;
    }

    public final int getItemViewType(int i10) {
        int parentItemPosition = getParentItemPosition(i10);
        if (!isParentItem(i10)) {
            return childItemViewType(parentItemPosition, getChildItemPosition(i10));
        }
        int iParentItemViewType = parentItemViewType(parentItemPosition);
        if (!this.mParentViewType.contains(Integer.valueOf(iParentItemViewType))) {
            this.mParentViewType.add(Integer.valueOf(iParentItemViewType));
        }
        return iParentItemViewType;
    }

    public final int getParentItemPosition(int i10) {
        int iParentItemCount = parentItemCount();
        int iChildItemCount = 0;
        for (int i11 = 0; i11 < iParentItemCount; i11++) {
            iChildItemCount++;
            if (isExpanded(i11)) {
                iChildItemCount = childItemCount(i11) + iChildItemCount;
            }
            if (i10 < iChildItemCount) {
                return i11;
            }
        }
        return -1;
    }

    public final boolean isExpanded(int i10) {
        return this.mExpandItemArray.get(i10, false);
    }

    public final boolean isParentItem(int i10) {
        int iParentItemCount = parentItemCount();
        int iChildItemCount = 0;
        for (int i11 = 0; i11 < iParentItemCount; i11++) {
            if (iChildItemCount == i10) {
                return true;
            }
            iChildItemCount++;
            if (isExpanded(i11)) {
                iChildItemCount = childItemCount(i11) + iChildItemCount;
            }
        }
        return false;
    }

    public final void notifyChildChanged(int i10, int i11) {
        notifyItemChanged(positionFromChildPosition(i10, i11));
    }

    public final void notifyChildInserted(int i10, int i11) {
        notifyItemInserted(positionFromChildPosition(i10, i11));
    }

    public final void notifyChildRemoved(int i10, int i11) {
        notifyItemRemoved(positionFromChildPosition(i10, i11));
    }

    public final void notifyParentChanged(int i10) {
        notifyItemChanged(positionFromParentPosition(i10));
    }

    public final void notifyParentInserted(int i10) {
        notifyItemInserted(positionFromParentPosition(i10));
    }

    public final void notifyParentRemoved(int i10) {
        notifyItemRemoved(positionFromParentPosition(i10));
    }

    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        RecyclerView.LayoutManager layoutManager = recyclerView.getLayoutManager();
        if (layoutManager instanceof GridLayoutManager) {
            final GridLayoutManager gridLayoutManager = (GridLayoutManager) layoutManager;
            final GridLayoutManager.SpanSizeLookup spanSizeLookup = gridLayoutManager.getSpanSizeLookup();
            gridLayoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() { // from class: com.yanzhenjie.recyclerview.ExpandableAdapter.1
                public int getSpanSize(int i10) {
                    if (ExpandableAdapter.this.isParentItem(i10)) {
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

    @Deprecated
    public final void onBindViewHolder(@NonNull VH vh, int i10) {
    }

    public abstract int parentItemCount();

    public int parentItemViewType(int i10) {
        return TYPE_PARENT;
    }

    @NonNull
    public final VH onCreateViewHolder(@NonNull ViewGroup viewGroup, int i10) {
        return this.mParentViewType.contains(Integer.valueOf(i10)) ? (VH) createParentHolder(viewGroup, i10) : (VH) createChildHolder(viewGroup, i10);
    }

    public void onViewAttachedToWindow(@NonNull VH vh) {
        if (isParentItem(vh.getAdapterPosition())) {
            android.view.ViewGroup.LayoutParams layoutParams = ((RecyclerView.ViewHolder) vh).itemView.getLayoutParams();
            if (layoutParams instanceof StaggeredGridLayoutManager.LayoutParams) {
                ((StaggeredGridLayoutManager.LayoutParams) layoutParams).setFullSpan(true);
            }
        }
    }


    public final void onBindViewHolder(@NonNull VH vh, int i10, @NonNull List<Object> list) {
        int parentItemPosition = getParentItemPosition(i10);
        if (isParentItem(i10)) {
            bindParentHolder(vh, parentItemPosition, list);
        } else {
            bindChildHolder(vh, parentItemPosition, getChildItemPosition(i10), list);
        }
    }
}
