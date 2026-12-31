package com.haibin.calendarview;

import android.content.Context;
import android.graphics.Paint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import androidx.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Map;

/* loaded from: classes2.dex */
public abstract class BaseView extends View implements View.OnClickListener, View.OnLongClickListener {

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
    public final Paint j;

    /* renamed from: k, reason: collision with root package name */
    public final Paint k;

    /* renamed from: l, reason: collision with root package name */
    public final Paint l;

    /* renamed from: m, reason: collision with root package name */
    public final Paint m;

    /* renamed from: n, reason: collision with root package name */
    public CalendarLayout n;

    /* renamed from: o, reason: collision with root package name */
    public ArrayList o;

    /* renamed from: p, reason: collision with root package name */
    public int p;

    /* renamed from: q, reason: collision with root package name */
    public int q;

    /* renamed from: r, reason: collision with root package name */
    public float r;

    /* renamed from: s, reason: collision with root package name */
    public float s;

    /* renamed from: t, reason: collision with root package name */
    public float t;

    /* renamed from: u, reason: collision with root package name */
    public boolean u;
    public int v;

    public BaseView(Context context, @Nullable AttributeSet attributeSet) {
        super(context, attributeSet);
        Paint paint = new Paint();
        this.b = paint;
        Paint paint2 = new Paint();
        this.c = paint2;
        Paint paint3 = new Paint();
        this.d = paint3;
        Paint paint4 = new Paint();
        this.e = paint4;
        Paint paint5 = new Paint();
        this.f = paint5;
        Paint paint6 = new Paint();
        this.g = paint6;
        Paint paint7 = new Paint();
        this.h = paint7;
        Paint paint8 = new Paint();
        this.i = paint8;
        Paint paint9 = new Paint();
        this.j = paint9;
        Paint paint10 = new Paint();
        this.k = paint10;
        Paint paint11 = new Paint();
        this.l = paint11;
        Paint paint12 = new Paint();
        this.m = paint12;
        this.u = true;
        this.v = -1;
        paint.setAntiAlias(true);
        Paint.Align align = Paint.Align.CENTER;
        paint.setTextAlign(align);
        paint.setColor(-15658735);
        paint.setFakeBoldText(true);
        paint.setTextSize(a0.d(context, 14.0f));
        paint2.setAntiAlias(true);
        paint2.setTextAlign(align);
        paint2.setColor(-1973791);
        paint2.setFakeBoldText(true);
        paint2.setTextSize(a0.d(context, 14.0f));
        paint3.setAntiAlias(true);
        paint3.setTextAlign(align);
        paint4.setAntiAlias(true);
        paint4.setTextAlign(align);
        paint5.setAntiAlias(true);
        paint5.setTextAlign(align);
        paint6.setAntiAlias(true);
        paint6.setTextAlign(align);
        paint9.setAntiAlias(true);
        Paint.Style style = Paint.Style.FILL;
        paint9.setStyle(style);
        paint9.setTextAlign(align);
        paint9.setColor(-1223853);
        paint9.setFakeBoldText(true);
        paint9.setTextSize(a0.d(context, 14.0f));
        paint10.setAntiAlias(true);
        paint10.setStyle(style);
        paint10.setTextAlign(align);
        paint10.setColor(-1223853);
        paint10.setFakeBoldText(true);
        paint10.setTextSize(a0.d(context, 14.0f));
        paint7.setAntiAlias(true);
        paint7.setStyle(style);
        paint7.setStrokeWidth(2.0f);
        paint7.setColor(-1052689);
        paint11.setAntiAlias(true);
        paint11.setTextAlign(align);
        paint11.setColor(-65536);
        paint11.setFakeBoldText(true);
        paint11.setTextSize(a0.d(context, 14.0f));
        paint12.setAntiAlias(true);
        paint12.setTextAlign(align);
        paint12.setColor(-65536);
        paint12.setFakeBoldText(true);
        paint12.setTextSize(a0.d(context, 14.0f));
        paint8.setAntiAlias(true);
        paint8.setStyle(style);
        paint8.setStrokeWidth(2.0f);
        setOnClickListener(this);
        setOnLongClickListener(this);
    }

    public final void a() {
        Map map = this.a.m0;
        if (map == null || map.size() == 0) {
            return;
        }
        Iterator it = this.o.iterator();
        while (it.hasNext()) {
            Calendar calendar = (Calendar) it.next();
            if (this.a.m0.containsKey(calendar.toString())) {
                Calendar calendar2 = (Calendar) this.a.m0.get(calendar.toString());
                if (calendar2 != null) {
                    calendar.setScheme(TextUtils.isEmpty(calendar2.getScheme()) ? this.a.V : calendar2.getScheme());
                    calendar.setSchemeColor(calendar2.getSchemeColor());
                    calendar.setSchemes(calendar2.getSchemes());
                }
            } else {
                calendar.setScheme("");
                calendar.setSchemeColor(0);
                calendar.setSchemes(null);
            }
        }
    }

    public void b() {
    }

    public final boolean c(Calendar calendar) {
        v vVar = this.a;
        return vVar != null && a0.u(calendar, vVar);
    }

    public final void d() {
        Map map = this.a.m0;
        if (map != null && map.size() != 0) {
            a();
            invalidate();
            return;
        }
        Iterator it = this.o.iterator();
        while (it.hasNext()) {
            Calendar calendar = (Calendar) it.next();
            calendar.setScheme("");
            calendar.setSchemeColor(0);
            calendar.setSchemes(null);
        }
        invalidate();
    }

    public void e() {
        this.p = this.a.e0;
        Paint.FontMetrics fontMetrics = this.b.getFontMetrics();
        this.r = ((fontMetrics.bottom - fontMetrics.top) / 2.0f) + (this.p / 2 - fontMetrics.descent);
    }

    public final void f() {
        v vVar = this.a;
        if (vVar == null) {
            return;
        }
        Paint paint = this.l;
        paint.setColor(vVar.e);
        Paint paint2 = this.m;
        paint2.setColor(this.a.f);
        Paint paint3 = this.b;
        paint3.setColor(this.a.k);
        Paint paint4 = this.c;
        paint4.setColor(this.a.j);
        Paint paint5 = this.d;
        paint5.setColor(this.a.n);
        Paint paint6 = this.e;
        paint6.setColor(this.a.m);
        Paint paint7 = this.k;
        paint7.setColor(this.a.l);
        Paint paint8 = this.f;
        paint8.setColor(this.a.o);
        Paint paint9 = this.g;
        paint9.setColor(this.a.i);
        this.h.setColor(this.a.O);
        Paint paint10 = this.j;
        paint10.setColor(this.a.h);
        paint3.setTextSize(this.a.c0);
        paint4.setTextSize(this.a.c0);
        paint.setTextSize(this.a.c0);
        paint10.setTextSize(this.a.c0);
        paint7.setTextSize(this.a.c0);
        paint5.setTextSize(this.a.d0);
        paint6.setTextSize(this.a.d0);
        paint2.setTextSize(this.a.d0);
        paint8.setTextSize(this.a.d0);
        paint9.setTextSize(this.a.d0);
        Paint paint11 = this.i;
        paint11.setStyle(Paint.Style.FILL);
        paint11.setColor(this.a.P);
    }

    public int getCalendarPaddingLeft() {
        v vVar = this.a;
        if (vVar != null) {
            return vVar.w;
        }
        return 0;
    }

    public int getCalendarPaddingRight() {
        v vVar = this.a;
        if (vVar != null) {
            return vVar.x;
        }
        return 0;
    }

    public int getWeekStartWith() {
        v vVar = this.a;
        if (vVar != null) {
            return vVar.b;
        }
        return 1;
    }

    @Override // android.view.View
    public final boolean onTouchEvent(MotionEvent motionEvent) {
        if (motionEvent.getPointerCount() > 1) {
            return false;
        }
        int action = motionEvent.getAction();
        if (action == 0) {
            this.s = motionEvent.getX();
            this.t = motionEvent.getY();
            this.u = true;
        } else if (action == 1) {
            this.s = motionEvent.getX();
            this.t = motionEvent.getY();
        } else if (action == 2 && this.u) {
            this.u = Math.abs(motionEvent.getY() - this.t) <= 50.0f;
        }
        return super.onTouchEvent(motionEvent);
    }

    public final void setup(v vVar) {
        this.a = vVar;
        vVar.getClass();
        f();
        e();
        b();
    }
}
