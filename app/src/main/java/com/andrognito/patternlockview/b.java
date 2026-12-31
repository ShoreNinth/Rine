package com.andrognito.patternlockview;

import android.animation.ValueAnimator;

/* loaded from: classes.dex */
public final class b implements ValueAnimator.AnimatorUpdateListener {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ f f442a;

    /* renamed from: b, reason: collision with root package name */
    public final /* synthetic */ float f443b;
    public final /* synthetic */ float c;
    public final /* synthetic */ float d;

    /* renamed from: e, reason: collision with root package name */
    public final /* synthetic */ float f444e;

    /* renamed from: f, reason: collision with root package name */
    public final /* synthetic */ PatternLockView f445f;

    public b(PatternLockView patternLockView, f fVar, float f3, float f7, float f10, float f11) {
        this.f445f = patternLockView;
        this.f442a = fVar;
        this.f443b = f3;
        this.c = f7;
        this.d = f10;
        this.f444e = f11;
    }

    @Override // android.animation.ValueAnimator.AnimatorUpdateListener
    public final void onAnimationUpdate(ValueAnimator valueAnimator) {
        float fFloatValue = ((Float) valueAnimator.getAnimatedValue()).floatValue();
        float f3 = 1.0f - fFloatValue;
        float f7 = (this.c * fFloatValue) + (this.f443b * f3);
        f fVar = this.f442a;
        fVar.b = f7;
        fVar.c = (fFloatValue * this.f444e) + (f3 * this.d);
        this.f445f.invalidate();
    }
}
