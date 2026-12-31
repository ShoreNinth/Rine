package com.andrognito.patternlockview;

/* loaded from: classes.dex */
public final class a implements Runnable {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ f f440a;

    /* renamed from: b, reason: collision with root package name */
    public final /* synthetic */ PatternLockView f441b;

    public a(PatternLockView patternLockView, f fVar) {
        this.f441b = patternLockView;
        this.f440a = fVar;
    }

    @Override // java.lang.Runnable
    public final void run() {
        PatternLockView patternLockView = this.f441b;
        patternLockView.j(patternLockView.l, patternLockView.k, patternLockView.m, patternLockView.F, this.f440a, null);
    }
}
