package com.andrognito.patternlockview;

import android.animation.ValueAnimator;

/* loaded from: classes.dex */
public final class d implements ValueAnimator.AnimatorUpdateListener {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ f f448a;

    /* renamed from: b, reason: collision with root package name */
    public final /* synthetic */ PatternLockView f449b;

    public d(PatternLockView patternLockView, f fVar) {
        this.f449b = patternLockView;
        this.f448a = fVar;
    }

    @Override // android.animation.ValueAnimator.AnimatorUpdateListener
    public final void onAnimationUpdate(ValueAnimator valueAnimator) {
        this.f448a.a = ((Float) valueAnimator.getAnimatedValue()).floatValue();
        this.f449b.invalidate();
    }
}
