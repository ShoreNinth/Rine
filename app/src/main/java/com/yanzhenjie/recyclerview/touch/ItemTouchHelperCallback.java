package com.yanzhenjie.recyclerview.touch;

import android.graphics.Canvas;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/* loaded from: classes2.dex */
class ItemTouchHelperCallback extends ItemTouchHelper.Callback {
    private boolean isItemViewSwipeEnabled;
    private boolean isLongPressDragEnabled;
    private b onItemMoveListener;
    private c onItemMovementListener;
    private d onItemStateChangedListener;

    public void clearView(RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder) {
        super.clearView(recyclerView, viewHolder);
        d dVar = this.onItemStateChangedListener;
        if (dVar != null) {
            dVar.b(viewHolder, 0);
        }
    }

    public int getMovementFlags(RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder) {
        RecyclerView.LayoutManager layoutManager = recyclerView.getLayoutManager();
        return layoutManager instanceof GridLayoutManager ? ((GridLayoutManager) layoutManager).getOrientation() == 0 ? ItemTouchHelper.Callback.makeMovementFlags(15, 3) : ItemTouchHelper.Callback.makeMovementFlags(15, 12) : layoutManager instanceof LinearLayoutManager ? ((LinearLayoutManager) layoutManager).getOrientation() == 0 ? ItemTouchHelper.Callback.makeMovementFlags(12, 3) : ItemTouchHelper.Callback.makeMovementFlags(3, 12) : ItemTouchHelper.Callback.makeMovementFlags(0, 0);
    }

    public b getOnItemMoveListener() {
        return this.onItemMoveListener;
    }

    public c getOnItemMovementListener() {
        return null;
    }

    public d getOnItemStateChangedListener() {
        return this.onItemStateChangedListener;
    }

    public boolean isItemViewSwipeEnabled() {
        return this.isItemViewSwipeEnabled;
    }

    public boolean isLongPressDragEnabled() {
        return this.isLongPressDragEnabled;
    }

    public void onChildDraw(Canvas canvas, RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder, float f3, float f7, int i10, boolean z4) {
        float fAbs = 0.0f;
        int width = 1;
        if (i10 == 1) {
            RecyclerView.LayoutManager layoutManager = recyclerView.getLayoutManager();
            float f10 = 1.0f;
            if (layoutManager instanceof LinearLayoutManager) {
                int orientation = ((LinearLayoutManager) layoutManager).getOrientation();
                if (orientation == 0) {
                    fAbs = Math.abs(f7);
                    width = viewHolder.itemView.getHeight();
                } else if (orientation == 1) {
                    fAbs = Math.abs(f3);
                    width = viewHolder.itemView.getWidth();
                }
                f10 = 1.0f - (fAbs / width);
            }
            viewHolder.itemView.setAlpha(f10);
        }
        super.onChildDraw(canvas, recyclerView, viewHolder, f3, f7, i10, z4);
    }

    public boolean onMove(RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder, RecyclerView.ViewHolder viewHolder2) {
        b bVar = this.onItemMoveListener;
        if (bVar != null) {
            return bVar.a(viewHolder, viewHolder2);
        }
        return false;
    }

    public void onSelectedChanged(RecyclerView.ViewHolder viewHolder, int i10) {
        super.onSelectedChanged(viewHolder, i10);
        d dVar = this.onItemStateChangedListener;
        if (dVar == null || i10 == 0) {
            return;
        }
        dVar.b(viewHolder, i10);
    }

    public void onSwiped(RecyclerView.ViewHolder viewHolder, int i10) {
        b bVar = this.onItemMoveListener;
        if (bVar != null) {
            bVar.b(viewHolder);
        }
    }

    public void setItemViewSwipeEnabled(boolean z4) {
        this.isItemViewSwipeEnabled = z4;
    }

    public void setLongPressDragEnabled(boolean z4) {
        this.isLongPressDragEnabled = z4;
    }

    public void setOnItemMoveListener(b bVar) {
        this.onItemMoveListener = bVar;
    }

    public void setOnItemMovementListener(c cVar) {
    }

    public void setOnItemStateChangedListener(d dVar) {
        this.onItemStateChangedListener = dVar;
    }
}
