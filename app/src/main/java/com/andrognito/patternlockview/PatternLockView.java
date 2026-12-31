package com.andrognito.patternlockview;

import dev.shoreninth.rine.R;
import com.andrognito.patternlockview.listener.PatternLockViewListener;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Parcel;
import android.os.Parcelable;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.AnimationUtils;
import android.view.animation.Interpolator;
import androidx.annotation.ColorInt;
import androidx.annotation.Dimension;
import androidx.core.content.ContextCompat;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import android.graphics.Canvas;

/* loaded from: classes.dex */
public class PatternLockView extends View {
    public static int H;
    public float A;
    public float B;
    public final Path C;
    public final Rect D;
    public final Rect E;
    public Interpolator F;
    public Interpolator G;

    /* renamed from: a, reason: collision with root package name */
    public f[][] a;

    /* renamed from: b, reason: collision with root package name */
    public int b;
    public long c;
    public final float d;

    /* renamed from: e, reason: collision with root package name */
    public boolean e;

    /* renamed from: f, reason: collision with root package name */
    public int f;
    public int g;

    /* renamed from: h, reason: collision with root package name */
    public int h;

    /* renamed from: i, reason: collision with root package name */
    public int i;

    /* renamed from: j, reason: collision with root package name */
    public int j;

    /* renamed from: k, reason: collision with root package name */
    public int k;

    /* renamed from: l, reason: collision with root package name */
    public int l;

    /* renamed from: m, reason: collision with root package name */
    public int m;

    /* renamed from: n, reason: collision with root package name */
    public int n;

    /* renamed from: o, reason: collision with root package name */
    public Paint o;

    /* renamed from: p, reason: collision with root package name */
    public Paint p;

    /* renamed from: q, reason: collision with root package name */
    public final List<PatternLockViewListener> q;

    /* renamed from: r, reason: collision with root package name */
    public ArrayList r;

    /* renamed from: s, reason: collision with root package name */
    public boolean[][] s;

    /* renamed from: t, reason: collision with root package name */
    public float t;

    /* renamed from: u, reason: collision with root package name */
    public float u;
    public int v;

    /* renamed from: w, reason: collision with root package name */
    public boolean w;

    /* renamed from: x, reason: collision with root package name */
    public boolean x;

    /* renamed from: y, reason: collision with root package name */
    public boolean y;

    /* renamed from: z, reason: collision with root package name */
    public boolean z;

    public static class Dot implements Parcelable {
        public static final Parcelable.Creator<Dot> CREATOR;
        public static final Dot[][] c;

        /* renamed from: a, reason: collision with root package name */
        public int f435a;

        /* renamed from: b, reason: collision with root package name */
        public int f436b;

        static {
            int i10 = PatternLockView.H;
            c = (Dot[][]) Array.newInstance((Class<?>) Dot.class, i10, i10);
            for (int i11 = 0; i11 < PatternLockView.H; i11++) {
                for (int i12 = 0; i12 < PatternLockView.H; i12++) {
                    Dot[] dotArr = c[i11];
                    Dot dot = new Dot();
                    k(i11, i12);
                    dot.f435a = i11;
                    dot.f436b = i12;
                    dotArr[i12] = dot;
                }
            }
            CREATOR = new e();
        }

        public static void k(int i10, int i11) {
            if (i10 >= 0) {
                int i12 = PatternLockView.H;
                if (i10 <= i12 - 1) {
                    if (i11 < 0 || i11 > i12 - 1) {
                        StringBuilder sb = new StringBuilder("mColumn must be in range 0-");
                        sb.append(PatternLockView.H - 1);
                        throw new IllegalArgumentException(sb.toString());
                    }
                    return;
                }
            }
            StringBuilder sb2 = new StringBuilder("mRow must be in range 0-");
            sb2.append(PatternLockView.H - 1);
            throw new IllegalArgumentException(sb2.toString());
        }

        public static synchronized Dot l(int i10, int i11) {
            k(i10, i11);
            return c[i10][i11];
        }

        @Override // android.os.Parcelable
        public final int describeContents() {
            return 0;
        }

        public final boolean equals(Object obj) {
            if (!(obj instanceof Dot)) {
                return super.equals(obj);
            }
            Dot dot = (Dot) obj;
            return this.f436b == dot.f436b && this.f435a == dot.f435a;
        }

        public final int hashCode() {
            return (this.f435a * 31) + this.f436b;
        }

        public final String toString() {
            StringBuilder sb = new StringBuilder("(Row = ");
            sb.append(this.f435a);
            sb.append(", Col = ");
            return sb.append(this.f436b).append(")").toString();
        }

        @Override // android.os.Parcelable
        public final void writeToParcel(Parcel parcel, int i10) {
            parcel.writeInt(this.f436b);
            parcel.writeInt(this.f435a);
        }
    }

    public PatternLockView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.d = 0.6f;
        this.t = -1.0f;
        this.u = -1.0f;
        this.v = 0;
        this.w = true;
        this.x = false;
        this.y = true;
        this.z = false;
        this.C = new Path();
        this.D = new Rect();
        this.E = new Rect();
        TypedArray typedArrayObtainStyledAttributes = context.obtainStyledAttributes(attributeSet, R.styleable.PatternLockView);
        try {
            H = typedArrayObtainStyledAttributes.getInt(R.styleable.PatternLockView_dotCount, 3);
            this.e = typedArrayObtainStyledAttributes.getBoolean(R.styleable.PatternLockView_aspectRatioEnabled, false);
            this.f = typedArrayObtainStyledAttributes.getInt(R.styleable.PatternLockView_aspectRatio, 0);
            this.j = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.PatternLockView_pathWidth, getContext().getResources().getDimension(R.dimen.pattern_lock_path_width));
            this.g = typedArrayObtainStyledAttributes.getColor(R.styleable.PatternLockView_normalStateColor, ContextCompat.getColor(getContext(), R.color.white));
            this.i = typedArrayObtainStyledAttributes.getColor(R.styleable.PatternLockView_correctStateColor, ContextCompat.getColor(getContext(), R.color.white));
            this.h = typedArrayObtainStyledAttributes.getColor(R.styleable.PatternLockView_wrongStateColor, ContextCompat.getColor(getContext(), R.color.pomegranate));
            this.k = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.PatternLockView_dotNormalSize, getContext().getResources().getDimension(R.dimen.pattern_lock_dot_size));
            this.l = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.PatternLockView_dotSelectedSize, getContext().getResources().getDimension(R.dimen.pattern_lock_dot_selected_size));
            this.m = typedArrayObtainStyledAttributes.getInt(R.styleable.PatternLockView_dotAnimationDuration, 190);
            this.n = typedArrayObtainStyledAttributes.getInt(R.styleable.PatternLockView_pathEndAnimationDuration, 100);
            typedArrayObtainStyledAttributes.recycle();
            int i10 = H;
            this.b = i10 * i10;
            this.r = new ArrayList(this.b);
            int i11 = H;
            this.s = (boolean[][]) Array.newInstance((Class<?>) Boolean.TYPE, i11, i11);
            int i12 = H;
            this.a = (f[][]) Array.newInstance((Class<?>) f.class, i12, i12);
            for (int i13 = 0; i13 < H; i13++) {
                for (int i14 = 0; i14 < H; i14++) {
                    f[][] fVarArr = this.a;
                    fVarArr[i13][i14] = new f();
                    fVarArr[i13][i14].a = this.k;
                }
            }
            this.q = new ArrayList<PatternLockViewListener>();
            g();
        } catch (Throwable th) {
            typedArrayObtainStyledAttributes.recycle();
            throw th;
        }
    }

    public final void a(Dot dot) {
        PatternLockView patternLockView;
        boolean[] zArr = this.s[dot.f435a];
        int i10 = dot.f436b;
        zArr[i10] = true;
        this.r.add(dot);
        if (this.x) {
            patternLockView = this;
        } else {
            f[][] fVarArr = this.a;
            int i11 = dot.f435a;
            f fVar = fVarArr[i11][i10];
            j(this.k, this.l, this.m, this.G, fVar, new a(this, fVar));
            float f3 = this.t;
            float f7 = this.u;
            float fD = d(i10);
            float fE = e(i11);
            ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(0.0f, 1.0f);
            patternLockView = this;
            valueAnimatorOfFloat.addUpdateListener(new b(this, fVar, f3, fD, f7, fE));
            valueAnimatorOfFloat.addListener(new c(0, fVar));
            valueAnimatorOfFloat.setInterpolator(patternLockView.F);
            valueAnimatorOfFloat.setDuration(patternLockView.n);
            valueAnimatorOfFloat.start();
            fVar.d = valueAnimatorOfFloat;
        }
        announceForAccessibility(getContext().getString(R.string.message_pattern_dot_added));
        Iterator it = patternLockView.q.iterator();
        while (it.hasNext()) {
            it.next();
        }
    }

    public final void b() {
        for (int i10 = 0; i10 < H; i10++) {
            for (int i11 = 0; i11 < H; i11++) {
                this.s[i10][i11] = false;
            }
        }
    }

    /* JADX WARN: Removed duplicated region for block: B:14:0x002c  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public final Dot c(float f3, float f7) {
        Dot dotL = null;
        float f10 = this.B;
        float f11 = this.d;
        float f12 = f10 * f11;
        float fB = ((f10 - f12) / 2.0f) + getPaddingTop();
        int i10 = 0;
        int i11 = 0;
        while (true) {
            if (i11 >= H) {
                i11 = -1;
                break;
            }
            float f13 = (i11 * f10) + fB;
            if (f7 >= f13 && f7 <= f13 + f12) {
                break;
            }
            i11++;
        }
        Dot dotL2 = null;
        if (i11 < 0) {
            dotL = null;
        } else {
            float f14 = this.A;
            float f15 = f11 * f14;
            float fB2 = ((f14 - f15) / 2.0f) + getPaddingLeft();
            while (true) {
                if (i10 >= H) {
                    i10 = -1;
                    break;
                }
                float f16 = (i10 * f14) + fB2;
                if (f3 >= f16 && f3 <= f16 + f15) {
                    break;
                }
                i10++;
            }
            if (i10 >= 0 && !this.s[i11][i10]) {
                dotL = Dot.l(i11, i10);
            }
        }
        if (dotL == null) {
            return null;
        }
        ArrayList arrayList = this.r;
        if (!arrayList.isEmpty()) {
            Dot dot = (Dot) arrayList.get(arrayList.size() - 1);
            int i12 = dot.f435a;
            int i13 = dotL.f435a - i12;
            int i14 = dotL.f436b;
            int i15 = dot.f436b;
            int i16 = i14 - i15;
            if (Math.abs(i13) == 2 && Math.abs(i16) != 1) {
                i12 = (i13 > 0 ? 1 : -1) + dot.f435a;
            }
            if (Math.abs(i16) == 2 && Math.abs(i13) != 1) {
                i15 += i16 > 0 ? 1 : -1;
            }
            dotL2 = Dot.l(i12, i15);
        }
        if (dotL2 != null && !this.s[dotL2.f435a][dotL2.f436b]) {
            a(dotL2);
        }
        a(dotL);
        if (this.y) {
            performHapticFeedback(1, 3);
        }
        return dotL;
    }

    public final float d(int i10) {
        float paddingLeft = getPaddingLeft();
        float f3 = this.A;
        return (f3 / 2.0f) + (i10 * f3) + paddingLeft;
    }

    public final float e(int i10) {
        float paddingTop = getPaddingTop();
        float f3 = this.B;
        return (f3 / 2.0f) + (i10 * f3) + paddingTop;
    }

    public final int f(boolean z4) {
        if (!z4 || this.x || this.z) {
            return this.g;
        }
        int i10 = this.v;
        if (i10 == 2) {
            return this.h;
        }
        if (i10 == 0 || i10 == 1) {
            return this.i;
        }
        throw new IllegalStateException("Unknown view mode " + this.v);
    }

    public final void g() {
        setClickable(true);
        Paint paint = new Paint();
        this.p = paint;
        paint.setAntiAlias(true);
        this.p.setDither(true);
        this.p.setColor(this.g);
        this.p.setStyle(Paint.Style.STROKE);
        this.p.setStrokeJoin(Paint.Join.ROUND);
        this.p.setStrokeCap(Paint.Cap.ROUND);
        this.p.setStrokeWidth(this.j);
        Paint paint2 = new Paint();
        this.o = paint2;
        paint2.setAntiAlias(true);
        this.o.setDither(true);
        if (isInEditMode()) {
            return;
        }
        this.F = AnimationUtils.loadInterpolator(getContext(), android.R.interpolator.fast_out_slow_in);
        this.G = AnimationUtils.loadInterpolator(getContext(), android.R.interpolator.linear_out_slow_in);
    }

    public int getAspectRatio() {
        return this.f;
    }

    public int getCorrectStateColor() {
        return this.i;
    }

    public int getDotAnimationDuration() {
        return this.m;
    }

    public int getDotCount() {
        return H;
    }

    public int getDotNormalSize() {
        return this.k;
    }

    public int getDotSelectedSize() {
        return this.l;
    }

    public int getNormalStateColor() {
        return this.g;
    }

    public int getPathEndAnimationDuration() {
        return this.n;
    }

    public int getPathWidth() {
        return this.j;
    }

    public List<Dot> getPattern() {
        return (List) this.r.clone();
    }

    public int getPatternSize() {
        return this.b;
    }

    public int getPatternViewMode() {
        return this.v;
    }

    public int getWrongStateColor() {
        return this.h;
    }

    /**
     * 把解锁图案序列化为字符串（原库同名 API）。
     */
    public static String patternToString(List<Dot> pattern) {
        if (pattern == null) {
            return "";
        }
        StringBuilder stringBuilder = new StringBuilder();
        for (Dot dot : pattern) {
            stringBuilder.append(dot.f436b).append(dot.f435a);
        }
        return stringBuilder.toString();
    }

    public void addPatternLockListener(PatternLockViewListener listener) {
        this.q.add(listener);
    }

    public void removePatternLockListener(PatternLockViewListener listener) {
        this.q.remove(listener);
    }

    public void clearPatternLockListeners() {
        this.q.clear();
    }

    private void notifyPatternStarted() {
        for (PatternLockViewListener listener : this.q) {
            listener.onStarted();
        }
    }

    private void notifyPatternCleared() {
        for (PatternLockViewListener listener : this.q) {
            listener.onCleared();
        }
    }

    private void notifyPatternComplete(List<Dot> pattern) {
        for (PatternLockViewListener listener : this.q) {
            listener.onComplete(pattern);
        }
    }

    public final void h() {
        announceForAccessibility(getContext().getString(R.string.message_pattern_started));
        notifyPatternStarted();
    }

    public final void i() {
        this.r.clear();
        b();
        this.v = 0;
        invalidate();
    }

    public final void j(float f3, float f7, long j3, Interpolator interpolator, f fVar, a aVar) {
        ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(f3, f7);
        valueAnimatorOfFloat.addUpdateListener(new d(this, fVar));
        if (aVar != null) {
            valueAnimatorOfFloat.addListener(new c(1, aVar));
        }
        valueAnimatorOfFloat.setInterpolator(interpolator);
        valueAnimatorOfFloat.setDuration(j3);
        valueAnimatorOfFloat.start();
    }

    /* JADX WARN: Removed duplicated region for block: B:33:0x0110  */
    @Override // android.view.View
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public final void onDraw(Canvas canvas) {
        ArrayList arrayList = this.r;
        int size = arrayList.size();
        boolean[][] zArr = this.s;
        if (this.v == 1) {
            int iR8 = ((int) (SystemClock.elapsedRealtime() - this.c)) % ((size + 1) * 700);
            int iElapsedRealtime = iR8 / 700;
            b();
            for (int i10 = 0; i10 < iElapsedRealtime; i10++) {
                Dot dot = (Dot) arrayList.get(i10);
                zArr[dot.f435a][dot.f436b] = true;
            }
            if (iElapsedRealtime > 0 && iElapsedRealtime < size) {
                float f3 = (iR8 % 700) / 700.0f;
                Dot dot2 = (Dot) arrayList.get(iElapsedRealtime - 1);
                float fD = d(dot2.f436b);
                float fE = e(dot2.f435a);
                Dot dot3 = (Dot) arrayList.get(iElapsedRealtime);
                float fD2 = (d(dot3.f436b) - fD) * f3;
                float fE2 = (e(dot3.f435a) - fE) * f3;
                this.t = fD + fD2;
                this.u = fE + fE2;
            }
            invalidate();
        }
        Path path = this.C;
        path.rewind();
        int i11 = 0;
        while (true) {
            int i12 = H;
            float f7 = 1.0f;
            float f10 = 0.0f;
            if (i11 >= i12) {
                break;
            }
            float fE3 = e(i11);
            int i13 = 0;
            while (i13 < H) {
                f fVar = this.a[i11][i13];
                float fD3 = d(i13);
                float f11 = fVar.a * f7;
                this.o.setColor(f(zArr[i11][i13]));
                this.o.setAlpha((int) 255.0f);
                canvas.drawCircle((int) fD3, ((int) fE3) + f10, f11 / 2.0f, this.o);
                i13++;
                f7 = 1.0f;
                f10 = 0.0f;
            }
            i11++;
        }
        if (this.x) {
            return;
        }
        this.p.setColor(f(true));
        int i14 = 0;
        float f12 = 0.0f;
        float f13 = 0.0f;
        boolean z4 = false;
        while (i14 < size) {
            Dot dot4 = (Dot) arrayList.get(i14);
            boolean[] zArr2 = zArr[dot4.f435a];
            int i15 = dot4.f436b;
            if (!zArr2[i15]) {
                break;
            }
            float fD4 = d(i15);
            int i16 = dot4.f435a;
            float fE4 = e(i16);
            if (i14 != 0) {
                f fVar2 = this.a[i16][i15];
                path.rewind();
                path.moveTo(f12, f13);
                float f14 = fVar2.b;
                if (f14 != Float.MIN_VALUE) {
                    float f15 = fVar2.c;
                    if (f15 != Float.MIN_VALUE) {
                        path.lineTo(f14, f15);
                    } else {
                        path.lineTo(fD4, fE4);
                    }
                    canvas.drawPath(path, this.p);
                }
            }
            i14++;
            z4 = true;
            f12 = fD4;
            f13 = fE4;
        }
        if ((this.z || this.v == 1) && z4) {
            path.rewind();
            path.moveTo(f12, f13);
            path.lineTo(this.t, this.u);
            Paint paint = this.p;
            float f16 = this.t - f12;
            float f17 = this.u - f13;
            paint.setAlpha((int) (Math.min(1.0f, Math.max(0.0f, ((((float) Math.sqrt((f17 * f17) + (f16 * f16))) / this.A) - 0.3f) * 4.0f)) * 255.0f));
            canvas.drawPath(path, this.p);
        }
    }

    @Override // android.view.View
    public final boolean onHoverEvent(MotionEvent motionEvent) {
        if (((AccessibilityManager) getContext().getSystemService("accessibility")).isTouchExplorationEnabled()) {
            int action = motionEvent.getAction();
            if (action == 7) {
                motionEvent.setAction(2);
            } else if (action == 9) {
                motionEvent.setAction(0);
            } else if (action == 10) {
                motionEvent.setAction(1);
            }
            onTouchEvent(motionEvent);
            motionEvent.setAction(action);
        }
        return super.onHoverEvent(motionEvent);
    }

    @Override // android.view.View
    public final void onMeasure(int i10, int i11) {
        super.onMeasure(i10, i11);
        if (this.e) {
            int suggestedMinimumWidth = getSuggestedMinimumWidth();
            int size = View.MeasureSpec.getSize(i10);
            int mode = View.MeasureSpec.getMode(i10);
            if (mode == Integer.MIN_VALUE) {
                suggestedMinimumWidth = Math.max(size, suggestedMinimumWidth);
            } else if (mode != 0) {
                suggestedMinimumWidth = size;
            }
            int suggestedMinimumHeight = getSuggestedMinimumHeight();
            int size2 = View.MeasureSpec.getSize(i11);
            int mode2 = View.MeasureSpec.getMode(i11);
            if (mode2 == Integer.MIN_VALUE) {
                suggestedMinimumHeight = Math.max(size2, suggestedMinimumHeight);
            } else if (mode2 != 0) {
                suggestedMinimumHeight = size2;
            }
            int i12 = this.f;
            if (i12 == 0) {
                suggestedMinimumWidth = Math.min(suggestedMinimumWidth, suggestedMinimumHeight);
                suggestedMinimumHeight = suggestedMinimumWidth;
            } else if (i12 == 1) {
                suggestedMinimumHeight = Math.min(suggestedMinimumWidth, suggestedMinimumHeight);
            } else {
                if (i12 != 2) {
                    throw new IllegalStateException("Unknown aspect ratio");
                }
                suggestedMinimumWidth = Math.min(suggestedMinimumWidth, suggestedMinimumHeight);
            }
            setMeasuredDimension(suggestedMinimumWidth, suggestedMinimumHeight);
        }
    }

    @Override // android.view.View
    public final void onRestoreInstanceState(Parcelable parcelable) {
        SavedState savedState = (SavedState) parcelable;
        super.onRestoreInstanceState(savedState.getSuperState());
        ArrayList arrayList = new ArrayList();
        int i10 = 0;
        while (true) {
            String str = savedState.f437a;
            if (i10 >= str.length()) {
                break;
            }
            int numericValue = Character.getNumericValue(str.charAt(i10));
            arrayList.add(Dot.l(numericValue / getDotCount(), numericValue % getDotCount()));
            i10++;
        }
        this.r.clear();
        this.r.addAll(arrayList);
        b();
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            Dot dot = (Dot) it.next();
            this.s[dot.f435a][dot.f436b] = true;
        }
        setViewMode(0);
        this.v = savedState.f438b;
        this.w = savedState.c;
        this.x = savedState.d;
        this.y = savedState.f439e;
    }

    @Override // android.view.View
    public final Parcelable onSaveInstanceState() {
        return new SavedState(super.onSaveInstanceState(), patternToString(this.r), this.v, this.w, this.x, this.y);
    }

    @Override // android.view.View
    public final void onSizeChanged(int i10, int i11, int i12, int i13) {
        this.A = ((i10 - getPaddingLeft()) - getPaddingRight()) / H;
        this.B = ((i11 - getPaddingTop()) - getPaddingBottom()) / H;
    }

    /* JADX WARN: Type inference failed for: r3v0 */
    /* JADX WARN: Type inference failed for: r3v19, types: [boolean, int] */
    /* JADX WARN: Type inference failed for: r3v20 */
    @Override // android.view.View
    public final boolean onTouchEvent(MotionEvent motionEvent) {
        boolean z4;
        List<PatternLockViewListener> listeners = this.q;
        int r32 = 1;
        int i10 = 0;
        if (this.w && isEnabled()) {
            int action = motionEvent.getAction();
            if (action == 0) {
                i();
                float x2 = motionEvent.getX();
                float y3 = motionEvent.getY();
                Dot dotC = c(x2, y3);
                if (dotC != null) {
                    this.z = true;
                    this.v = 0;
                    h();
                } else {
                    this.z = false;
                    announceForAccessibility(getContext().getString(R.string.message_pattern_cleared));
                    notifyPatternCleared();
                }
                if (dotC != null) {
                    float fD = d(dotC.f436b);
                    float fE = e(dotC.f435a);
                    float f3 = this.A / 2.0f;
                    float f7 = this.B / 2.0f;
                    invalidate((int) (fD - f3), (int) (fE - f7), (int) (fD + f3), (int) (fE + f7));
                }
                this.t = x2;
                this.u = y3;
                return true;
            }
            if (action == 1) {
                int i11 = 1;
                if (!this.r.isEmpty()) {
                    this.z = false;
                    for (int i12 = 0; i12 < H; i12++) {
                        for (int i13 = 0; i13 < H; i13++) {
                            f fVar = this.a[i12][i13];
                            ValueAnimator valueAnimator = fVar.d;
                            if (valueAnimator != null) {
                                valueAnimator.cancel();
                                fVar.b = Float.MIN_VALUE;
                                fVar.c = Float.MIN_VALUE;
                            }
                        }
                    }
                    announceForAccessibility(getContext().getString(R.string.message_pattern_detected));
                    notifyPatternComplete(new ArrayList<Dot>(this.r));
                    invalidate();
                }
                return true;
            }
            if (action == 2) {
                float f10 = this.j;
                int historySize = motionEvent.getHistorySize();
                Rect rect = this.E;
                rect.setEmpty();
                boolean z7 = false;
                while (i10 < historySize + 1) {
                    float historicalX = i10 < historySize ? motionEvent.getHistoricalX(i10) : motionEvent.getX();
                    float historicalY = i10 < historySize ? motionEvent.getHistoricalY(i10) : motionEvent.getY();
                    Dot dotC2 = c(historicalX, historicalY);
                    int size2 = this.r.size();
                    if (dotC2 != null && size2 == r32) {
                        this.z = r32 != 0;
                        h();
                    }
                    float fAbs = Math.abs(historicalX - this.t);
                    float fAbs2 = Math.abs(historicalY - this.u);
                    if (fAbs > 0.0f || fAbs2 > 0.0f) {
                        z7 = r32 != 0;
                    }
                    if (!this.z || size2 <= 0) {
                        z4 = r32 != 0;
                    } else {
                        Dot dot = (Dot) this.r.get(size2 - r32);
                        float fD2 = d(dot.f436b);
                        float fE2 = e(dot.f435a);
                        float fMin = Math.min(fD2, historicalX) - f10;
                        float fMax = Math.max(fD2, historicalX) + f10;
                        float fMin2 = Math.min(fE2, historicalY) - f10;
                        float fMax2 = Math.max(fE2, historicalY) + f10;
                        if (dotC2 != null) {
                            float f11 = this.A * 0.5f;
                            float f12 = this.B * 0.5f;
                            float fD3 = d(dotC2.f436b);
                            float fE3 = e(dotC2.f435a);
                            z4 = r32 != 0;
                            fMin = Math.min(fD3 - f11, fMin);
                            fMax = Math.max(fD3 + f11, fMax);
                            fMin2 = Math.min(fE3 - f12, fMin2);
                            fMax2 = Math.max(fE3 + f12, fMax2);
                        } else {
                            z4 = r32 != 0;
                        }
                        rect.union(Math.round(fMin), Math.round(fMin2), Math.round(fMax), Math.round(fMax2));
                    }
                    i10++;
                    r32 = z4 ? 1 : 0;
                }
                boolean z10 = r32 != 0;
                this.t = motionEvent.getX();
                this.u = motionEvent.getY();
                if (!z7) {
                    return z10;
                }
                Rect rect2 = this.D;
                rect2.union(rect);
                invalidate(rect2);
                rect2.set(rect);
                return z10;
            }
            if (action == 3) {
                this.z = false;
                i();
                announceForAccessibility(getContext().getString(R.string.message_pattern_cleared));
                notifyPatternCleared();
                return true;
            }
        }
        return false;
    }

    public void setAspectRatio(int i10) {
        this.f = i10;
        requestLayout();
    }

    public void setAspectRatioEnabled(boolean z4) {
        this.e = z4;
        requestLayout();
    }

    public void setCorrectStateColor(@ColorInt int i10) {
        this.i = i10;
    }

    public void setDotAnimationDuration(int i10) {
        this.m = i10;
        invalidate();
    }

    public void setDotCount(int i10) {
        H = i10;
        this.b = i10 * i10;
        this.r = new ArrayList(this.b);
        int i11 = H;
        this.s = (boolean[][]) Array.newInstance((Class<?>) Boolean.TYPE, i11, i11);
        int i12 = H;
        this.a = (f[][]) Array.newInstance((Class<?>) f.class, i12, i12);
        for (int i13 = 0; i13 < H; i13++) {
            for (int i14 = 0; i14 < H; i14++) {
                f[][] fVarArr = this.a;
                fVarArr[i13][i14] = new f();
                fVarArr[i13][i14].a = this.k;
            }
        }
        requestLayout();
        invalidate();
    }

    public void setDotNormalSize(@Dimension int i10) {
        this.k = i10;
        for (int i11 = 0; i11 < H; i11++) {
            for (int i12 = 0; i12 < H; i12++) {
                f[][] fVarArr = this.a;
                fVarArr[i11][i12] = new f();
                fVarArr[i11][i12].a = this.k;
            }
        }
        invalidate();
    }

    public void setDotSelectedSize(@Dimension int i10) {
        this.l = i10;
    }

    public void setEnableHapticFeedback(boolean z4) {
        this.y = z4;
    }

    public void setInStealthMode(boolean z4) {
        this.x = z4;
    }

    public void setInputEnabled(boolean z4) {
        this.w = z4;
    }

    public void setNormalStateColor(@ColorInt int i10) {
        this.g = i10;
    }

    public void setPathEndAnimationDuration(int i10) {
        this.n = i10;
    }

    public void setPathWidth(@Dimension int i10) {
        this.j = i10;
        g();
        invalidate();
    }

    public void setTactileFeedbackEnabled(boolean z4) {
        this.y = z4;
    }

    public void setViewMode(int i10) {
        this.v = i10;
        if (i10 == 1) {
            if (this.r.size() == 0) {
                throw new IllegalStateException("you must have a pattern to animate if you want to set the display mode to animate");
            }
            this.c = SystemClock.elapsedRealtime();
            Dot dot = (Dot) this.r.get(0);
            this.t = d(dot.f436b);
            this.u = e(dot.f435a);
            b();
        }
        invalidate();
    }

    public void setWrongStateColor(@ColorInt int i10) {
        this.h = i10;
    }

    public static class SavedState extends View.BaseSavedState {
        public static final Parcelable.Creator<SavedState> CREATOR = new g();

        /* renamed from: a, reason: collision with root package name */
        public final String f437a;

        /* renamed from: b, reason: collision with root package name */
        public final int f438b;
        public final boolean c;
        public final boolean d;

        /* renamed from: e, reason: collision with root package name */
        public final boolean f439e;

        public SavedState(Parcelable parcelable, String str, int i10, boolean z4, boolean z7, boolean z10) {
            super(parcelable);
            this.f437a = str;
            this.f438b = i10;
            this.c = z4;
            this.d = z7;
            this.f439e = z10;
        }

        @Override // android.view.View.BaseSavedState, android.view.AbsSavedState, android.os.Parcelable
        public final void writeToParcel(Parcel parcel, int i10) {
            super.writeToParcel(parcel, i10);
            parcel.writeString(this.f437a);
            parcel.writeInt(this.f438b);
            parcel.writeValue(Boolean.valueOf(this.c));
            parcel.writeValue(Boolean.valueOf(this.d));
            parcel.writeValue(Boolean.valueOf(this.f439e));
        }

        public SavedState(Parcel parcel) {
            super(parcel);
            this.f437a = parcel.readString();
            this.f438b = parcel.readInt();
            this.c = ((Boolean) parcel.readValue(null)).booleanValue();
            this.d = ((Boolean) parcel.readValue(null)).booleanValue();
            this.f439e = ((Boolean) parcel.readValue(null)).booleanValue();
        }
    }
}
