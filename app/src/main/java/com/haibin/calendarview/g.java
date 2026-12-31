package com.haibin.calendarview;

import android.animation.ValueAnimator;

/* loaded from: classes2.dex */
public final class g implements ValueAnimator.AnimatorUpdateListener {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ int f2198a;

    /* renamed from: b, reason: collision with root package name */
    public final /* synthetic */ CalendarLayout f2199b;

    public /* synthetic */ g(CalendarLayout calendarLayout, int i10) {
        this.f2198a = i10;
        this.f2199b = calendarLayout;
    }

    @Override // android.animation.ValueAnimator.AnimatorUpdateListener
    public final void onAnimationUpdate(ValueAnimator valueAnimator) {
        switch (this.f2198a) {
            case 0:
                float fFloatValue = ((Float) valueAnimator.getAnimatedValue()).floatValue() * 1.0f;
                CalendarLayout calendarLayout = this.f2199b;
                calendarLayout.d.setTranslationY(calendarLayout.l * (fFloatValue / calendarLayout.k));
                calendarLayout.p = true;
                break;
            default:
                float fFloatValue2 = ((Float) valueAnimator.getAnimatedValue()).floatValue() * 1.0f;
                CalendarLayout calendarLayout2 = this.f2199b;
                calendarLayout2.d.setTranslationY(calendarLayout2.l * (fFloatValue2 / calendarLayout2.k));
                calendarLayout2.p = true;
                break;
        }
    }
}
