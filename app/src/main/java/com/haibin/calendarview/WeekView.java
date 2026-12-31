package com.haibin.calendarview;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;

/* loaded from: classes2.dex */
public abstract class WeekView extends e {
    public WeekView(Context context) {
        super(context, null);
    }

    public abstract void h(Canvas canvas, Calendar calendar, int i10);

    public abstract void i(Canvas canvas, int i10);

    public abstract void j(Canvas canvas, Calendar calendar, int i10, boolean z4, boolean z7);

    @Override // android.view.View.OnClickListener
    public final void onClick(View view) {
        Calendar index;
        if (this.u && (index = getIndex()) != null) {
            k kVar = this.a.n0;
            if (kVar != null && ((k) kVar).b(index)) {
                this.a.n0.getClass();
                return;
            }
            if (!c(index)) {
                o oVar = this.a.o0;
                return;
            }
            this.v = this.o.indexOf(index);
            i iVar = this.a.p0;
            if (iVar != null) {
                iVar.b(index, true);
            }
            if (this.n != null) {
                this.n.h(a0.q(index, this.a.b));
            }
            o oVar2 = this.a.o0;
            if (oVar2 != null) {
                ((o) oVar2).c(index);
            }
            invalidate();
        }
    }

    @Override // android.view.View
    public final void onDraw(Canvas canvas) {
        if (this.o.size() == 0) {
            return;
        }
        int width = getWidth();
        v vVar = this.a;
        this.q = ((width - vVar.w) - vVar.x) / 7;
        int i10 = 0;
        while (i10 < this.o.size()) {
            int i11 = (this.q * i10) + this.a.w;
            Calendar calendar = (Calendar) this.o.get(i10);
            boolean z4 = i10 == this.v;
            boolean zHasScheme = calendar.hasScheme();
            if (zHasScheme) {
                if (z4) {
                    i(canvas, i11);
                } else if (!z4) {
                }
                this.h.setColor(calendar.getSchemeColor() != 0 ? calendar.getSchemeColor() : this.a.O);
                h(canvas, calendar, i11);
            } else if (z4) {
                i(canvas, i11);
            }
            Canvas canvas2 = canvas;
            j(canvas2, calendar, i11, zHasScheme, z4);
            i10++;
            canvas = canvas2;
        }
    }

    @Override // android.view.View.OnLongClickListener
    public final boolean onLongClick(View view) {
        this.a.getClass();
        return false;
    }
}
