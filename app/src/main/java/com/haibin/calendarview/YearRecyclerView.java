package com.haibin.calendarview;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;
import android.view.animation.LinearInterpolator;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/* loaded from: classes2.dex */
public final class YearRecyclerView extends RecyclerView {
    public YearViewAdapter mAdapter;
    public v mDelegate;
    public g0 mListener;

    public YearRecyclerView(Context context) {
        this(context, null);
    }

    public final void init(int i10) {
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        for (int i11 = 1; i11 <= 12; i11++) {
            calendar.set(i10, i11 - 1, 1);
            int iH = a0.h(i10, i11);
            Month month = new Month();
            month.setDiff(a0.l(i10, i11, this.mDelegate.b));
            month.setCount(iH);
            month.setMonth(i11);
            month.setYear(i10);
            this.mAdapter.addItem(month);
        }
    }

    public void notifyAdapterDataSetChanged() {
        if (getAdapter() == null) {
            return;
        }
        getAdapter().notifyDataSetChanged();
    }

    public void onMeasure(int i10, int i11) {
        super.onMeasure(i10, i11);
        int size = View.MeasureSpec.getSize(i11);
        this.mAdapter.setYearViewSize(View.MeasureSpec.getSize(i10) / 3, size / 4);
    }

    public final void setOnMonthSelectedListener(g0 g0Var) {
        this.mListener = g0Var;
    }

    public final void setup(v vVar) {
        this.mDelegate = vVar;
        this.mAdapter.setup(vVar);
    }

    /* JADX WARN: Multi-variable type inference failed */
    public final void updateStyle() {
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            YearView yearView = (YearView) getChildAt(i10);
            yearView.e();
            yearView.invalidate();
        }
    }

    public final void updateWeekStart() {
        for (Month month : this.mAdapter.getItems()) {
            month.setDiff(a0.l(month.getYear(), month.getMonth(), this.mDelegate.b));
        }
    }

    public YearRecyclerView(Context context, @Nullable AttributeSet attributeSet) {
        super(context, attributeSet);
        this.mAdapter = new YearViewAdapter(context);
        setLayoutManager(new GridLayoutManager(context, 3));
        setAdapter(this.mAdapter);
        this.mAdapter.setOnItemClickListener(new d() {
            @Override
            public void onItemClick(int position) {
                Month item;
                if (mListener == null || mDelegate == null || (item = mAdapter.getItem(position)) == null) {
                    return;
                }
                int year = item.getYear();
                int month = item.getMonth();
                int minYear = mDelegate.W;
                int minMonth = mDelegate.Y;
                int maxYear = mDelegate.X;
                int maxMonth = mDelegate.Z;
                if (year < minYear || year > maxYear) {
                    return;
                }
                if (year != minYear || month >= minMonth) {
                    if (year != maxYear || month <= maxMonth) {
                        CalendarView calendarView = ((i) mListener).f2202a;
                        v delegate = calendarView.a;
                        int target = (((year - delegate.W) * 12) + month) - delegate.Y;
                        calendarView.e.setVisibility(8);
                        calendarView.f.setVisibility(0);
                        if (target == calendarView.b.getCurrentItem()) {
                            o oVar = delegate.o0;
                            if (oVar != null && delegate.d != 1) {
                                oVar.c(delegate.r0);
                            }
                        } else {
                            calendarView.b.setCurrentItem(target, false);
                        }
                        calendarView.f.animate().translationY(0.0f)
                                .setInterpolator(new LinearInterpolator()).setDuration(280L)
                                .setListener(new j(calendarView, 0));
                        calendarView.b.animate().scaleX(1.0f).scaleY(1.0f)
                                .setDuration(180L).setInterpolator(new LinearInterpolator())
                                .setListener(new j(calendarView, 1));
                    }
                }
            }
        });
    }
}
