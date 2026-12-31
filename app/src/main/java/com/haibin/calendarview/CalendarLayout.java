package com.haibin.calendarview;


import dev.shoreninth.rine.R;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.os.Bundle;
import android.os.Parcelable;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.LinearLayout;
import androidx.recyclerview.widget.RecyclerView;
/* loaded from: classes2.dex */
public class CalendarLayout extends LinearLayout {

    /* renamed from: a, reason: collision with root package name */
    public int a;

    /* renamed from: b, reason: collision with root package name */
    public final int b;
    public boolean c;
    public MonthViewPager d;

    /* renamed from: e, reason: collision with root package name */
    public CalendarView e;

    /* renamed from: f, reason: collision with root package name */
    public WeekViewPager f;
    public YearViewPager g;

    /* renamed from: h, reason: collision with root package name */
    public ViewGroup h;

    /* renamed from: i, reason: collision with root package name */
    public final int i;

    /* renamed from: j, reason: collision with root package name */
    public final int j;

    /* renamed from: k, reason: collision with root package name */
    public int k;

    /* renamed from: l, reason: collision with root package name */
    public int l;

    /* renamed from: m, reason: collision with root package name */
    public float m;

    /* renamed from: n, reason: collision with root package name */
    public float n;

    /* renamed from: o, reason: collision with root package name */
    public float o;

    /* renamed from: p, reason: collision with root package name */
    public boolean p;

    /* renamed from: q, reason: collision with root package name */
    public final int q;

    /* renamed from: r, reason: collision with root package name */
    public final VelocityTracker r;

    /* renamed from: s, reason: collision with root package name */
    public final int s;

    /* renamed from: t, reason: collision with root package name */
    public int t;

    /* renamed from: u, reason: collision with root package name */
    public v u;

    public CalendarLayout(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.l = 0;
        this.p = false;
        setOrientation(1);
        TypedArray typedArrayObtainStyledAttributes = context.obtainStyledAttributes(attributeSet, R.styleable.CalendarLayout);
        this.q = typedArrayObtainStyledAttributes.getResourceId(R.styleable.CalendarLayout_calendar_content_view_id, 0);
        this.b = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarLayout_default_status, 0);
        this.j = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarLayout_calendar_show_mode, 0);
        this.i = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarLayout_gesture_mode, 0);
        typedArrayObtainStyledAttributes.recycle();
        this.r = VelocityTracker.obtain();
        ViewConfiguration viewConfiguration = ViewConfiguration.get(context);
        viewConfiguration.getScaledTouchSlop();
        this.s = viewConfiguration.getScaledMaximumFlingVelocity();
    }

    public static void a(CalendarLayout calendarLayout) {
        if (calendarLayout.f.getVisibility() != 0) {
            v vVar = calendarLayout.u;
        }
        WeekViewPager weekViewPager = calendarLayout.f;
        if (weekViewPager != null && weekViewPager.getAdapter() != null) {
            calendarLayout.f.getAdapter().notifyDataSetChanged();
            calendarLayout.f.setVisibility(0);
        }
        calendarLayout.d.setVisibility(4);
    }

    private int getCalendarViewHeight() {
        if (this.d.getVisibility() == 0) {
            return this.d.getHeight() + this.u.g0;
        }
        v vVar = this.u;
        return vVar.g0 + vVar.e0;
    }

    public final boolean b(int i10) {
        int i11 = 0;
        if (this.p || this.j == 1 || this.h == null) {
            return false;
        }
        if (this.d.getVisibility() != 0) {
            this.f.setVisibility(8);
            if (this.d.getVisibility() != 0) {
                v vVar = this.u;
            }
            this.c = false;
            this.d.setVisibility(0);
        }
        ViewGroup viewGroup = this.h;
        ObjectAnimator objectAnimatorOfFloat = ObjectAnimator.ofFloat(viewGroup, "translationY", viewGroup.getTranslationY(), 0.0f);
        objectAnimatorOfFloat.setDuration(i10);
        objectAnimatorOfFloat.addUpdateListener(new g(this, i11));
        objectAnimatorOfFloat.addListener(new h(this, i11));
        objectAnimatorOfFloat.start();
        return true;
    }

    public final boolean c() {
        android.view.View recyclerView = this.h;
        if (recyclerView instanceof RecyclerView) {
            return ((RecyclerView) recyclerView).computeVerticalScrollOffset() == 0;
        }
        if (!(recyclerView instanceof AbsListView)) {
            return recyclerView.getScrollY() == 0;
        }
        AbsListView absListView = (AbsListView) recyclerView;
        return absListView.getFirstVisiblePosition() == 0 && absListView.getChildAt(0).getTop() == 0;
    }

    public final boolean d(int i10) {
        ViewGroup viewGroup;
        int i11 = 1;
        if (this.i == 2) {
            requestLayout();
        }
        if (this.p || (viewGroup = this.h) == null) {
            return false;
        }
        ObjectAnimator objectAnimatorOfFloat = ObjectAnimator.ofFloat(viewGroup, "translationY", viewGroup.getTranslationY(), -this.k);
        objectAnimatorOfFloat.setDuration(i10);
        objectAnimatorOfFloat.addUpdateListener(new g(this, i11));
        objectAnimatorOfFloat.addListener(new h(this, i11));
        objectAnimatorOfFloat.start();
        return true;
    }

    @Override // android.view.ViewGroup, android.view.View
    public final boolean dispatchTouchEvent(MotionEvent motionEvent) {
        CalendarView calendarView;
        ViewGroup viewGroup;
        if (this.p) {
            return super.dispatchTouchEvent(motionEvent);
        }
        if (this.i == 2) {
            return super.dispatchTouchEvent(motionEvent);
        }
        if (this.g == null || (calendarView = this.e) == null || calendarView.getVisibility() == 8 || (viewGroup = this.h) == null || viewGroup.getVisibility() != 0) {
            return super.dispatchTouchEvent(motionEvent);
        }
        int i10 = this.j;
        if (i10 == 2 || i10 == 1) {
            return super.dispatchTouchEvent(motionEvent);
        }
        if (this.g.getVisibility() == 0) {
            return super.dispatchTouchEvent(motionEvent);
        }
        this.u.getClass();
        int action = motionEvent.getAction();
        float y3 = motionEvent.getY();
        if (action != 2 || y3 - this.n <= 0.0f || this.h.getTranslationY() != (-this.k) || !c()) {
            return super.dispatchTouchEvent(motionEvent);
        }
        requestDisallowInterceptTouchEvent(false);
        return super.dispatchTouchEvent(motionEvent);
    }

    public final void e() {
        this.d.setTranslationY(this.l * ((this.h.getTranslationY() * 1.0f) / this.k));
    }

    public final void f() {
        ViewGroup viewGroup;
        v vVar = this.u;
        Calendar calendar = vVar.s0;
        if (vVar.c == 0) {
            this.k = this.t * 5;
        } else {
            this.k = a0.j(calendar.getYear(), calendar.getMonth(), this.t, this.u.b) - this.t;
        }
        if (this.f.getVisibility() != 0 || (viewGroup = this.h) == null) {
            return;
        }
        viewGroup.setTranslationY(-this.k);
    }

    public final void g(int i10) {
        this.l = (((i10 + 7) / 7) - 1) * this.t;
    }

    public final void h(int i10) {
        this.l = (i10 - 1) * this.t;
    }

    @Override // android.view.View
    public final void onFinishInflate() {
        super.onFinishInflate();
        this.d = (MonthViewPager) findViewById(c0.vp_month);
        this.f = (WeekViewPager) findViewById(c0.vp_week);
        if (getChildCount() > 0) {
            this.e = (CalendarView) getChildAt(0);
        }
        this.h = (ViewGroup) findViewById(this.q);
        this.g = (YearViewPager) findViewById(c0.selectLayout);
    }

    @Override // android.view.ViewGroup
    public final boolean onInterceptTouchEvent(MotionEvent motionEvent) {
        CalendarView calendarView;
        ViewGroup viewGroup;
        if (this.p) {
            return true;
        }
        if (this.i == 2) {
            return false;
        }
        if (this.g == null || (calendarView = this.e) == null || calendarView.getVisibility() == 8 || (viewGroup = this.h) == null || viewGroup.getVisibility() != 0) {
            return super.onInterceptTouchEvent(motionEvent);
        }
        int i10 = this.j;
        if (i10 == 2 || i10 == 1) {
            return false;
        }
        if (this.g.getVisibility() == 0) {
            return super.onInterceptTouchEvent(motionEvent);
        }
        this.u.getClass();
        int action = motionEvent.getAction();
        float y3 = motionEvent.getY();
        float x2 = motionEvent.getX();
        if (action == 0) {
            this.a = motionEvent.getPointerId(motionEvent.getActionIndex());
            this.m = y3;
            this.n = y3;
            this.o = x2;
        } else if (action == 2) {
            float f3 = y3 - this.n;
            float f7 = x2 - this.o;
            if (f3 < 0.0f && this.h.getTranslationY() == (-this.k)) {
                return false;
            }
            if (f3 > 0.0f && this.h.getTranslationY() == (-this.k)) {
                v vVar = this.u;
                if (y3 >= vVar.e0 + vVar.g0 && !c()) {
                    return false;
                }
            }
            if (f3 > 0.0f && this.h.getTranslationY() == 0.0f && y3 >= a0.d(getContext(), 98.0f)) {
                return false;
            }
            if (Math.abs(f3) > Math.abs(f7) && ((f3 > 0.0f && this.h.getTranslationY() <= 0.0f) || (f3 < 0.0f && this.h.getTranslationY() >= (-this.k)))) {
                this.n = y3;
                return true;
            }
        }
        return super.onInterceptTouchEvent(motionEvent);
    }

    @Override // android.widget.LinearLayout, android.view.View
    public final void onMeasure(int i10, int i11) {
        if (this.h == null || this.e == null) {
            super.onMeasure(i10, i11);
            return;
        }
        int year = this.u.s0.getYear();
        int month = this.u.s0.getMonth();
        int iD = a0.d(getContext(), 1.0f);
        v vVar = this.u;
        int i12 = iD + vVar.g0;
        int iK = a0.k(year, month, vVar.e0, vVar.b, vVar.c) + i12;
        int size = View.MeasureSpec.getSize(i11);
        if (this.u.f0) {
            super.onMeasure(i10, i11);
            this.h.measure(i10, View.MeasureSpec.makeMeasureSpec((size - i12) - this.u.e0, 1073741824));
            ViewGroup viewGroup = this.h;
            viewGroup.layout(viewGroup.getLeft(), this.h.getTop(), this.h.getRight(), this.h.getBottom());
            return;
        }
        if (iK >= size && this.d.getHeight() > 0) {
            i11 = View.MeasureSpec.makeMeasureSpec(iK + i12 + this.u.g0, 1073741824);
            size = iK;
        } else if (iK < size && this.d.getHeight() > 0) {
            i11 = View.MeasureSpec.makeMeasureSpec(size, 1073741824);
        }
        if (this.j == 2 || this.e.getVisibility() == 8) {
            iK = this.e.getVisibility() == 8 ? 0 : this.e.getHeight();
        } else if (this.i != 2 || this.p || this.d.getVisibility() != 0) {
            size -= i12;
            iK = this.t;
        }
        int i13 = size - iK;
        super.onMeasure(i10, i11);
        this.h.measure(i10, View.MeasureSpec.makeMeasureSpec(i13, 1073741824));
        ViewGroup viewGroup2 = this.h;
        viewGroup2.layout(viewGroup2.getLeft(), this.h.getTop(), this.h.getRight(), this.h.getBottom());
    }

    @Override // android.view.View
    public final void onRestoreInstanceState(Parcelable parcelable) {
        Bundle bundle = (Bundle) parcelable;
        Parcelable parcelable2 = bundle.getParcelable("super");
        if (bundle.getBoolean("isExpand")) {
            post(new f(this, 0));
        } else {
            post(new f(this, 1));
        }
        super.onRestoreInstanceState(parcelable2);
    }

    @Override // android.view.View
    public final Parcelable onSaveInstanceState() {
        Bundle bundle = new Bundle();
        bundle.putParcelable("super", super.onSaveInstanceState());
        bundle.putBoolean("isExpand", this.d.getVisibility() == 0);
        return bundle;
    }

    /* JADX WARN: Removed duplicated region for block: B:35:0x005b  */
    @Override // android.view.View
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public final boolean onTouchEvent(MotionEvent motionEvent) {
        int i10;
        CalendarView calendarView;
        if (this.i == 2 || (i10 = this.j) == 2 || i10 == 1 || this.u == null || this.h == null || (calendarView = this.e) == null || calendarView.getVisibility() == 8) {
            return false;
        }
        int action = motionEvent.getAction();
        float y3 = motionEvent.getY();
        VelocityTracker velocityTracker = this.r;
        velocityTracker.addMovement(motionEvent);
        if (action == 0) {
            this.a = motionEvent.getPointerId(motionEvent.getActionIndex());
            this.m = y3;
            this.n = y3;
            return true;
        }
        if (action == 1) {
            velocityTracker.computeCurrentVelocity(1000, this.s);
            float yVelocity = velocityTracker.getYVelocity();
            if (this.h.getTranslationY() == 0.0f || this.h.getTranslationY() == this.k) {
                b(240);
            } else {
                if (Math.abs(yVelocity) >= 800.0f) {
                    if (yVelocity < 0.0f) {
                        d(240);
                    } else {
                        b(240);
                    }
                    return super.onTouchEvent(motionEvent);
                }
                if (motionEvent.getY() - this.m > 0.0f) {
                    b(240);
                } else {
                    d(240);
                }
            }
        } else if (action == 2) {
            if (motionEvent.findPointerIndex(this.a) == -1) {
                this.a = -1;
            }
            if (this.a == -1) {
                this.n = y3;
                this.a = 1;
            }
            float f3 = y3 - this.n;
            if (f3 < 0.0f && this.h.getTranslationY() == (-this.k)) {
                this.n = y3;
                motionEvent.setAction(0);
                dispatchTouchEvent(motionEvent);
                this.f.setVisibility(0);
                this.d.setVisibility(4);
                if (!this.c) {
                    this.u.getClass();
                }
                this.c = true;
                return true;
            }
            this.f.setVisibility(8);
            this.d.setVisibility(0);
            if (f3 > 0.0f && this.h.getTranslationY() + f3 >= 0.0f) {
                this.h.setTranslationY(0.0f);
                e();
                this.n = y3;
                return super.onTouchEvent(motionEvent);
            }
            if (f3 < 0.0f) {
                float translationY = this.h.getTranslationY() + f3;
                float f7 = -this.k;
                if (translationY <= f7) {
                    this.h.setTranslationY(f7);
                    e();
                    this.n = y3;
                    return super.onTouchEvent(motionEvent);
                }
            }
            ViewGroup viewGroup = this.h;
            viewGroup.setTranslationY(viewGroup.getTranslationY() + f3);
            e();
            this.n = y3;
        } else if (action == 3 || action == 6) {
            // smali CalendarLayout.smali:2832(action==3)/2846(action==6) 同跳 :cond_5b（指针索引复位 + 记录 y）
            int iFindPointerIndex = motionEvent.findPointerIndex(this.a);
            if (iFindPointerIndex == -1) {
                this.a = -1;
            }
            if (this.a != -1) {
                this.n = motionEvent.getY(iFindPointerIndex);
            }
        } else if (action == 5) {
            int pointerId = motionEvent.getPointerId(motionEvent.getActionIndex());
            this.a = pointerId;
            if (pointerId == 0) {
                this.n = motionEvent.getY(pointerId);
            }
        }
        return super.onTouchEvent(motionEvent);
    }

    public final void setup(v vVar) {
        this.u = vVar;
        this.t = vVar.e0;
        Calendar calendarB = vVar.r0.isAvailable() ? vVar.r0 : vVar.b();
        g((calendarB.getDay() + a0.m(calendarB, this.u.b)) - 1);
        f();
    }
}
