package com.haibin.calendarview;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.view.ViewGroup;

/* loaded from: classes2.dex */
public final class f implements Runnable {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ int f2194a;

    /* renamed from: b, reason: collision with root package name */
    public final /* synthetic */ CalendarLayout f2195b;

    public f(CalendarLayout calendarLayout, int i10) {
        this.f2194a = i10;
        this.f2195b = calendarLayout;
    }

    @Override // java.lang.Runnable
    public final void run() {
        CalendarLayout calendarLayout = this.f2195b;
        switch (this.f2194a) {
            case 0:
                calendarLayout.b(0);
                break;
            case 1:
                calendarLayout.d(0);
                break;
            default:
                ViewGroup viewGroup = calendarLayout.h;
                ObjectAnimator objectAnimatorOfFloat = ObjectAnimator.ofFloat(viewGroup, "translationY",
                        viewGroup.getTranslationY(), -calendarLayout.k);
                objectAnimatorOfFloat.setDuration(0L);
                // 原实现是 R8 合并进 com.cxincx.xxjz.setting.auto.u(6, this) 的监听器，这里还原
                objectAnimatorOfFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    @Override
                    public void onAnimationUpdate(ValueAnimator valueAnimator) {
                        float value = ((Float) valueAnimator.getAnimatedValue()).floatValue() * 1.0f;
                        CalendarLayout layout = f.this.f2195b;
                        layout.d.setTranslationY(layout.l * (value / layout.k));
                        layout.p = true;
                    }
                });
                // 原实现是 R8 合并进 com.andrognito.patternlockview.c(8, this) 的监听器，这里还原
                objectAnimatorOfFloat.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animator) {
                        super.onAnimationEnd(animator);
                        CalendarLayout layout = f.this.f2195b;
                        layout.p = false;
                        layout.c = true;
                        CalendarLayout.a(layout);
                    }
                });
                objectAnimatorOfFloat.start();
                break;
        }
    }
}
