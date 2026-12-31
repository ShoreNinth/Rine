package com.haibin.calendarview;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;

/* loaded from: classes2.dex */
public final class h extends AnimatorListenerAdapter {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ int f2200a;

    /* renamed from: b, reason: collision with root package name */
    public final /* synthetic */ CalendarLayout f2201b;

    public /* synthetic */ h(CalendarLayout calendarLayout, int i10) {
        this.f2200a = i10;
        this.f2201b = calendarLayout;
    }

    @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
    public final void onAnimationEnd(Animator animator) {
        switch (this.f2200a) {
            case 0:
                super.onAnimationEnd(animator);
                CalendarLayout calendarLayout = this.f2201b;
                calendarLayout.p = false;
                if (calendarLayout.i == 2) {
                    calendarLayout.requestLayout();
                }
                if (calendarLayout.d.getVisibility() != 0) {
                    v vVar = calendarLayout.u;
                }
                calendarLayout.f.setVisibility(8);
                calendarLayout.d.setVisibility(0);
                calendarLayout.u.getClass();
                calendarLayout.c = false;
                break;
            default:
                super.onAnimationEnd(animator);
                CalendarLayout calendarLayout2 = this.f2201b;
                calendarLayout2.p = false;
                CalendarLayout.a(calendarLayout2);
                calendarLayout2.c = true;
                break;
        }
    }
}
