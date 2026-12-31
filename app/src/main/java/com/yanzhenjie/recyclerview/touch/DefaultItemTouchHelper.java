package com.yanzhenjie.recyclerview.touch;

import androidx.recyclerview.widget.ItemTouchHelper;

/* loaded from: classes2.dex */
public class DefaultItemTouchHelper extends ItemTouchHelper {
    private ItemTouchHelperCallback mItemTouchHelperCallback;

    public DefaultItemTouchHelper() {
        this(new ItemTouchHelperCallback());
    }

    public b getOnItemMoveListener() {
        return this.mItemTouchHelperCallback.getOnItemMoveListener();
    }

    public c getOnItemMovementListener() {
        this.mItemTouchHelperCallback.getOnItemMovementListener();
        return null;
    }

    public d getOnItemStateChangedListener() {
        return this.mItemTouchHelperCallback.getOnItemStateChangedListener();
    }

    public boolean isItemViewSwipeEnabled() {
        return this.mItemTouchHelperCallback.isItemViewSwipeEnabled();
    }

    public boolean isLongPressDragEnabled() {
        return this.mItemTouchHelperCallback.isLongPressDragEnabled();
    }

    public void setItemViewSwipeEnabled(boolean z4) {
        this.mItemTouchHelperCallback.setItemViewSwipeEnabled(z4);
    }

    public void setLongPressDragEnabled(boolean z4) {
        this.mItemTouchHelperCallback.setLongPressDragEnabled(z4);
    }

    public void setOnItemMoveListener(b bVar) {
        this.mItemTouchHelperCallback.setOnItemMoveListener(bVar);
    }

    public void setOnItemMovementListener(c cVar) {
        this.mItemTouchHelperCallback.setOnItemMovementListener(cVar);
    }

    public void setOnItemStateChangedListener(d dVar) {
        this.mItemTouchHelperCallback.setOnItemStateChangedListener(dVar);
    }

    private DefaultItemTouchHelper(ItemTouchHelperCallback itemTouchHelperCallback) {
        super(itemTouchHelperCallback);
        this.mItemTouchHelperCallback = itemTouchHelperCallback;
    }
}
