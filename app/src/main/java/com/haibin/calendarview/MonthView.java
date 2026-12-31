package com.haibin.calendarview;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;

/* loaded from: classes2.dex */
public abstract class MonthView extends a {
    public MonthView(Context context) {
        super(context, null);
    }

    public abstract void h(Canvas canvas, Calendar calendar, int i10, int i11);

    public abstract void i(Canvas canvas, int i10, int i11);

    public abstract void j(Canvas canvas, Calendar calendar, int i10, int i11, boolean z4, boolean z7);

    @Override // android.view.View.OnClickListener
    public final void onClick(View view) {
        Calendar index;
        MonthViewPager monthViewPager;
        if (this.u && (index = getIndex()) != null) {
            if (this.a.c != 1 || index.isCurrentMonth()) {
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
                if (!index.isCurrentMonth() && (monthViewPager = this.w) != null) {
                    int currentItem = monthViewPager.getCurrentItem();
                    this.w.setCurrentItem(this.v < 7 ? currentItem - 1 : currentItem + 1);
                }
                i iVar = this.a.p0;
                if (iVar != null) {
                    iVar.a(index, true);
                }
                if (this.n != null) {
                    if (index.isCurrentMonth()) {
                        this.n.g(this.o.indexOf(index));
                    } else {
                        this.n.h(a0.q(index, this.a.b));
                    }
                }
                o oVar2 = this.a.o0;
                if (oVar2 != null) {
                    ((o) oVar2).c(index);
                }
            }
        }
    }

    @Override // android.view.View
    public final void onDraw(Canvas canvas) {
        if (this.z == 0) {
            return;
        }
        int width = getWidth();
        v vVar = this.a;
        this.q = ((width - vVar.w) - vVar.x) / 7;
        int maxIndex = this.z * 7;
        int index = 0;
        for (int row = 0; row < this.z; row++) {
            for (int col = 0; col < 7; col++) {
                Calendar calendar = (Calendar) this.o.get(index);
                int type = this.a.c;
                if (type == 1) {
                    if (index > this.o.size() - this.B) {
                        return;
                    }
                    if (!calendar.isCurrentMonth()) {
                        index++;
                        continue;
                    }
                } else if (type == 2 && index >= maxIndex) {
                    return;
                }
                int x = (this.q * col) + this.a.w;
                int y = this.p * row;
                boolean selected = index == this.v;
                boolean hasScheme = calendar.hasScheme();
                if (hasScheme) {
                    if (selected) {
                        i(canvas, x, y);
                    }
                    this.h.setColor(calendar.getSchemeColor() != 0 ? calendar.getSchemeColor() : this.a.O);
                    h(canvas, calendar, x, y);
                } else if (selected) {
                    i(canvas, x, y);
                }
                j(canvas, calendar, x, y, hasScheme, selected);
                index++;
            }
        }
    }

    @Override // android.view.View.OnLongClickListener
    public final boolean onLongClick(View view) {
        this.a.getClass();
        return false;
    }
}
