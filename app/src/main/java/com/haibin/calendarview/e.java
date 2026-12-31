package com.haibin.calendarview;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import java.util.ArrayList;

/* loaded from: classes2.dex */
public abstract class e extends BaseView {
    public e(Context context) {
        super(context, null);
    }

    public e(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
    }

    public final void g(Calendar calendar, boolean z4) {
        ArrayList arrayList;
        if (this.n == null || this.a.p0 == null || (arrayList = this.o) == null || arrayList.size() == 0) {
            return;
        }
        int iR = a0.r(calendar.getYear(), calendar.getMonth(), calendar.getDay(), this.a.b);
        if (this.o.contains(this.a.h0)) {
            v vVar = this.a;
            Calendar calendar2 = vVar.h0;
            iR = a0.r(calendar2.getYear(), calendar2.getMonth(), calendar2.getDay(), vVar.b);
        }
        Calendar calendar3 = (Calendar) this.o.get(iR);
        v vVar2 = this.a;
        if (vVar2.d != 0) {
            if (this.o.contains(vVar2.r0)) {
                calendar3 = this.a.r0;
            } else {
                this.v = -1;
            }
        }
        if (!c(calendar3)) {
            java.util.Calendar calendar4 = java.util.Calendar.getInstance();
            v vVar3 = this.a;
            calendar4.set(vVar3.W, vVar3.Y - 1, vVar3.a0);
            long timeInMillis = calendar4.getTimeInMillis();
            calendar4.set(calendar3.getYear(), calendar3.getMonth() - 1, calendar3.getDay());
            boolean z7 = calendar4.getTimeInMillis() < timeInMillis;
            iR = 0;
            while (true) {
                if (iR < this.o.size()) {
                    boolean zC = c((Calendar) this.o.get(iR));
                    if (!z7 || !zC) {
                        if (!z7 && !zC) {
                            iR--;
                            break;
                        }
                        iR++;
                    } else {
                        break;
                    }
                } else {
                    iR = z7 ? 6 : 0;
                }
            }
            calendar3 = (Calendar) this.o.get(iR);
        }
        calendar3.setCurrentDay(calendar3.equals(this.a.h0));
        this.a.p0.b(calendar3, false);
        this.n.h(a0.q(calendar3, this.a.b));
        v vVar4 = this.a;
        o oVar = vVar4.o0;
        if (oVar != null && z4 && vVar4.d == 0) {
            ((o) oVar).c(calendar3);
        }
        this.n.f();
        v vVar5 = this.a;
        if (vVar5.d == 0) {
            this.v = iR;
        }
        if (vVar5.s0 != null && calendar.getYear() != this.a.s0.getYear()) {
            this.a.getClass();
        }
        this.a.s0 = calendar3;
        invalidate();
    }

    public Calendar getIndex() {
        float f3 = this.s;
        if (f3 > this.a.w) {
            int width = getWidth();
            v vVar = this.a;
            if (f3 < width - vVar.x) {
                int i10 = ((int) (this.s - vVar.w)) / this.q;
                if (i10 >= 7) {
                    i10 = 6;
                }
                int i11 = ((((int) this.t) / this.p) * 7) + i10;
                if (i11 < 0 || i11 >= this.o.size()) {
                    return null;
                }
                return (Calendar) this.o.get(i11);
            }
        }
        this.a.getClass();
        return null;
    }

    @Override // android.view.View
    public final void onMeasure(int i10, int i11) {
        super.onMeasure(i10, View.MeasureSpec.makeMeasureSpec(this.p, 1073741824));
    }

    public final void setSelectedCalendar(Calendar calendar) {
        v vVar = this.a;
        if (vVar.d != 1 || calendar.equals(vVar.r0)) {
            this.v = this.o.indexOf(calendar);
        }
    }

    public final void setup(Calendar calendar) {
        v vVar = this.a;
        int i10 = vVar.b;
        this.o = a0.t(calendar, vVar);
        a();
        invalidate();
    }
}
