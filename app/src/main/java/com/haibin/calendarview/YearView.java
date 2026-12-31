package com.haibin.calendarview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;
import java.util.ArrayList;

/* loaded from: classes2.dex */
public abstract class YearView extends View {

    /* renamed from: a, reason: collision with root package name */
    public v a;

    /* renamed from: b, reason: collision with root package name */
    public final Paint b;
    public final Paint c;
    public final Paint d;

    /* renamed from: e, reason: collision with root package name */
    public final Paint e;

    /* renamed from: f, reason: collision with root package name */
    public final Paint f;
    public final Paint g;

    /* renamed from: h, reason: collision with root package name */
    public final Paint h;

    /* renamed from: i, reason: collision with root package name */
    public final Paint i;

    /* renamed from: j, reason: collision with root package name */
    public ArrayList j;

    /* renamed from: k, reason: collision with root package name */
    public int k;

    /* renamed from: l, reason: collision with root package name */
    public int l;

    /* renamed from: m, reason: collision with root package name */
    public float m;

    /* renamed from: n, reason: collision with root package name */
    public float n;

    /* renamed from: o, reason: collision with root package name */
    public float o;

    /* renamed from: p, reason: collision with root package name */
    public int p;

    /* renamed from: q, reason: collision with root package name */
    public int q;

    /* renamed from: r, reason: collision with root package name */
    public int r;

    /* renamed from: s, reason: collision with root package name */
    public int s;

    public YearView(Context context) {
        this(context, null);
    }

    private int getMonthViewTop() {
        v vVar = this.a;
        return vVar.t + vVar.B + vVar.u + vVar.C;
    }

    public final void a(int i10, int i11) {
        Rect rect = new Rect();
        Paint paint = this.b;
        paint.getTextBounds("1", 0, 1, rect);
        int iHeight = (rect.height() * 12) + getMonthViewTop();
        if (i11 < iHeight) {
            i11 = iHeight;
        }
        getLayoutParams().width = i10;
        getLayoutParams().height = i11;
        this.k = (i11 - getMonthViewTop()) / 6;
        Paint.FontMetrics fontMetrics = paint.getFontMetrics();
        this.m = ((fontMetrics.bottom - fontMetrics.top) / 2.0f) + (this.k / 2 - fontMetrics.descent);
        Paint.FontMetrics fontMetrics2 = this.h.getFontMetrics();
        this.n = ((fontMetrics2.bottom - fontMetrics2.top) / 2.0f) + (this.a.B / 2 - fontMetrics2.descent);
        Paint.FontMetrics fontMetrics3 = this.i.getFontMetrics();
        this.o = ((fontMetrics3.bottom - fontMetrics3.top) / 2.0f) + (this.a.C / 2 - fontMetrics3.descent);
        invalidate();
    }

    public abstract void b(Canvas canvas, int i10, int i11, int i12);

    public abstract void c(Canvas canvas, Calendar calendar, int i10, int i11, boolean z4, boolean z7);

    public abstract void d(Canvas canvas, int i10, int i11, int i12, int i13);

    public final void e() {
        if (this.a == null) {
            return;
        }
        Paint paint = this.b;
        paint.setTextSize(this.a.z);
        Paint paint2 = this.e;
        paint2.setTextSize(this.a.z);
        Paint paint3 = this.c;
        paint3.setTextSize(this.a.z);
        Paint paint4 = this.g;
        paint4.setTextSize(this.a.z);
        Paint paint5 = this.f;
        paint5.setTextSize(this.a.z);
        paint2.setColor(this.a.F);
        paint.setColor(this.a.E);
        paint3.setColor(this.a.E);
        paint4.setColor(this.a.H);
        paint5.setColor(this.a.G);
        Paint paint6 = this.h;
        paint6.setTextSize(this.a.y);
        paint6.setColor(this.a.D);
        Paint paint7 = this.i;
        paint7.setColor(this.a.I);
        paint7.setTextSize(this.a.A);
    }

    @Override // android.view.View
    public final void onDraw(Canvas canvas) {
        int width = getWidth();
        v vVar = this.a;
        int i10 = vVar.r;
        this.l = ((width - i10) - vVar.s) / 7;
        int i11 = this.q;
        getWidth();
        int i12 = this.a.s;
        b(canvas, i11, i10, vVar.t);
        v vVar2 = this.a;
        if (vVar2.C > 0) {
            int i13 = vVar2.b;
            if (i13 > 0) {
                i13--;
            }
            int width2 = getWidth();
            v vVar3 = this.a;
            int i14 = ((width2 - vVar3.r) - vVar3.s) / 7;
            int i15 = i13;
            for (int i16 = 0; i16 < 7; i16++) {
                v vVar4 = this.a;
                d(canvas, i15, vVar4.r + (i16 * i14), vVar4.B + vVar4.t + vVar4.u, i14);
                i15++;
                if (i15 >= 7) {
                    i15 = 0;
                }
            }
        }
        int i17 = 0;
        int i18 = 0;
        while (i18 < this.s) {
            int i19 = i17;
            for (int i20 = 0; i20 < 7; i20++) {
                Calendar calendar = (Calendar) this.j.get(i19);
                if (i19 > this.j.size() - this.r) {
                    return;
                }
                if (calendar.isCurrentMonth()) {
                    int i21 = this.a.r + (this.l * i20);
                    int monthViewTop = getMonthViewTop() + (this.k * i18);
                    boolean zEquals = calendar.equals(this.a.r0);
                    boolean zHasScheme = calendar.hasScheme();
                    if (zHasScheme && !zEquals) {
                        this.d.setColor(calendar.getSchemeColor() != 0 ? calendar.getSchemeColor() : this.a.O);
                    }
                    c(canvas, calendar, i21, monthViewTop, zHasScheme, zEquals);
                }
                i19++;
            }
            i18++;
            i17 = i19;
        }
    }

    public final void setup(v vVar) {
        this.a = vVar;
        e();
    }

    public YearView(Context context, @Nullable AttributeSet attributeSet) {
        super(context, attributeSet);
        Paint paint = new Paint();
        this.b = paint;
        Paint paint2 = new Paint();
        this.c = paint2;
        Paint paint3 = new Paint();
        Paint paint4 = new Paint();
        Paint paint5 = new Paint();
        Paint paint6 = new Paint();
        Paint paint7 = new Paint();
        this.d = paint7;
        Paint paint8 = new Paint();
        Paint paint9 = new Paint();
        this.e = paint9;
        Paint paint10 = new Paint();
        this.f = paint10;
        Paint paint11 = new Paint();
        this.g = paint11;
        Paint paint12 = new Paint();
        Paint paint13 = new Paint();
        this.h = paint13;
        Paint paint14 = new Paint();
        this.i = paint14;
        paint.setAntiAlias(true);
        Paint.Align align = Paint.Align.CENTER;
        paint.setTextAlign(align);
        paint.setColor(-15658735);
        paint.setFakeBoldText(true);
        paint2.setAntiAlias(true);
        paint2.setTextAlign(align);
        paint2.setColor(-1973791);
        paint2.setFakeBoldText(true);
        paint3.setAntiAlias(true);
        paint3.setTextAlign(align);
        paint4.setAntiAlias(true);
        paint4.setTextAlign(align);
        paint5.setAntiAlias(true);
        paint5.setTextAlign(align);
        paint13.setAntiAlias(true);
        paint13.setFakeBoldText(true);
        paint14.setAntiAlias(true);
        paint14.setFakeBoldText(true);
        paint14.setTextAlign(align);
        paint6.setAntiAlias(true);
        paint6.setTextAlign(align);
        paint9.setAntiAlias(true);
        Paint.Style style = Paint.Style.FILL;
        paint9.setStyle(style);
        paint9.setTextAlign(align);
        paint9.setColor(-1223853);
        paint9.setFakeBoldText(true);
        paint10.setAntiAlias(true);
        paint10.setStyle(style);
        paint10.setTextAlign(align);
        paint10.setColor(-1223853);
        paint10.setFakeBoldText(true);
        paint7.setAntiAlias(true);
        paint7.setStyle(style);
        paint7.setStrokeWidth(2.0f);
        paint7.setColor(-1052689);
        paint11.setAntiAlias(true);
        paint11.setTextAlign(align);
        paint11.setColor(-65536);
        paint11.setFakeBoldText(true);
        paint12.setAntiAlias(true);
        paint12.setTextAlign(align);
        paint12.setColor(-65536);
        paint12.setFakeBoldText(true);
        paint8.setAntiAlias(true);
        paint8.setStyle(style);
        paint8.setStrokeWidth(2.0f);
    }
}
