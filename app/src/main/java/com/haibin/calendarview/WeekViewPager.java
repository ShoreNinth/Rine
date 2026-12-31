package com.haibin.calendarview;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/* loaded from: classes2.dex */
public final class WeekViewPager extends ViewPager {
    private boolean isUpdateWeekView;
    private boolean isUsingScrollToCalendar;
    private v mDelegate;
    CalendarLayout mParentLayout;
    private int mWeekCount;

    public class WeekViewPagerAdapter extends PagerAdapter {
        private WeekViewPagerAdapter() {
        }

        public void destroyItem(@NonNull ViewGroup viewGroup, int i10, @NonNull Object obj) {
            e eVar = (e) obj;
            eVar.getClass();
            viewGroup.removeView(eVar);
        }

        public int getCount() {
            return WeekViewPager.this.mWeekCount;
        }

        public int getItemPosition(@NonNull Object obj) {
            if (WeekViewPager.this.isUpdateWeekView) {
                return -2;
            }
            return super.getItemPosition(obj);
        }

        @NonNull
        public Object instantiateItem(@NonNull ViewGroup viewGroup, int i10) {
            Calendar calendarG = a0.g(WeekViewPager.this.mDelegate.W, WeekViewPager.this.mDelegate.Y, WeekViewPager.this.mDelegate.a0, i10 + 1, WeekViewPager.this.mDelegate.b);
            try {
                e eVar = (e) WeekViewPager.this.mDelegate.R.getConstructor(Context.class).newInstance(WeekViewPager.this.getContext());
                WeekViewPager weekViewPager = WeekViewPager.this;
                eVar.n = weekViewPager.mParentLayout;
                eVar.setup(weekViewPager.mDelegate);
                eVar.setup(calendarG);
                eVar.setTag(Integer.valueOf(i10));
                eVar.setSelectedCalendar(WeekViewPager.this.mDelegate.r0);
                viewGroup.addView(eVar);
                return eVar;
            } catch (Exception e2) {
                e2.printStackTrace();
                return new x(WeekViewPager.this.getContext());
            }
        }

        public boolean isViewFromObject(@NonNull View view, @NonNull Object obj) {
            return view.equals(obj);
        }
    }

    public WeekViewPager(Context context) {
        this(context, null);
    }

    private void init() {
        v vVar = this.mDelegate;
        this.mWeekCount = a0.o(vVar.W, vVar.Y, vVar.a0, vVar.X, vVar.Z, vVar.b0, vVar.b);
        setAdapter(new WeekViewPagerAdapter());
        addOnPageChangeListener(new ViewPager.OnPageChangeListener() { // from class: com.haibin.calendarview.WeekViewPager.1
            public void onPageScrollStateChanged(int i10) {
            }

            public void onPageScrolled(int i10, float f3, int i11) {
            }

            public void onPageSelected(int i10) {
                if (WeekViewPager.this.getVisibility() != 0) {
                    WeekViewPager.this.isUsingScrollToCalendar = false;
                    return;
                }
                if (WeekViewPager.this.isUsingScrollToCalendar) {
                    WeekViewPager.this.isUsingScrollToCalendar = false;
                    return;
                }
                e eVar = (e) WeekViewPager.this.findViewWithTag(Integer.valueOf(i10));
                if (eVar != null) {
                    eVar.g(WeekViewPager.this.mDelegate.d != 0 ? WeekViewPager.this.mDelegate.s0 : WeekViewPager.this.mDelegate.r0, !WeekViewPager.this.isUsingScrollToCalendar);
                    WeekViewPager.this.mDelegate.getClass();
                }
                WeekViewPager.this.isUsingScrollToCalendar = false;
            }
        });
    }

    private void notifyAdapterDataSetChanged() {
        if (getAdapter() == null) {
            return;
        }
        getAdapter().notifyDataSetChanged();
    }

    /* JADX WARN: Multi-variable type inference failed */
    public final void clearMultiSelect() {
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            e eVar = (e) getChildAt(i10);
            eVar.v = -1;
            eVar.invalidate();
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    public final void clearSelectRange() {
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            ((e) getChildAt(i10)).invalidate();
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    public final void clearSingleSelect() {
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            e eVar = (e) getChildAt(i10);
            eVar.v = -1;
            eVar.invalidate();
        }
    }

    public List<Calendar> getCurrentWeekCalendars() {
        v vVar = this.mDelegate;
        Calendar calendar = vVar.s0;
        long timeInMillis = calendar.getTimeInMillis();
        java.util.Calendar calendar2 = java.util.Calendar.getInstance();
        calendar2.set(calendar.getYear(), calendar.getMonth() - 1, calendar.getDay(), 12, 0);
        int i10 = calendar2.get(7);
        int i11 = vVar.b;
        if (i11 == 1) {
            i10--;
        } else if (i11 == 2) {
            i10 = i10 == 1 ? 6 : i10 - i11;
        } else if (i10 == 7) {
            i10 = 0;
        }
        java.util.Calendar calendar3 = java.util.Calendar.getInstance();
        calendar3.setTimeInMillis(timeInMillis - (i10 * 86400000));
        Calendar calendar4 = new Calendar();
        calendar4.setYear(calendar3.get(1));
        calendar4.setMonth(calendar3.get(2) + 1);
        calendar4.setDay(calendar3.get(5));
        ArrayList arrayListT = a0.t(calendar4, vVar);
        this.mDelegate.a(arrayListT);
        return arrayListT;
    }

    public void notifyDataSetChanged() {
        v vVar = this.mDelegate;
        this.mWeekCount = a0.o(vVar.W, vVar.Y, vVar.a0, vVar.X, vVar.Z, vVar.b0, vVar.b);
        notifyAdapterDataSetChanged();
    }

    public boolean onInterceptTouchEvent(MotionEvent motionEvent) {
        return this.mDelegate.j0 && super.onInterceptTouchEvent(motionEvent);
    }

    public void onMeasure(int i10, int i11) {
        super.onMeasure(i10, View.MeasureSpec.makeMeasureSpec(this.mDelegate.e0, 1073741824));
    }

    @SuppressLint({"ClickableViewAccessibility"})
    public boolean onTouchEvent(MotionEvent motionEvent) {
        return this.mDelegate.j0 && super.onTouchEvent(motionEvent);
    }

    public void scrollToCalendar(int i10, int i11, int i12, boolean z4, boolean z7) {
        this.isUsingScrollToCalendar = true;
        Calendar calendar = new Calendar();
        calendar.setYear(i10);
        calendar.setMonth(i11);
        calendar.setDay(i12);
        calendar.setCurrentDay(calendar.equals(this.mDelegate.h0));
        z.f(calendar);
        v vVar = this.mDelegate;
        vVar.s0 = calendar;
        vVar.r0 = calendar;
        vVar.e();
        updateSelected(calendar, z4);
        i iVar = this.mDelegate.p0;
        if (iVar != null) {
            iVar.b(calendar, false);
        }
        o oVar = this.mDelegate.o0;
        if (oVar != null && z7) {
            ((o) oVar).c(calendar);
        }
        this.mParentLayout.h(a0.q(calendar, this.mDelegate.b));
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void scrollToCurrent(boolean z4) {
        this.isUsingScrollToCalendar = true;
        v vVar = this.mDelegate;
        int iP = a0.p(vVar.h0, vVar.W, vVar.Y, vVar.a0, vVar.b) - 1;
        if (getCurrentItem() == iP) {
            this.isUsingScrollToCalendar = false;
        }
        setCurrentItem(iP, z4);
        e eVar = (e) findViewWithTag(Integer.valueOf(iP));
        if (eVar != null) {
            eVar.g(this.mDelegate.h0, false);
            eVar.setSelectedCalendar(this.mDelegate.h0);
            eVar.invalidate();
        }
        if (this.mDelegate.o0 != null && getVisibility() == 0) {
            v vVar2 = this.mDelegate;
            ((o) vVar2.o0).c(vVar2.r0);
        }
        if (getVisibility() == 0) {
            v vVar3 = this.mDelegate;
            vVar3.p0.b(vVar3.h0, false);
        }
        v vVar4 = this.mDelegate;
        this.mParentLayout.h(a0.q(vVar4.h0, vVar4.b));
    }

    public void setup(v vVar) {
        this.mDelegate = vVar;
        init();
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void updateCurrentDate() {
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            e eVar = (e) getChildAt(i10);
            ArrayList arrayList = eVar.o;
            if (arrayList != null) {
                if (arrayList.contains(eVar.a.h0)) {
                    Iterator it = eVar.o.iterator();
                    while (it.hasNext()) {
                        ((Calendar) it.next()).setCurrentDay(false);
                    }
                    ((Calendar) eVar.o.get(eVar.o.indexOf(eVar.a.h0))).setCurrentDay(true);
                }
                eVar.invalidate();
            }
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void updateDefaultSelect() {
        e eVar = (e) findViewWithTag(Integer.valueOf(getCurrentItem()));
        if (eVar != null) {
            eVar.setSelectedCalendar(this.mDelegate.r0);
            eVar.invalidate();
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    public final void updateItemHeight() {
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            e eVar = (e) getChildAt(i10);
            eVar.e();
            eVar.requestLayout();
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void updateRange() {
        this.isUpdateWeekView = true;
        notifyDataSetChanged();
        this.isUpdateWeekView = false;
        if (getVisibility() != 0) {
            return;
        }
        this.isUsingScrollToCalendar = true;
        Calendar calendar = this.mDelegate.r0;
        updateSelected(calendar, false);
        i iVar = this.mDelegate.p0;
        if (iVar != null) {
            iVar.b(calendar, false);
        }
        o oVar = this.mDelegate.o0;
        if (oVar != null) {
            ((o) oVar).c(calendar);
        }
        this.mParentLayout.h(a0.q(calendar, this.mDelegate.b));
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void updateScheme() {
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            ((e) getChildAt(i10)).d();
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void updateSelected(Calendar calendar, boolean z4) {
        v vVar = this.mDelegate;
        int iP = a0.p(calendar, vVar.W, vVar.Y, vVar.a0, vVar.b) - 1;
        this.isUsingScrollToCalendar = getCurrentItem() != iP;
        setCurrentItem(iP, z4);
        e eVar = (e) findViewWithTag(Integer.valueOf(iP));
        if (eVar != null) {
            eVar.setSelectedCalendar(calendar);
            eVar.invalidate();
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void updateShowMode() {
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            ((e) getChildAt(i10)).invalidate();
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void updateSingleSelect() {
        if (this.mDelegate.d == 0) {
            return;
        }
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            e eVar = (e) getChildAt(i10);
            if (!eVar.o.contains(eVar.a.r0)) {
                eVar.v = -1;
                eVar.invalidate();
            }
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    public final void updateStyle() {
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            e eVar = (e) getChildAt(i10);
            eVar.f();
            eVar.invalidate();
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void updateWeekStart() {
        if (getAdapter() == null) {
            return;
        }
        int count = getAdapter().getCount();
        v vVar = this.mDelegate;
        int iO = a0.o(vVar.W, vVar.Y, vVar.a0, vVar.X, vVar.Z, vVar.b0, vVar.b);
        this.mWeekCount = iO;
        if (count != iO) {
            this.isUpdateWeekView = true;
            getAdapter().notifyDataSetChanged();
        }
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            e eVar = (e) getChildAt(i10);
            int iIntValue = ((Integer) eVar.getTag()).intValue();
            v vVar2 = eVar.a;
            Calendar calendarG = a0.g(vVar2.W, vVar2.Y, vVar2.a0, iIntValue + 1, vVar2.b);
            eVar.setSelectedCalendar(eVar.a.r0);
            eVar.setup(calendarG);
        }
        this.isUpdateWeekView = false;
        updateSelected(this.mDelegate.r0, false);
    }

    public void updateWeekViewClass() {
        this.isUpdateWeekView = true;
        notifyAdapterDataSetChanged();
        this.isUpdateWeekView = false;
    }

    public WeekViewPager(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.isUsingScrollToCalendar = false;
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void updateSelected() {
        for (int i10 = 0; i10 < getChildCount(); i10++) {
            e eVar = (e) getChildAt(i10);
            eVar.setSelectedCalendar(this.mDelegate.r0);
            eVar.invalidate();
        }
    }
}
