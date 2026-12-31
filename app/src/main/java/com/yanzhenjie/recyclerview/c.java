package com.yanzhenjie.recyclerview;

import android.view.View;
import android.widget.OverScroller;

/* loaded from: classes2.dex */
public abstract class c {

    /* renamed from: a, reason: collision with root package name */
    public final int a;

    /* renamed from: b, reason: collision with root package name */
    public final View b;
    public final SwipeScrollResult c = new SwipeScrollResult(0, 0, false);

    public c(int i10, View view) {
        this.a = i10;
        this.b = view;
    }

    public abstract void a(OverScroller overScroller, int i10, int i11);

    public abstract void b(OverScroller overScroller, int i10, int i11);

    public abstract SwipeScrollResult c(int i10, int i11);

    public abstract boolean d(float f3, int i10);
}
