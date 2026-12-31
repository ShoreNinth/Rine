package com.yanzhenjie.recyclerview;


import dev.shoreninth.rine.R;
import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.OverScroller;
import android.widget.TextView;
import android.view.MotionEvent;
import androidx.core.view.ViewCompat;

/* loaded from: classes2.dex */
public class SwipeMenuLayout extends FrameLayout {

    /* renamed from: a, reason: collision with root package name */
    public final int a;

    /* renamed from: b, reason: collision with root package name */
    public final int b;
    public final int c;
    public float d;

    /* renamed from: e, reason: collision with root package name */
    public int e;

    /* renamed from: f, reason: collision with root package name */
    public final int f;
    public int g;

    /* renamed from: h, reason: collision with root package name */
    public int h;

    /* renamed from: i, reason: collision with root package name */
    public int i;

    /* renamed from: j, reason: collision with root package name */
    public int j;

    /* renamed from: k, reason: collision with root package name */
    public View k;

    /* renamed from: l, reason: collision with root package name */
    public d l;

    /* renamed from: m, reason: collision with root package name */
    public h m;

    /* renamed from: n, reason: collision with root package name */
    public c n;

    /* renamed from: o, reason: collision with root package name */
    public boolean o;

    /* renamed from: p, reason: collision with root package name */
    public boolean p;

    /* renamed from: q, reason: collision with root package name */
    public boolean q;

    /* renamed from: r, reason: collision with root package name */
    public final OverScroller r;

    /* renamed from: s, reason: collision with root package name */
    public VelocityTracker s;

    /* renamed from: t, reason: collision with root package name */
    public final int t;

    /* renamed from: u, reason: collision with root package name */
    public final int u;

    public SwipeMenuLayout(Context context, AttributeSet attributeSet) {
        this(context, attributeSet, 0);
    }

    public final boolean a() {
        d dVar = this.l;
        if (dVar != null) {
            int scrollX = getScrollX();
            int i10 = (-dVar.b.getWidth()) * dVar.a;
            if (scrollX <= i10 && i10 != 0) {
                return true;
            }
        }
        h hVar = this.m;
        if (hVar == null) {
            return false;
        }
        int scrollX2 = getScrollX();
        int i11 = (-hVar.b.getWidth()) * hVar.a;
        return scrollX2 >= i11 && i11 != 0;
    }

    public final void b(int i10, int i11) {
        h hVar;
        if (this.n != null) {
            if (Math.abs(getScrollX()) < this.n.b.getWidth() * this.d) {
                c();
                return;
            }
            int iAbs = Math.abs(i10);
            int i12 = this.f;
            if (iAbs <= i12 && Math.abs(i11) <= i12) {
                if (a()) {
                    c();
                    return;
                } else {
                    d(this.e);
                    return;
                }
            }
            d dVar = this.l;
            if ((dVar == null || getScrollX() >= (-dVar.b.getWidth()) * dVar.a) && ((hVar = this.m) == null || getScrollX() <= (-hVar.b.getWidth()) * hVar.a)) {
                d(this.e);
            } else {
                c();
            }
        }
    }

    public final void c() {
        int i10 = this.e;
        c cVar = this.n;
        if (cVar != null) {
            cVar.a(this.r, getScrollX(), i10);
            invalidate();
        }
    }

    @Override // android.view.View
    public final void computeScroll() {
        c cVar;
        OverScroller overScroller = this.r;
        if (!overScroller.computeScrollOffset() || (cVar = this.n) == null) {
            return;
        }
        if (cVar instanceof h) {
            scrollTo(Math.abs(overScroller.getCurrX()), 0);
            invalidate();
        } else {
            scrollTo(-Math.abs(overScroller.getCurrX()), 0);
            invalidate();
        }
    }

    public final void d(int i10) {
        c cVar = this.n;
        if (cVar != null) {
            cVar.b(this.r, getScrollX(), i10);
            invalidate();
        }
    }

    public float getOpenPercent() {
        return this.d;
    }

    @Override // android.view.View
    public final void onFinishInflate() {
        super.onFinishInflate();
        int i10 = this.a;
        if (i10 != 0 && this.l == null) {
            this.l = new d(1, findViewById(i10));
        }
        int i11 = this.c;
        if (i11 != 0 && this.m == null) {
            this.m = new h(-1, findViewById(i11));
        }
        int i12 = this.b;
        if (i12 != 0 && this.k == null) {
            this.k = findViewById(i12);
            return;
        }
        TextView textView = new TextView(getContext());
        textView.setClickable(true);
        textView.setGravity(17);
        textView.setTextSize(16.0f);
        textView.setText("You may not have set the ContentView.");
        this.k = textView;
        addView(textView);
    }

    /* JADX WARN: Removed duplicated region for block: B:28:0x005f  */
    @Override // android.view.ViewGroup
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public final boolean onInterceptTouchEvent(MotionEvent motionEvent) {
        boolean zOnInterceptTouchEvent = super.onInterceptTouchEvent(motionEvent);
        if (this.q) {
            int action = motionEvent.getAction();
            if (action == 0) {
                int x2 = (int) motionEvent.getX();
                this.g = x2;
                this.i = x2;
                this.j = (int) motionEvent.getY();
                return false;
            }
            if (action == 1) {
                c cVar = this.n;
                if (cVar != null) {
                    boolean z4 = cVar.d(motionEvent.getX(), getWidth());
                    if (a() && z4) {
                        c();
                        return true;
                    }
                }
            } else if (action == 2) {
                int x7 = (int) (motionEvent.getX() - this.i);
                int y3 = (int) (motionEvent.getY() - this.j);
                if (Math.abs(x7) > this.f && Math.abs(x7) > Math.abs(y3)) {
                    return true;
                }
            } else if (action == 3) {
                OverScroller overScroller = this.r;
                if (!overScroller.isFinished()) {
                    overScroller.abortAnimation();
                    return false;
                }
            }
            return false;
        }
        return zOnInterceptTouchEvent;
    }

    @Override // android.widget.FrameLayout, android.view.ViewGroup, android.view.View
    public final void onLayout(boolean z4, int i10, int i11, int i12, int i13) {
        View view = this.k;
        if (view != null) {
            int measuredWidthAndState = view.getMeasuredWidthAndState();
            int measuredHeightAndState = this.k.getMeasuredHeightAndState();
            FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) this.k.getLayoutParams();
            int paddingLeft = getPaddingLeft();
            int paddingTop = getPaddingTop() + layoutParams.topMargin;
            this.k.layout(paddingLeft, paddingTop, measuredWidthAndState + paddingLeft, measuredHeightAndState + paddingTop);
        }
        d dVar = this.l;
        if (dVar != null) {
            View view2 = dVar.b;
            int measuredWidthAndState2 = view2.getMeasuredWidthAndState();
            int measuredHeightAndState2 = view2.getMeasuredHeightAndState();
            int paddingTop2 = getPaddingTop() + ((FrameLayout.LayoutParams) view2.getLayoutParams()).topMargin;
            view2.layout(-measuredWidthAndState2, paddingTop2, 0, measuredHeightAndState2 + paddingTop2);
        }
        h hVar = this.m;
        if (hVar != null) {
            View view3 = hVar.b;
            int measuredWidthAndState3 = view3.getMeasuredWidthAndState();
            int measuredHeightAndState3 = view3.getMeasuredHeightAndState();
            int paddingTop3 = getPaddingTop() + ((FrameLayout.LayoutParams) view3.getLayoutParams()).topMargin;
            int measuredWidthAndState4 = getMeasuredWidthAndState();
            view3.layout(measuredWidthAndState4, paddingTop3, measuredWidthAndState3 + measuredWidthAndState4, measuredHeightAndState3 + paddingTop3);
        }
    }

    /* JADX WARN: Code restructure failed: missing block: B:78:0x01ce, code lost:
    
        if (r4 != 0) goto L79;
     */
    @Override // android.view.View
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public final boolean onTouchEvent(MotionEvent motionEvent) {
        if (!this.q) {
            return super.onTouchEvent(motionEvent);
        }
        if (this.s == null) {
            this.s = VelocityTracker.obtain();
        }
        this.s.addMovement(motionEvent);
        int action = motionEvent.getAction();
        if (action != 0) {
            int i10 = this.f;
            if (action == 1) {
                int x2 = (int) (this.i - motionEvent.getX());
                int y3 = (int) (this.j - motionEvent.getY());
                this.p = false;
                this.s.computeCurrentVelocity(1000, this.u);
                int xVelocity = (int) this.s.getXVelocity();
                int iAbs = Math.abs(xVelocity);
                if (iAbs <= this.t) {
                    b(x2, y3);
                } else if (this.n != null) {
                    int x7 = (int) (motionEvent.getX() - getScrollX());
                    int width = this.n.b.getWidth();
                    int i11 = width / 2;
                    float f3 = i11;
                    int iMin = Math.min(iAbs > 0 ? Math.round(Math.abs(((((float) Math.sin((float) ((Math.min(1.0f, (Math.abs(x7) * 1.0f) / width) - 0.5f) * 0.4712389167638204d))) * f3) + f3) / iAbs) * 1000.0f) * 4 : (int) (((Math.abs(x7) / width) + 1.0f) * 100.0f), this.e);
                    c cVar = this.n;
                    if (cVar instanceof h) {
                        if (xVelocity < 0) {
                            d(iMin);
                        } else if (cVar != null) {
                            cVar.a(this.r, getScrollX(), iMin);
                            invalidate();
                        }
                    } else if (xVelocity > 0) {
                        d(iMin);
                    } else if (cVar != null) {
                        cVar.a(this.r, getScrollX(), iMin);
                        invalidate();
                    }
                    ViewCompat.postInvalidateOnAnimation(this);
                }
                this.s.clear();
                this.s.recycle();
                this.s = null;
                float f7 = i10;
                if (Math.abs(this.i - motionEvent.getX()) <= f7 && Math.abs(this.j - motionEvent.getY()) <= f7) {
                    d dVar = this.l;
                    if (dVar != null) {
                        int scrollX = getScrollX();
                        int i12 = (-dVar.b.getWidth()) * dVar.a;
                        if (scrollX <= i12 && i12 != 0) {
                            // smali SwipeMenuLayout.smali:2393-2401：条件不成立落到 :goto_1d0，先 setAction(3) 再 super
                            motionEvent.setAction(3);
                            super.onTouchEvent(motionEvent);
                            return true;
                        }
                    }
                    h hVar = this.m;
                    if (hVar != null) {
                        int scrollX2 = getScrollX();
                        int i13 = (-hVar.b.getWidth()) * hVar.a;
                        if (scrollX2 < i13 || i13 == 0) {
                            // smali 2443-2447：:cond_1e5 只调 super，不 setAction(3)
                            return super.onTouchEvent(motionEvent);
                        }
                    } else {
                        // smali 2409：右侧菜单为空同样走 :cond_1e5
                        return super.onTouchEvent(motionEvent);
                    }
                }
                motionEvent.setAction(3);
                super.onTouchEvent(motionEvent);
                return true;
            }
            if (action == 2) {
                int x10 = (int) (this.g - motionEvent.getX());
                int y4 = (int) (this.h - motionEvent.getY());
                if (!this.p && Math.abs(x10) > i10 && Math.abs(x10) > Math.abs(y4)) {
                    this.p = true;
                }
                if (this.p) {
                    if (this.n == null || this.o) {
                        if (x10 < 0) {
                            d dVar2 = this.l;
                            if (dVar2 != null) {
                                this.n = dVar2;
                            } else {
                                this.n = this.m;
                            }
                        } else {
                            h hVar2 = this.m;
                            if (hVar2 != null) {
                                this.n = hVar2;
                            } else {
                                this.n = this.l;
                            }
                        }
                    }
                    scrollBy(x10, 0);
                    this.g = (int) motionEvent.getX();
                    this.h = (int) motionEvent.getY();
                    this.o = false;
                }
            } else if (action == 3) {
                this.p = false;
                OverScroller overScroller = this.r;
                if (overScroller.isFinished()) {
                    b((int) (this.i - motionEvent.getX()), (int) (this.j - motionEvent.getY()));
                } else {
                    overScroller.abortAnimation();
                }
            }
        } else {
            this.g = (int) motionEvent.getX();
            this.h = (int) motionEvent.getY();
        }
        return super.onTouchEvent(motionEvent);
    }

    @Override // android.view.View
    public final void scrollTo(int i10, int i11) {
        c cVar = this.n;
        if (cVar == null) {
            super.scrollTo(i10, i11);
            return;
        }
        SwipeScrollResult cVarC = cVar.c(i10, i11);
        this.o = cVarC.open;
        if (cVarC.x != getScrollX()) {
            super.scrollTo(cVarC.x, cVarC.y);
        }
    }

    public void setOpenPercent(float f3) {
        this.d = f3;
    }

    public void setScrollerDuration(int i10) {
        this.e = i10;
    }

    public void setSwipeEnable(boolean z4) {
        this.q = z4;
    }

    public SwipeMenuLayout(Context context, AttributeSet attributeSet, int i10) {
        super(context, attributeSet, i10);
        this.d = 0.5f;
        this.e = 200;
        this.q = true;
        setClickable(true);
        TypedArray typedArrayObtainStyledAttributes = context.obtainStyledAttributes(attributeSet, R.styleable.SwipeMenuLayout);
        this.a = typedArrayObtainStyledAttributes.getResourceId(R.styleable.SwipeMenuLayout_leftViewId, 0);
        this.b = typedArrayObtainStyledAttributes.getResourceId(R.styleable.SwipeMenuLayout_contentViewId, 0);
        this.c = typedArrayObtainStyledAttributes.getResourceId(R.styleable.SwipeMenuLayout_rightViewId, 0);
        typedArrayObtainStyledAttributes.recycle();
        ViewConfiguration viewConfiguration = ViewConfiguration.get(getContext());
        this.f = viewConfiguration.getScaledTouchSlop();
        this.t = viewConfiguration.getScaledMinimumFlingVelocity();
        this.u = viewConfiguration.getScaledMaximumFlingVelocity();
        this.r = new OverScroller(getContext());
    }
}
