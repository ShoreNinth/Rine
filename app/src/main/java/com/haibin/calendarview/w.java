package com.haibin.calendarview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;

/* loaded from: classes2.dex */
public final class w extends MonthView {
    public final Paint C;
    public final Paint D;
    public final float E;
    public final int F;
    public final float G;

    public w(Context context) {
        super(context);
        Paint paint = new Paint();
        this.C = paint;
        Paint paint2 = new Paint();
        this.D = paint2;
        paint.setTextSize(a0.d(context, 8.0f));
        paint.setColor(-1);
        paint.setAntiAlias(true);
        paint.setFakeBoldText(true);
        paint2.setAntiAlias(true);
        paint2.setStyle(Paint.Style.FILL);
        paint2.setTextAlign(Paint.Align.CENTER);
        paint2.setColor(-1223853);
        paint2.setFakeBoldText(true);
        float fD = a0.d(getContext(), 7.0f);
        this.E = fD;
        this.F = a0.d(getContext(), 4.0f);
        Paint.FontMetrics fontMetrics = paint2.getFontMetrics();
        this.G = ((fontMetrics.bottom - fontMetrics.top) / 2.0f) + fD - fontMetrics.descent + a0.d(getContext(), 1.0f);
    }

    @Override // com.haibin.calendarview.MonthView
    public final void h(Canvas canvas, Calendar calendar, int i10, int i11) {
        Paint paint = this.D;
        paint.setColor(calendar.getSchemeColor());
        int i12 = this.q + i10;
        int i13 = this.F;
        float f3 = this.E;
        float f7 = f3 / 2.0f;
        float f10 = i11 + i13;
        canvas.drawCircle((i12 - i13) - f7, f10 + f3, f3, paint);
        String scheme = calendar.getScheme();
        Paint paint2 = this.C;
        canvas.drawText(calendar.getScheme(), (((i10 + this.q) - i13) - f7) - (paint2.measureText(scheme) / 2.0f), f10 + this.G, paint2);
    }

    @Override // com.haibin.calendarview.MonthView
    public final void i(Canvas canvas, int i10, int i11) {
        Paint paint = this.i;
        paint.setStyle(Paint.Style.FILL);
        int i12 = this.F;
        canvas.drawRect(i10 + i12, i11 + i12, (i10 + this.q) - i12, (i11 + this.p) - i12, paint);
    }

    @Override // com.haibin.calendarview.MonthView
    public final void j(Canvas canvas, Calendar calendar, int i10, int i11, boolean z4, boolean z7) {
        int i12 = (this.q / 2) + i10;
        int i13 = i11 - (this.p / 6);
        if (z7) {
            float f3 = i12;
            canvas.drawText(String.valueOf(calendar.getDay()), f3, this.r + i13, this.k);
            canvas.drawText(calendar.getLunar(), f3, this.r + i11 + (this.p / 10), this.e);
            return;
        }
        Paint paint = this.m;
        Paint paint2 = this.c;
        Paint paint3 = this.l;
        if (z4) {
            String strValueOf = String.valueOf(calendar.getDay());
            float f7 = i12;
            float f10 = this.r + i13;
            if (calendar.isCurrentDay()) {
                paint2 = paint3;
            } else if (calendar.isCurrentMonth()) {
                paint2 = this.j;
            }
            canvas.drawText(strValueOf, f7, f10, paint2);
            String lunar = calendar.getLunar();
            float f11 = this.r + i11 + (this.p / 10);
            if (!calendar.isCurrentDay()) {
                paint = this.g;
            }
            canvas.drawText(lunar, f7, f11, paint);
            return;
        }
        String strValueOf2 = String.valueOf(calendar.getDay());
        float f12 = i12;
        float f13 = this.r + i13;
        if (calendar.isCurrentDay()) {
            paint2 = paint3;
        } else if (calendar.isCurrentMonth()) {
            paint2 = this.b;
        }
        canvas.drawText(strValueOf2, f12, f13, paint2);
        String lunar2 = calendar.getLunar();
        float f14 = this.r + i11 + (this.p / 10);
        if (!calendar.isCurrentDay()) {
            paint = calendar.isCurrentMonth() ? this.d : this.f;
        }
        canvas.drawText(lunar2, f12, f14, paint);
    }
}
