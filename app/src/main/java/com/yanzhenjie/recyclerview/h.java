package com.yanzhenjie.recyclerview;

import android.view.View;
import android.widget.OverScroller;

/* loaded from: classes2.dex */
public final class h extends c {

    public h(int i10, View view) {
        super(i10, view);
    }

    @Override // com.yanzhenjie.recyclerview.c
    public final void a(OverScroller overScroller, int i10, int i11) {
        overScroller.startScroll(-Math.abs(i10), 0, Math.abs(i10), 0, i11);
    }

    @Override // com.yanzhenjie.recyclerview.c
    public final void b(OverScroller overScroller, int i10, int i11) {
        overScroller.startScroll(Math.abs(i10), 0, this.b.getWidth() - Math.abs(i10), 0, i11);
    }

    @Override // com.yanzhenjie.recyclerview.c
    public final SwipeScrollResult c(int i10, int i11) {
        SwipeScrollResult cVar = this.c;
        cVar.x = i10;
        cVar.y = i11;
        cVar.open = false;
        if (i10 == 0) {
            cVar.open = true;
        }
        if (i10 < 0) {
            cVar.x = 0;
        }
        int i12 = cVar.x;
        View view = this.b;
        if (i12 > view.getWidth()) {
            cVar.x = view.getWidth();
        }
        return cVar;
    }

    @Override // com.yanzhenjie.recyclerview.c
    public final boolean d(float f3, int i10) {
        return f3 < ((float) (i10 - this.b.getWidth()));
    }
}
