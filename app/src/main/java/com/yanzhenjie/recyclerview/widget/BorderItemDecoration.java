package com.yanzhenjie.recyclerview.widget;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.View;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/* loaded from: classes2.dex */
public class BorderItemDecoration extends RecyclerView.ItemDecoration {
    static final /* synthetic */ boolean $assertionsDisabled = false;
    private final b mDrawer;
    private final int mHeight;
    private final int mWidth;

    public BorderItemDecoration(@ColorInt int i10) {
        this(i10, 4, 4);
    }

    public void getItemOffsets(@NonNull Rect rect, @NonNull View view, @NonNull RecyclerView recyclerView, @NonNull RecyclerView.State state) {
        int i10 = this.mWidth;
        int i11 = this.mHeight;
        rect.set(i10, i11, i10, i11);
    }

    public void onDraw(@NonNull Canvas canvas, @NonNull RecyclerView recyclerView, @NonNull RecyclerView.State state) {
        canvas.save();
        RecyclerView.LayoutManager layoutManager = recyclerView.getLayoutManager();
        int childCount = layoutManager.getChildCount();
        for (int i10 = 0; i10 < childCount; i10++) {
            View childAt = layoutManager.getChildAt(i10);
            this.mDrawer.b(childAt, canvas);
            this.mDrawer.d(childAt, canvas);
            this.mDrawer.c(childAt, canvas);
            this.mDrawer.a(childAt, canvas);
        }
        canvas.restore();
    }

    public BorderItemDecoration(@ColorInt int i10, int i11, int i12) {
        int iRound = Math.round(i11 / 2.0f);
        this.mWidth = iRound;
        int iRound2 = Math.round(i12 / 2.0f);
        this.mHeight = iRound2;
        this.mDrawer = new a(i10, iRound, iRound2);
    }
}
