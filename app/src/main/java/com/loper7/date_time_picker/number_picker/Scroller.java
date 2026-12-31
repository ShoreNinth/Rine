package com.loper7.date_time_picker.number_picker;

import android.content.Context;
import android.view.ViewConfiguration;
import android.view.animation.AnimationUtils;
import android.view.animation.Interpolator;
/* loaded from: classes2.dex */
public class Scroller {
    private static final int DEFAULT_DURATION = 250;
    private static final float END_TENSION = 1.0f;
    private static final int FLING_MODE = 1;
    private static final float INFLEXION = 0.35f;
    private static final int NB_SAMPLES = 100;
    private static final float P1 = 0.175f;
    private static final float P2 = 0.35000002f;
    private static final int SCROLL_MODE = 0;
    private static final float START_TENSION = 0.5f;
    private float mCurrVelocity;
    private int mCurrX;
    private int mCurrY;
    private float mDeceleration;
    private float mDeltaX;
    private float mDeltaY;
    private int mDistance;
    private int mDuration;
    private float mDurationReciprocal;
    private int mFinalX;
    private int mFinalY;
    private boolean mFinished;
    private float mFlingFriction;
    private boolean mFlywheel;
    private final Interpolator mInterpolator;
    private int mMaxX;
    private int mMaxY;
    private int mMinX;
    private int mMinY;
    private int mMode;
    private float mPhysicalCoeff;
    private final float mPpi;
    private long mStartTime;
    private int mStartX;
    private int mStartY;
    private float mVelocity;
    private static float DECELERATION_RATE = (float) (Math.log(0.78d) / Math.log(0.9d));
    private static final float[] SPLINE_POSITION = new float[101];
    private static final float[] SPLINE_TIME = new float[101];

    public static class ViscousFluidInterpolator implements Interpolator {
        private static final float VISCOUS_FLUID_NORMALIZE;
        private static final float VISCOUS_FLUID_OFFSET;
        private static final float VISCOUS_FLUID_SCALE = 8.0f;

        static {
            float fViscousFluid = Scroller.END_TENSION / viscousFluid(Scroller.END_TENSION);
            VISCOUS_FLUID_NORMALIZE = fViscousFluid;
            VISCOUS_FLUID_OFFSET = Scroller.END_TENSION - (fViscousFluid * viscousFluid(Scroller.END_TENSION));
        }

        private static float viscousFluid(float f3) {
            float f7 = f3 * VISCOUS_FLUID_SCALE;
            return f7 < Scroller.END_TENSION ? f7 - (Scroller.END_TENSION - ((float) Math.exp(-f7)))
                    : ((Scroller.END_TENSION - (float) Math.exp(Scroller.END_TENSION - f7)) * 0.63212055f) + 0.36787945f;
        }

        @Override // android.animation.TimeInterpolator
        public float getInterpolation(float f3) {
            float fViscousFluid = VISCOUS_FLUID_NORMALIZE * viscousFluid(f3);
            return fViscousFluid > 0.0f ? fViscousFluid + VISCOUS_FLUID_OFFSET : fViscousFluid;
        }
    }

    static {
        float fB;
        float f3;
        float f7;
        float f10;
        float f11;
        float f12;
        float fB2;
        float f13;
        float f14;
        float f15;
        float f16 = 0.0f;
        int i10 = 0;
        float f17 = 0.0f;
        while (true) {
            float f18 = END_TENSION;
            if (i10 >= 100) {
                float[] fArr = SPLINE_POSITION;
                SPLINE_TIME[100] = 1.0f;
                fArr[100] = 1.0f;
                break;
            }
            float f19 = i10 / 100.0f;
            float f20 = 1.0f;
            while (true) {
                fB = ((f20 - f16) / 2.0f) + f16;
                f3 = f18 - fB;
                f7 = fB * 3.0f * f3;
                f10 = fB * fB * fB;
                float f21 = (((fB * P2) + (f3 * P1)) * f7) + f10;
                f11 = f18;
                f12 = f19;
                if (Math.abs(f21 - f19) < 1.0E-5d) {
                    break;
                }
                if (f21 > f12) {
                    f20 = fB;
                } else {
                    f16 = fB;
                }
                f18 = f11;
                f19 = f12;
            }
            SPLINE_POSITION[i10] = (((f3 * START_TENSION) + fB) * f7) + f10;
            float f22 = f11;
            while (true) {
                fB2 = ((f22 - f17) / 2.0f) + f17;
                f13 = f11 - fB2;
                f14 = fB2 * 3.0f * f13;
                f15 = fB2 * fB2 * fB2;
                float f23 = (((f13 * START_TENSION) + fB2) * f14) + f15;
                if (Math.abs(f23 - f12) < 1.0E-5d) {
                    break;
                } else if (f23 > f12) {
                    f22 = fB2;
                } else {
                    f17 = fB2;
                }
            }
            SPLINE_TIME[i10] = (((fB2 * P2) + (f13 * P1)) * f14) + f15;
            i10++;
        }
    }

    public Scroller(Context context) {
        this(context, null);
    }

    private float computeDeceleration(float f3) {
        return this.mPpi * 386.0878f * f3;
    }

    private double getSplineDeceleration(float f3) {
        return Math.log((Math.abs(f3) * INFLEXION) / (this.mFlingFriction * this.mPhysicalCoeff));
    }

    private double getSplineFlingDistance(float f3) {
        double splineDeceleration = getSplineDeceleration(f3);
        float f7 = DECELERATION_RATE;
        return Math.exp((f7 / (f7 - 1.0d)) * splineDeceleration) * this.mFlingFriction * this.mPhysicalCoeff;
    }

    private int getSplineFlingDuration(float f3) {
        return (int) (Math.exp(getSplineDeceleration(f3) / (DECELERATION_RATE - 1.0d)) * 1000.0d);
    }

    public void abortAnimation() {
        this.mCurrX = this.mFinalX;
        this.mCurrY = this.mFinalY;
        this.mFinished = true;
    }

    public boolean computeScrollOffset() {
        float fB;
        float f3;
        if (this.mFinished) {
            return false;
        }
        int iCurrentAnimationTimeMillis = (int) (AnimationUtils.currentAnimationTimeMillis() - this.mStartTime);
        int i10 = this.mDuration;
        if (iCurrentAnimationTimeMillis < i10) {
            int i11 = this.mMode;
            if (i11 == 0) {
                float interpolation = this.mInterpolator.getInterpolation(iCurrentAnimationTimeMillis * this.mDurationReciprocal);
                this.mCurrX = Math.round(this.mDeltaX * interpolation) + this.mStartX;
                this.mCurrY = Math.round(interpolation * this.mDeltaY) + this.mStartY;
            } else if (i11 == 1) {
                float f7 = iCurrentAnimationTimeMillis / i10;
                int i12 = (int) (f7 * 100.0f);
                if (i12 < 100) {
                    float f10 = i12 / 100.0f;
                    int i13 = i12 + 1;
                    float[] fArr = SPLINE_POSITION;
                    float f11 = fArr[i12];
                    f3 = (fArr[i13] - f11) / ((i13 / 100.0f) - f10);
                    fB = ((f7 - f10) * f3) + f11;
                } else {
                    fB = END_TENSION;
                    f3 = 0.0f;
                }
                this.mCurrVelocity = ((f3 * this.mDistance) / i10) * 1000.0f;
                int iRound = Math.round((this.mFinalX - this.mStartX) * fB) + this.mStartX;
                this.mCurrX = iRound;
                int iMin = Math.min(iRound, this.mMaxX);
                this.mCurrX = iMin;
                this.mCurrX = Math.max(iMin, this.mMinX);
                int iRound2 = Math.round(fB * (this.mFinalY - this.mStartY)) + this.mStartY;
                this.mCurrY = iRound2;
                int iMin2 = Math.min(iRound2, this.mMaxY);
                this.mCurrY = iMin2;
                int iMax = Math.max(iMin2, this.mMinY);
                this.mCurrY = iMax;
                if (this.mCurrX == this.mFinalX && iMax == this.mFinalY) {
                    this.mFinished = true;
                }
            }
        } else {
            this.mCurrX = this.mFinalX;
            this.mCurrY = this.mFinalY;
            this.mFinished = true;
        }
        return true;
    }

    public void extendDuration(int i10) {
        int iTimePassed = timePassed() + i10;
        this.mDuration = iTimePassed;
        this.mDurationReciprocal = END_TENSION / iTimePassed;
        this.mFinished = false;
    }

    public void fling(int i10, int i11, int i12, int i13, int i14, int i15, int i16, int i17) {
        if (this.mFlywheel && !this.mFinished) {
            float currVelocity = getCurrVelocity();
            float f3 = this.mFinalX - this.mStartX;
            float f7 = this.mFinalY - this.mStartY;
            float fHypot = (float) Math.hypot(f3, f7);
            float f10 = (f3 / fHypot) * currVelocity;
            float f11 = (f7 / fHypot) * currVelocity;
            float f12 = i12;
            if (Math.signum(f12) == Math.signum(f10)) {
                float f13 = i13;
                if (Math.signum(f13) == Math.signum(f11)) {
                    i12 = (int) (f12 + f10);
                    i13 = (int) (f13 + f11);
                }
            }
        }
        this.mMode = 1;
        this.mFinished = false;
        float fHypot2 = (float) Math.hypot(i12, i13);
        this.mVelocity = fHypot2;
        this.mDuration = getSplineFlingDuration(fHypot2);
        this.mStartTime = AnimationUtils.currentAnimationTimeMillis();
        this.mStartX = i10;
        this.mStartY = i11;
        float f14 = END_TENSION;
        float f15 = fHypot2 == 0.0f ? 1.0f : i12 / fHypot2;
        if (fHypot2 != 0.0f) {
            f14 = i13 / fHypot2;
        }
        double splineFlingDistance = getSplineFlingDistance(fHypot2);
        this.mDistance = (int) (Math.signum(fHypot2) * splineFlingDistance);
        this.mMinX = i14;
        this.mMaxX = i15;
        this.mMinY = i16;
        this.mMaxY = i17;
        int iRound = i10 + ((int) Math.round(f15 * splineFlingDistance));
        this.mFinalX = iRound;
        int iMin = Math.min(iRound, this.mMaxX);
        this.mFinalX = iMin;
        this.mFinalX = Math.max(iMin, this.mMinX);
        int iRound2 = i11 + ((int) Math.round(splineFlingDistance * f14));
        this.mFinalY = iRound2;
        int iMin2 = Math.min(iRound2, this.mMaxY);
        this.mFinalY = iMin2;
        this.mFinalY = Math.max(iMin2, this.mMinY);
    }

    public final void forceFinished(boolean z4) {
        this.mFinished = z4;
    }

    public float getCurrVelocity() {
        return this.mMode == 1 ? this.mCurrVelocity : this.mVelocity - ((this.mDeceleration * timePassed()) / 2000.0f);
    }

    public final int getCurrX() {
        return this.mCurrX;
    }

    public final int getCurrY() {
        return this.mCurrY;
    }

    public final int getDuration() {
        return this.mDuration;
    }

    public final int getFinalX() {
        return this.mFinalX;
    }

    public final int getFinalY() {
        return this.mFinalY;
    }

    public final int getStartX() {
        return this.mStartX;
    }

    public final int getStartY() {
        return this.mStartY;
    }

    public final boolean isFinished() {
        return this.mFinished;
    }

    public boolean isScrollingInDirection(float f3, float f7) {
        return !this.mFinished && Math.signum(f3) == Math.signum((float) (this.mFinalX - this.mStartX)) && Math.signum(f7) == Math.signum((float) (this.mFinalY - this.mStartY));
    }

    public void setFinalX(int i10) {
        this.mFinalX = i10;
        this.mDeltaX = i10 - this.mStartX;
        this.mFinished = false;
    }

    public void setFinalY(int i10) {
        this.mFinalY = i10;
        this.mDeltaY = i10 - this.mStartY;
        this.mFinished = false;
    }

    public final void setFriction(float f3) {
        this.mDeceleration = computeDeceleration(f3);
        this.mFlingFriction = f3;
    }

    public void startScroll(int i10, int i11, int i12, int i13) {
        startScroll(i10, i11, i12, i13, DEFAULT_DURATION);
    }

    public int timePassed() {
        return (int) (AnimationUtils.currentAnimationTimeMillis() - this.mStartTime);
    }

    public Scroller(Context context, Interpolator interpolator) {
        this(context, interpolator, context.getApplicationInfo().targetSdkVersion >= 11);
    }

    public void startScroll(int i10, int i11, int i12, int i13, int i14) {
        this.mMode = 0;
        this.mFinished = false;
        this.mDuration = i14;
        this.mStartTime = AnimationUtils.currentAnimationTimeMillis();
        this.mStartX = i10;
        this.mStartY = i11;
        this.mFinalX = i10 + i12;
        this.mFinalY = i11 + i13;
        this.mDeltaX = i12;
        this.mDeltaY = i13;
        this.mDurationReciprocal = END_TENSION / this.mDuration;
    }

    public Scroller(Context context, Interpolator interpolator, boolean z4) {
        this.mFlingFriction = ViewConfiguration.getScrollFriction();
        this.mFinished = true;
        if (interpolator == null) {
            this.mInterpolator = new ViscousFluidInterpolator();
        } else {
            this.mInterpolator = interpolator;
        }
        this.mPpi = context.getResources().getDisplayMetrics().density * 160.0f;
        this.mDeceleration = computeDeceleration(ViewConfiguration.getScrollFriction());
        this.mFlywheel = z4;
        this.mPhysicalCoeff = computeDeceleration(0.84f);
    }
}
