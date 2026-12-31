package com.haibin.calendarview;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import androidx.annotation.NonNull;
import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;

/* loaded from: classes2.dex */
public final class YearViewPager extends ViewPager {
    static final /* synthetic */ boolean $assertionsDisabled = false;
    private boolean isUpdateYearView;
    private v mDelegate;
    private g0 mListener;
    private int mYearCount;

    public YearViewPager(Context context) {
        this(context, null);
    }

    private static int getHeight(Context context, View view) {
        int height = ((WindowManager) context.getSystemService("window")).getDefaultDisplay().getHeight();
        int[] iArr = new int[2];
        view.getLocationInWindow(iArr);
        view.getLocationOnScreen(iArr);
        return height - iArr[1];
    }

    public void notifyDataSetChanged() {
        v vVar = this.mDelegate;
        this.mYearCount = (vVar.X - vVar.W) + 1;
        if (getAdapter() != null) {
            getAdapter().notifyDataSetChanged();
        }
    }

    public boolean onInterceptTouchEvent(MotionEvent motionEvent) {
        return this.mDelegate.k0 && super.onInterceptTouchEvent(motionEvent);
    }

    public void onMeasure(int i10, int i11) {
        super.onMeasure(i10, i11);
    }

    @SuppressLint({"ClickableViewAccessibility"})
    public boolean onTouchEvent(MotionEvent motionEvent) {
        return this.mDelegate.k0 && super.onTouchEvent(motionEvent);
    }

    public void scrollToYear(int i10, boolean z4) {
        setCurrentItem(i10 - this.mDelegate.W, z4);
    }

    public void setCurrentItem(int i10) {
        setCurrentItem(i10, false);
    }

    public final void setOnMonthSelectedListener(g0 g0Var) {
        this.mListener = g0Var;
    }

    public void setup(v vVar) {
        this.mDelegate = vVar;
        this.mYearCount = (vVar.X - vVar.W) + 1;
        setAdapter(new PagerAdapter() { // from class: com.haibin.calendarview.YearViewPager.1
            public void destroyItem(@NonNull ViewGroup viewGroup, int i10, @NonNull Object obj) {
                viewGroup.removeView((View) obj);
            }

            public int getCount() {
                return YearViewPager.this.mYearCount;
            }

            public int getItemPosition(@NonNull Object obj) {
                if (YearViewPager.this.isUpdateYearView) {
                    return -2;
                }
                return super.getItemPosition(obj);
            }

            /* JADX WARN: Multi-variable type inference failed */
            /* JADX WARN: Type inference failed for: r0v0, types: [android.view.View, com.haibin.calendarview.YearRecyclerView, java.lang.Object] */
            @NonNull
            public Object instantiateItem(@NonNull ViewGroup viewGroup, int i10) {
                var yearRecyclerView = new YearRecyclerView(YearViewPager.this.getContext());
                viewGroup.addView(yearRecyclerView);
                yearRecyclerView.setup(YearViewPager.this.mDelegate);
                yearRecyclerView.setOnMonthSelectedListener(YearViewPager.this.mListener);
                yearRecyclerView.init(i10 + YearViewPager.this.mDelegate.W);
                return yearRecyclerView;
            }

            public boolean isViewFromObject(@NonNull View view, @NonNull Object obj) {
                return view == obj;
            }
        });
        setCurrentItem(this.mDelegate.h0.getYear() - this.mDelegate.W);
    }

    /* JADX WARN: Multi-variable type inference failed */
    public final void update() {
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            ((YearRecyclerView) getChildAt(i10)).notifyAdapterDataSetChanged();
        }
    }

    public final void updateRange() {
        this.isUpdateYearView = true;
        notifyDataSetChanged();
        this.isUpdateYearView = false;
    }

    /* JADX WARN: Multi-variable type inference failed */
    public final void updateStyle() {
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            ((YearRecyclerView) getChildAt(i10)).updateStyle();
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    public final void updateWeekStart() {
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            YearRecyclerView yearRecyclerView = (YearRecyclerView) getChildAt(i10);
            yearRecyclerView.updateWeekStart();
            yearRecyclerView.notifyAdapterDataSetChanged();
        }
    }

    public YearViewPager(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
    }

    public void setCurrentItem(int i10, boolean z4) {
        if (Math.abs(getCurrentItem() - i10) > 1) {
            super.setCurrentItem(i10, false);
        } else {
            super.setCurrentItem(i10, false);
        }
    }
}
