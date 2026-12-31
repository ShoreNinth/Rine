package com.haibin.calendarview;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
/* loaded from: classes2.dex */
public final class j extends AnimatorListenerAdapter {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ int f2203a;

    /* renamed from: b, reason: collision with root package name */
    public final /* synthetic */ CalendarView f2204b;

    public /* synthetic */ j(CalendarView calendarView, int i10) {
        this.f2203a = i10;
        this.f2204b = calendarView;
    }

    @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
    public final void onAnimationEnd(Animator animator) {
        switch (this.f2203a) {
            case 0:
                super.onAnimationEnd(animator);
                this.f2204b.f.setVisibility(0);
                break;
            default:
                super.onAnimationEnd(animator);
                CalendarView calendarView = this.f2204b;
                calendarView.a.getClass();
                CalendarLayout calendarLayout = calendarView.g;
                if (calendarLayout != null) {
                    ViewGroup viewGroup = calendarLayout.h;
                    if (viewGroup != null) {
                        viewGroup.setTranslationY(calendarLayout.getHeight() - calendarLayout.d.getHeight());
                        calendarLayout.h.setVisibility(0);
                        calendarLayout.h.animate().translationY(0.0f).setDuration(180L).setInterpolator(new LinearInterpolator()).setListener(new AnimatorListenerAdapter() { /* 原为 material.timepicker.e(1)，onAnimationCancel 为空实现 */ });
                    }
                    if (calendarView.g.d.getVisibility() == 0) {
                        calendarView.b.setVisibility(0);
                    } else {
                        calendarView.c.setVisibility(0);
                        calendarView.g.d(240);
                    }
                } else {
                    calendarView.b.setVisibility(0);
                }
                calendarView.b.clearAnimation();
                break;
        }
    }
}
