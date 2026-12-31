package com.haibin.calendarview;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import java.util.ArrayList;

/* loaded from: classes2.dex */
public abstract class a extends BaseView {
    public a(Context context) {
        super(context, null);
    }

    public a(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
    }

    public int A;
    public int B;

    /* renamed from: w, reason: collision with root package name */
    public MonthViewPager w;

    /* renamed from: x, reason: collision with root package name */
    public int x;

    /* renamed from: y, reason: collision with root package name */
    public int y;

    /* renamed from: z, reason: collision with root package name */
    public int z;

    @Override // com.haibin.calendarview.BaseView
    public final void e() {
        super.e();
        int i10 = this.x;
        int i11 = this.y;
        int i12 = this.p;
        v vVar = this.a;
        this.A = a0.k(i10, i11, i12, vVar.b, vVar.c);
    }

    public final void g() {
        v vVar;
        k kVar;
        int i10 = this.x;
        int i11 = this.y;
        this.B = a0.i(i10, i11, a0.h(i10, i11), this.a.b);
        int iL = a0.l(this.x, this.y, this.a.b);
        int iH = a0.h(this.x, this.y);
        int i12 = this.x;
        int i13 = this.y;
        v vVar2 = this.a;
        ArrayList arrayListS = a0.s(i12, i13, vVar2.h0, vVar2.b);
        this.o = arrayListS;
        if (arrayListS.contains(this.a.h0)) {
            this.v = this.o.indexOf(this.a.h0);
        } else {
            this.v = this.o.indexOf(this.a.r0);
        }
        if (this.v > 0 && (kVar = (vVar = this.a).n0) != null) {
            if (((k) kVar).b(vVar.r0)) {
                this.v = -1;
            }
        }
        if (this.a.c == 0) {
            this.z = 6;
        } else {
            this.z = ((iL + iH) + this.B) / 7;
        }
        a();
        invalidate();
    }

    /* JADX WARN: Removed duplicated region for block: B:21:0x004d  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public Calendar getIndex() {
        if (this.q != 0 && this.p != 0) {
            float f3 = this.s;
            if (f3 > this.a.w) {
                int width = getWidth();
                v vVar = this.a;
                if (f3 >= width - vVar.x) {
                    this.a.getClass();
                } else {
                    int i10 = ((int) (this.s - vVar.w)) / this.q;
                    if (i10 >= 7) {
                        i10 = 6;
                    }
                    int i11 = ((((int) this.t) / this.p) * 7) + i10;
                    if (i11 >= 0 && i11 < this.o.size()) {
                        return (Calendar) this.o.get(i11);
                    }
                }
            }
        }
        return null;
    }

    @Override // android.view.View
    public final void onMeasure(int i10, int i11) {
        if (this.z != 0) {
            i11 = View.MeasureSpec.makeMeasureSpec(this.A, 1073741824);
        }
        super.onMeasure(i10, i11);
    }

    public final void setSelectedCalendar(Calendar calendar) {
        this.v = this.o.indexOf(calendar);
    }
}
