package com.haibin.calendarview;

import android.text.TextUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/* loaded from: classes2.dex */
public final class v {
    public int A;
    public int B;
    public int C;
    public int D;
    public int E;
    public int F;
    public int G;
    public int H;
    public int I;
    public int J;
    public int K;
    public int L;
    public int M;
    public int N;
    public int O;
    public int P;
    public Class Q;
    public Class R;
    public String S;
    public Class T;
    public Class U;
    public String V;
    public int W;
    public int X;
    public int Y;
    public int Z;

    /* renamed from: a, reason: collision with root package name */
    public int a;

    /* renamed from: a0, reason: collision with root package name */
    public int a0;

    /* renamed from: b, reason: collision with root package name */
    public int b;

    /* renamed from: b0, reason: collision with root package name */
    public int b0;
    public int c;

    /* renamed from: c0, reason: collision with root package name */
    public int c0;
    public int d;

    /* renamed from: d0, reason: collision with root package name */
    public int d0;

    /* renamed from: e, reason: collision with root package name */
    public int e;

    /* renamed from: e0, reason: collision with root package name */
    public int e0;

    /* renamed from: f, reason: collision with root package name */
    public int f;
    public boolean f0;
    public int g;
    public int g0;

    /* renamed from: h, reason: collision with root package name */
    public int h;
    public Calendar h0;

    /* renamed from: i, reason: collision with root package name */
    public int i;

    /* renamed from: i0, reason: collision with root package name */
    public boolean i0;

    /* renamed from: j, reason: collision with root package name */
    public int j;

    /* renamed from: j0, reason: collision with root package name */
    public boolean j0;

    /* renamed from: k, reason: collision with root package name */
    public int k;

    /* renamed from: k0, reason: collision with root package name */
    public boolean k0;

    /* renamed from: l, reason: collision with root package name */
    public int l;
    public int l0;

    /* renamed from: m, reason: collision with root package name */
    public int m;

    /* renamed from: m0, reason: collision with root package name */
    public Map m0;

    /* renamed from: n, reason: collision with root package name */
    public int n;

    /* renamed from: n0, reason: collision with root package name */
    public k n0;

    /* renamed from: o, reason: collision with root package name */
    public int o;

    /* renamed from: o0, reason: collision with root package name */
    public o o0;

    /* renamed from: p, reason: collision with root package name */
    public int p;

    /* renamed from: p0, reason: collision with root package name */
    public i p0;

    /* renamed from: q, reason: collision with root package name */
    public int q;

    /* renamed from: q0, reason: collision with root package name */
    public q q0;

    /* renamed from: r, reason: collision with root package name */
    public int r;

    /* renamed from: r0, reason: collision with root package name */
    public Calendar r0;

    /* renamed from: s, reason: collision with root package name */
    public int s;

    /* renamed from: s0, reason: collision with root package name */
    public Calendar s0;

    /* renamed from: t, reason: collision with root package name */
    public int t;

    /* renamed from: t0, reason: collision with root package name */
    public HashMap t0;

    /* renamed from: u, reason: collision with root package name */
    public int u;
    public int u0;
    public int v;

    /* renamed from: v0, reason: collision with root package name */
    public Calendar v0;

    /* renamed from: w, reason: collision with root package name */
    public int w;

    /* renamed from: w0, reason: collision with root package name */
    public Calendar w0;

    /* renamed from: x, reason: collision with root package name */
    public int x;

    /* renamed from: x0, reason: collision with root package name */
    public int x0;

    /* renamed from: y, reason: collision with root package name */
    public int y;

    /* renamed from: y0, reason: collision with root package name */
    public int y0;

    /* renamed from: z, reason: collision with root package name */
    public int z;

    public final void a(ArrayList arrayList) {
        Map map = this.m0;
        if (map == null || map.size() == 0) {
            return;
        }
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            Calendar calendar = (Calendar) it.next();
            if (this.m0.containsKey(calendar.toString())) {
                Calendar calendar2 = (Calendar) this.m0.get(calendar.toString());
                if (calendar2 != null) {
                    calendar.setScheme(TextUtils.isEmpty(calendar2.getScheme()) ? this.V : calendar2.getScheme());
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

    public final Calendar b() {
        Calendar calendar = new Calendar();
        calendar.setYear(this.h0.getYear());
        calendar.setWeek(this.h0.getWeek());
        calendar.setMonth(this.h0.getMonth());
        calendar.setDay(this.h0.getDay());
        calendar.setCurrentDay(true);
        com.haibin.calendarview.z.f(calendar);
        return calendar;
    }

    public final Calendar c() {
        Calendar calendar = new Calendar();
        calendar.setYear(this.X);
        calendar.setMonth(this.Z);
        calendar.setDay(this.b0);
        calendar.setCurrentDay(calendar.equals(this.h0));
        com.haibin.calendarview.z.f(calendar);
        return calendar;
    }

    public final Calendar d() {
        Calendar calendar = new Calendar();
        calendar.setYear(this.W);
        calendar.setMonth(this.Y);
        calendar.setDay(this.a0);
        calendar.setCurrentDay(calendar.equals(this.h0));
        com.haibin.calendarview.z.f(calendar);
        return calendar;
    }

    public final void e() {
        Map map = this.m0;
        if (map == null || map.size() <= 0) {
            this.r0.clearScheme();
            return;
        }
        String string = this.r0.toString();
        if (this.m0.containsKey(string)) {
            this.r0.mergeScheme((Calendar) this.m0.get(string), this.V);
        }
    }
}
