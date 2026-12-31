package com.andrognito.patternlockview;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;

/**
 * PatternLockView 的 ValueAnimator 监听器。
 *
 * 说明：原版 APK 中该类被 R8 横向合并成一个 13 分支的动画监听器（同时服务 material、calendar 等
 * 多个库），这里只保留 PatternLockView 用到的两个分支（0/1）。
 */
public final class c extends AnimatorListenerAdapter {

    /* renamed from: a, reason: collision with root package name */
    public final int f446a;

    /* renamed from: b, reason: collision with root package name */
    public final Object f447b;

    public c(int i10, Object obj) {
        this.f446a = i10;
        this.f447b = obj;
    }

    @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
    public void onAnimationCancel(Animator animator) {
        super.onAnimationCancel(animator);
    }

    @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
    public void onAnimationEnd(Animator animator) {
        switch (this.f446a) {
            case 0:
                ((f) this.f447b).d = null;
                break;
            case 1:
                a aVar = (a) this.f447b;
                if (aVar != null) {
                    aVar.run();
                }
                break;
            default:
                super.onAnimationEnd(animator);
                break;
        }
    }

    @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
    public void onAnimationRepeat(Animator animator) {
        super.onAnimationRepeat(animator);
    }

    @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
    public void onAnimationStart(Animator animator) {
        super.onAnimationStart(animator);
    }
}
