package com.yanzhenjie.recyclerview.widget;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.View;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

/* loaded from: classes2.dex */
public class DefaultItemDecoration extends RecyclerView.ItemDecoration {
    static final /* synthetic */ boolean $assertionsDisabled = false;
    private final b mDrawer;
    private final int mHeight;
    private final int mWidth;

    public DefaultItemDecoration(@ColorInt int i10) {
        this(i10, 4, 4);
    }

    private void drawHorizontal(Canvas canvas, View view, int i10, int i11, int i12) {
        boolean zIsFirstRaw = isFirstRaw(0, i10, i11, i12);
        boolean zIsLastRaw = isLastRaw(0, i10, i11, i12);
        boolean zIsFirstColumn = isFirstColumn(0, i10, i11, i12);
        boolean zIsLastColumn = isLastColumn(0, i10, i11, i12);
        if (i11 == 1) {
            if (zIsFirstRaw && zIsLastColumn) {
                return;
            }
            if (zIsFirstColumn) {
                this.mDrawer.c(view, canvas);
                return;
            } else if (zIsLastColumn) {
                this.mDrawer.b(view, canvas);
                return;
            } else {
                this.mDrawer.b(view, canvas);
                this.mDrawer.c(view, canvas);
                return;
            }
        }
        if (zIsFirstColumn && zIsFirstRaw) {
            this.mDrawer.c(view, canvas);
            this.mDrawer.a(view, canvas);
            return;
        }
        if (zIsFirstColumn && zIsLastRaw) {
            this.mDrawer.d(view, canvas);
            this.mDrawer.c(view, canvas);
            return;
        }
        if (zIsLastColumn && zIsFirstRaw) {
            this.mDrawer.b(view, canvas);
            this.mDrawer.a(view, canvas);
            return;
        }
        if (zIsLastColumn && zIsLastRaw) {
            this.mDrawer.b(view, canvas);
            this.mDrawer.d(view, canvas);
            return;
        }
        if (zIsFirstColumn) {
            this.mDrawer.d(view, canvas);
            this.mDrawer.c(view, canvas);
            this.mDrawer.a(view, canvas);
            return;
        }
        if (zIsLastColumn) {
            this.mDrawer.b(view, canvas);
            this.mDrawer.d(view, canvas);
            this.mDrawer.a(view, canvas);
        } else if (zIsFirstRaw) {
            this.mDrawer.b(view, canvas);
            this.mDrawer.c(view, canvas);
            this.mDrawer.a(view, canvas);
        } else if (zIsLastRaw) {
            this.mDrawer.b(view, canvas);
            this.mDrawer.d(view, canvas);
            this.mDrawer.c(view, canvas);
        } else {
            this.mDrawer.b(view, canvas);
            this.mDrawer.d(view, canvas);
            this.mDrawer.c(view, canvas);
            this.mDrawer.a(view, canvas);
        }
    }

    private void drawVertical(Canvas canvas, View view, int i10, int i11, int i12) {
        boolean zIsFirstRaw = isFirstRaw(1, i10, i11, i12);
        boolean zIsLastRaw = isLastRaw(1, i10, i11, i12);
        boolean zIsFirstColumn = isFirstColumn(1, i10, i11, i12);
        boolean zIsLastColumn = isLastColumn(1, i10, i11, i12);
        if (i11 == 1) {
            if (zIsFirstRaw && zIsLastRaw) {
                return;
            }
            if (zIsFirstRaw) {
                this.mDrawer.a(view, canvas);
                return;
            } else if (zIsLastRaw) {
                this.mDrawer.d(view, canvas);
                return;
            } else {
                this.mDrawer.d(view, canvas);
                this.mDrawer.a(view, canvas);
                return;
            }
        }
        if (zIsFirstRaw && zIsFirstColumn) {
            this.mDrawer.c(view, canvas);
            this.mDrawer.a(view, canvas);
            return;
        }
        if (zIsFirstRaw && zIsLastColumn) {
            this.mDrawer.b(view, canvas);
            this.mDrawer.a(view, canvas);
            return;
        }
        if (zIsLastRaw && zIsFirstColumn) {
            this.mDrawer.d(view, canvas);
            this.mDrawer.c(view, canvas);
            return;
        }
        if (zIsLastRaw && zIsLastColumn) {
            this.mDrawer.b(view, canvas);
            this.mDrawer.d(view, canvas);
            return;
        }
        if (zIsFirstRaw) {
            this.mDrawer.b(view, canvas);
            this.mDrawer.c(view, canvas);
            this.mDrawer.a(view, canvas);
            return;
        }
        if (zIsLastRaw) {
            this.mDrawer.b(view, canvas);
            this.mDrawer.d(view, canvas);
            this.mDrawer.c(view, canvas);
        } else if (zIsFirstColumn) {
            this.mDrawer.d(view, canvas);
            this.mDrawer.c(view, canvas);
            this.mDrawer.a(view, canvas);
        } else if (zIsLastColumn) {
            this.mDrawer.b(view, canvas);
            this.mDrawer.d(view, canvas);
            this.mDrawer.a(view, canvas);
        } else {
            this.mDrawer.b(view, canvas);
            this.mDrawer.d(view, canvas);
            this.mDrawer.c(view, canvas);
            this.mDrawer.a(view, canvas);
        }
    }

    private int getOrientation(RecyclerView.LayoutManager layoutManager) {
        if (layoutManager instanceof LinearLayoutManager) {
            return ((LinearLayoutManager) layoutManager).getOrientation();
        }
        if (layoutManager instanceof StaggeredGridLayoutManager) {
            return ((StaggeredGridLayoutManager) layoutManager).getOrientation();
        }
        return 1;
    }

    private int getSpanCount(RecyclerView.LayoutManager layoutManager) {
        if (layoutManager instanceof GridLayoutManager) {
            return ((GridLayoutManager) layoutManager).getSpanCount();
        }
        if (layoutManager instanceof StaggeredGridLayoutManager) {
            return ((StaggeredGridLayoutManager) layoutManager).getSpanCount();
        }
        return 1;
    }

    private boolean isFirstColumn(int i10, int i11, int i12, int i13) {
        return i10 == 1 ? i12 == 1 || i11 % i12 == 0 : i11 < i12;
    }

    private boolean isFirstRaw(int i10, int i11, int i12, int i13) {
        return i10 == 1 ? i11 < i12 : i12 == 1 || i11 % i12 == 0;
    }

    private boolean isLastColumn(int i10, int i11, int i12, int i13) {
        if (i10 == 1) {
            return i12 == 1 || (i11 + 1) % i12 == 0;
        }
        if (i12 == 1) {
            return i11 + 1 == i13;
        }
        int i14 = i13 % i12;
        int i15 = ((i13 - i14) / i12) + (i14 > 0 ? 1 : 0);
        int i16 = i11 + 1;
        int i17 = i16 % i12;
        return i17 == 0 ? i15 == i16 / i12 : i15 == ((i16 - i17) / i12) + 1;
    }

    private boolean isLastRaw(int i10, int i11, int i12, int i13) {
        if (i10 != 1) {
            return i12 == 1 || (i11 + 1) % i12 == 0;
        }
        if (i12 == 1) {
            return i11 + 1 == i13;
        }
        int i14 = i13 % i12;
        int i15 = ((i13 - i14) / i12) + (i14 > 0 ? 1 : 0);
        int i16 = i11 + 1;
        int i17 = i16 % i12;
        return i17 == 0 ? i15 == i16 / i12 : i15 == ((i16 - i17) / i12) + 1;
    }

    private void offsetHorizontal(Rect rect, int i10, int i11, int i12) {
        boolean zIsFirstRaw = isFirstRaw(0, i10, i11, i12);
        boolean zIsLastRaw = isLastRaw(0, i10, i11, i12);
        boolean zIsFirstColumn = isFirstColumn(0, i10, i11, i12);
        boolean zIsLastColumn = isLastColumn(0, i10, i11, i12);
        if (i11 == 1) {
            if (zIsFirstColumn && zIsLastColumn) {
                rect.set(0, 0, 0, 0);
                return;
            }
            if (zIsFirstColumn) {
                rect.set(0, 0, this.mWidth, 0);
                return;
            } else if (zIsLastColumn) {
                rect.set(this.mWidth, 0, 0, 0);
                return;
            } else {
                int i13 = this.mWidth;
                rect.set(i13, 0, i13, 0);
                return;
            }
        }
        if (zIsFirstColumn && zIsFirstRaw) {
            rect.set(0, 0, this.mWidth, this.mHeight);
            return;
        }
        if (zIsFirstColumn && zIsLastRaw) {
            rect.set(0, this.mHeight, this.mWidth, 0);
            return;
        }
        if (zIsLastColumn && zIsFirstRaw) {
            rect.set(this.mWidth, 0, 0, this.mHeight);
            return;
        }
        if (zIsLastColumn && zIsLastRaw) {
            rect.set(this.mWidth, this.mHeight, 0, 0);
            return;
        }
        if (zIsFirstColumn) {
            int i14 = this.mHeight;
            rect.set(0, i14, this.mWidth, i14);
            return;
        }
        if (zIsLastColumn) {
            int i15 = this.mWidth;
            int i16 = this.mHeight;
            rect.set(i15, i16, 0, i16);
        } else if (zIsFirstRaw) {
            int i17 = this.mWidth;
            rect.set(i17, 0, i17, this.mHeight);
        } else if (zIsLastRaw) {
            int i18 = this.mWidth;
            rect.set(i18, this.mHeight, i18, 0);
        } else {
            int i19 = this.mWidth;
            int i20 = this.mHeight;
            rect.set(i19, i20, i19, i20);
        }
    }

    private void offsetVertical(Rect rect, int i10, int i11, int i12) {
        boolean zIsFirstRaw = isFirstRaw(1, i10, i11, i12);
        boolean zIsLastRaw = isLastRaw(1, i10, i11, i12);
        boolean zIsFirstColumn = isFirstColumn(1, i10, i11, i12);
        boolean zIsLastColumn = isLastColumn(1, i10, i11, i12);
        if (i11 == 1) {
            if (zIsFirstRaw && zIsLastRaw) {
                rect.set(0, 0, 0, 0);
                return;
            }
            if (zIsFirstRaw) {
                rect.set(0, 0, 0, this.mHeight);
                return;
            } else if (zIsLastRaw) {
                rect.set(0, this.mHeight, 0, 0);
                return;
            } else {
                int i13 = this.mHeight;
                rect.set(0, i13, 0, i13);
                return;
            }
        }
        if (zIsFirstRaw && zIsFirstColumn) {
            rect.set(0, 0, this.mWidth, this.mHeight);
            return;
        }
        if (zIsFirstRaw && zIsLastColumn) {
            rect.set(this.mWidth, 0, 0, this.mHeight);
            return;
        }
        if (zIsLastRaw && zIsFirstColumn) {
            rect.set(0, this.mHeight, this.mWidth, 0);
            return;
        }
        if (zIsLastRaw && zIsLastColumn) {
            rect.set(this.mWidth, this.mHeight, 0, 0);
            return;
        }
        if (zIsFirstRaw) {
            int i14 = this.mWidth;
            rect.set(i14, 0, i14, this.mHeight);
            return;
        }
        if (zIsLastRaw) {
            int i15 = this.mWidth;
            rect.set(i15, this.mHeight, i15, 0);
            return;
        }
        if (zIsFirstColumn) {
            int i16 = this.mHeight;
            rect.set(0, i16, this.mWidth, i16);
        } else if (zIsLastColumn) {
            int i17 = this.mWidth;
            int i18 = this.mHeight;
            rect.set(i17, i18, 0, i18);
        } else {
            int i19 = this.mWidth;
            int i20 = this.mHeight;
            rect.set(i19, i20, i19, i20);
        }
    }

    public void getItemOffsets(@NonNull Rect rect, @NonNull View view, @NonNull RecyclerView recyclerView, @NonNull RecyclerView.State state) {
        RecyclerView.LayoutManager layoutManager = recyclerView.getLayoutManager();
        if (!(layoutManager instanceof LinearLayoutManager)) {
            if (layoutManager instanceof StaggeredGridLayoutManager) {
                int i10 = this.mWidth;
                int i11 = this.mHeight;
                rect.set(i10, i11, i10, i11);
                return;
            }
            return;
        }
        int orientation = getOrientation(layoutManager);
        int childLayoutPosition = recyclerView.getChildLayoutPosition(view);
        int spanCount = getSpanCount(layoutManager);
        int itemCount = layoutManager.getItemCount();
        if (orientation == 1) {
            offsetVertical(rect, childLayoutPosition, spanCount, itemCount);
        } else {
            offsetHorizontal(rect, childLayoutPosition, spanCount, itemCount);
        }
    }

    public void onDraw(@NonNull Canvas canvas, @NonNull RecyclerView recyclerView, @NonNull RecyclerView.State state) {
        RecyclerView.LayoutManager layoutManager = recyclerView.getLayoutManager();
        int orientation = getOrientation(layoutManager);
        int spanCount = getSpanCount(layoutManager);
        int childCount = layoutManager.getChildCount();
        if (layoutManager instanceof LinearLayoutManager) {
            canvas.save();
            for (int i10 = 0; i10 < childCount; i10++) {
                View childAt = layoutManager.getChildAt(i10);
                int childLayoutPosition = recyclerView.getChildLayoutPosition(childAt);
                if (orientation == 1) {
                    drawVertical(canvas, childAt, childLayoutPosition, spanCount, childCount);
                } else {
                    drawHorizontal(canvas, childAt, childLayoutPosition, spanCount, childCount);
                }
            }
            canvas.restore();
            return;
        }
        if (layoutManager instanceof StaggeredGridLayoutManager) {
            canvas.save();
            for (int i11 = 0; i11 < childCount; i11++) {
                View childAt2 = layoutManager.getChildAt(i11);
                this.mDrawer.b(childAt2, canvas);
                this.mDrawer.d(childAt2, canvas);
                this.mDrawer.c(childAt2, canvas);
                this.mDrawer.a(childAt2, canvas);
            }
            canvas.restore();
        }
    }

    public DefaultItemDecoration(@ColorInt int i10, int i11, int i12) {
        int iRound = Math.round(i11 / 2.0f);
        this.mWidth = iRound;
        int iRound2 = Math.round(i12 / 2.0f);
        this.mHeight = iRound2;
        this.mDrawer = new a(i10, iRound, iRound2);
    }
}
