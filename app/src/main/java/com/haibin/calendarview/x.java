package com.haibin.calendarview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;

/* loaded from: classes2.dex */
public final class x extends WeekView {
    public final float A;

    /* renamed from: w, reason: collision with root package name */
    public final Paint w;

    /* renamed from: x, reason: collision with root package name */
    public final Paint x;

    /* renamed from: y, reason: collision with root package name */
    public final float y;

    /* renamed from: z, reason: collision with root package name */
    public final int z;

    public x(Context context) {
        super(context);
        Paint paint = new Paint();
        this.w = paint;
        Paint paint2 = new Paint();
        this.x = paint2;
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
        this.y = fD;
        this.z = a0.d(getContext(), 4.0f);
        Paint.FontMetrics fontMetrics = paint2.getFontMetrics();
        this.A = ((fontMetrics.bottom - fontMetrics.top) / 2.0f) + fD - fontMetrics.descent + a0.d(getContext(), 1.0f);
    }

    @Override // com.haibin.calendarview.WeekView
    public final void h(Canvas canvas, Calendar calendar, int i10) {
        Paint paint = this.x;
        paint.setColor(calendar.getSchemeColor());
        int i11 = this.q + i10;
        int i12 = this.z;
        float f3 = this.y;
        float f7 = f3 / 2.0f;
        float f10 = i12;
        canvas.drawCircle((i11 - i12) - f7, f10 + f3, f3, paint);
        String scheme = calendar.getScheme();
        Paint paint2 = this.w;
        canvas.drawText(calendar.getScheme(), (((i10 + this.q) - i12) - f7) - (paint2.measureText(scheme) / 2.0f), f10 + this.A, paint2);
    }

    @Override // com.haibin.calendarview.WeekView
    public final void i(Canvas canvas, int i10) {
        Paint paint = this.i;
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRect(i10 + this.y, this.z, (i10 + this.q) - this.y, this.p - this.y, paint);
    }

    @Override // com.haibin.calendarview.WeekView
    public final void j(Canvas canvas, Calendar calendar, int i10, boolean z4, boolean z7) {
        int i11 = (this.q / 2) + i10;
        int i12 = (-this.p) / 6;
        if (z7) {
            float f3 = i11;
            canvas.drawText(String.valueOf(calendar.getDay()), f3, this.r + i12, this.k);
            canvas.drawText(calendar.getLunar(), f3, this.r + (this.p / 10), this.e);
            return;
        }
        Paint paint = this.m;
        Paint paint2 = this.c;
        Paint paint3 = this.l;
        if (z4) {
            String strValueOf = String.valueOf(calendar.getDay());
            float f7 = i11;
            float f10 = this.r + i12;
            if (calendar.isCurrentDay()) {
                paint2 = paint3;
            } else if (calendar.isCurrentMonth()) {
                paint2 = this.j;
            }
            canvas.drawText(strValueOf, f7, f10, paint2);
            String lunar = calendar.getLunar();
            float f11 = this.r + (this.p / 10);
            if (!calendar.isCurrentDay()) {
                paint = this.g;
            }
            canvas.drawText(lunar, f7, f11, paint);
            return;
        }
        String strValueOf2 = String.valueOf(calendar.getDay());
        float f12 = i11;
        float f13 = this.r + i12;
        if (calendar.isCurrentDay()) {
            paint2 = paint3;
        } else if (calendar.isCurrentMonth()) {
            paint2 = this.b;
        }
        canvas.drawText(strValueOf2, f12, f13, paint2);
        String lunar2 = calendar.getLunar();
        float f14 = this.r + (this.p / 10);
        if (!calendar.isCurrentDay()) {
            paint = calendar.isCurrentMonth() ? this.d : this.f;
        }
        canvas.drawText(lunar2, f12, f14, paint);
    }
}
