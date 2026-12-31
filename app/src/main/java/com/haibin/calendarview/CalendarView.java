package com.haibin.calendarview;


import dev.shoreninth.rine.R;
import android.content.Context;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.os.Bundle;
import android.os.Parcelable;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.viewpager.widget.ViewPager;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/* loaded from: classes2.dex */
public class CalendarView extends FrameLayout {

    /* renamed from: a, reason: collision with root package name */
    public final v a;

    /* renamed from: b, reason: collision with root package name */
    public final MonthViewPager b;
    public final WeekViewPager c;
    public final View d;

    /* renamed from: e, reason: collision with root package name */
    public final YearViewPager e;

    /* renamed from: f, reason: collision with root package name */
    public WeekBar f;
    public CalendarLayout g;

    /* JADX WARN: Type inference failed for: r0v39, types: [android.view.View, com.haibin.calendarview.MonthViewPager] */
    /* JADX WARN: Type inference failed for: r0v44, types: [android.view.View, com.haibin.calendarview.YearViewPager] */
    public CalendarView(@NonNull Context context, @Nullable AttributeSet attributeSet) throws Resources.NotFoundException, ClassNotFoundException {
        super(context, attributeSet);
        Class cls;
        Class cls2;
        v vVar = new v();
        vVar.t0 = new HashMap();
        TypedArray typedArrayObtainStyledAttributes = context.obtainStyledAttributes(attributeSet, R.styleable.CalendarView);
        if (z.a == null) {
            if (a0.v == null) {
                a0.v = context.getResources().getStringArray(b0.trunk_string_array);
                context.getResources().getStringArray(b0.branch_string_array);
            }
            a0.c = context.getResources().getStringArray(b0.solar_term);
            z.a = context.getResources().getStringArray(b0.lunar_first_of_month);
            z.b = context.getResources().getStringArray(b0.tradition_festival);
            z.c = context.getResources().getStringArray(b0.lunar_str);
            z.d = context.getResources().getStringArray(b0.special_festivals);
            z.f = context.getResources().getStringArray(b0.solar_festival);
        }
        vVar.v = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.CalendarView_calendar_padding, 0.0f);
        vVar.w = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.CalendarView_calendar_padding_left, 0.0f);
        vVar.x = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.CalendarView_calendar_padding_right, 0.0f);
        int i10 = vVar.v;
        if (i10 != 0) {
            vVar.w = i10;
            vVar.x = i10;
        }
        vVar.h = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_scheme_text_color, -1);
        vVar.i = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_scheme_lunar_text_color, -1973791);
        int color = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_scheme_theme_color, 1355796431);
        vVar.O = color;
        String string = typedArrayObtainStyledAttributes.getString(R.styleable.CalendarView_month_view);
        String string2 = typedArrayObtainStyledAttributes.getString(R.styleable.CalendarView_year_view);
        vVar.S = string2;
        String string3 = typedArrayObtainStyledAttributes.getString(R.styleable.CalendarView_week_view);
        String string4 = typedArrayObtainStyledAttributes.getString(R.styleable.CalendarView_week_bar_view);
        vVar.N = typedArrayObtainStyledAttributes.getDimensionPixelSize(R.styleable.CalendarView_week_text_size, a0.d(context, 12.0f));
        vVar.g0 = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.CalendarView_week_bar_height, a0.d(context, 40.0f));
        vVar.M = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.CalendarView_week_line_margin, a0.d(context, 0.0f));
        String string5 = typedArrayObtainStyledAttributes.getString(R.styleable.CalendarView_scheme_text);
        vVar.V = string5;
        if (TextUtils.isEmpty(string5)) {
            vVar.V = "记";
        }
        vVar.i0 = typedArrayObtainStyledAttributes.getBoolean(R.styleable.CalendarView_month_view_scrollable, true);
        vVar.j0 = typedArrayObtainStyledAttributes.getBoolean(R.styleable.CalendarView_week_view_scrollable, true);
        vVar.k0 = typedArrayObtainStyledAttributes.getBoolean(R.styleable.CalendarView_year_view_scrollable, true);
        vVar.a = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarView_month_view_auto_select_day, 0);
        vVar.c = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarView_month_view_show_mode, 0);
        vVar.b = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarView_week_start_with, 1);
        vVar.d = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarView_select_mode, 0);
        vVar.u0 = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarView_max_multi_select_size, Integer.MAX_VALUE);
        vVar.x0 = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarView_min_select_range, -1);
        int i11 = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarView_max_select_range, -1);
        vVar.y0 = i11;
        int i12 = vVar.x0;
        if (i12 <= i11 || i11 <= 0) {
            if (i12 <= 0) {
                vVar.x0 = -1;
            } else {
                vVar.x0 = i12;
            }
            if (i11 <= 0) {
                vVar.y0 = -1;
            } else {
                vVar.y0 = i11;
            }
        } else {
            vVar.y0 = i12;
            vVar.x0 = i12;
        }
        vVar.L = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_week_background, -1);
        vVar.J = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_week_line_background, 0);
        vVar.K = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_year_view_background, -1);
        vVar.g = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_week_text_color, -13421773);
        int color2 = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_current_day_text_color, -65536);
        vVar.e = color2;
        vVar.f = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_current_day_lunar_text_color, -65536);
        vVar.P = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_selected_theme_color, 1355796431);
        vVar.l = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_selected_text_color, -15658735);
        vVar.m = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_selected_lunar_text_color, -15658735);
        vVar.k = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_current_month_text_color, -15658735);
        vVar.j = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_other_month_text_color, -1973791);
        vVar.n = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_current_month_lunar_text_color, -1973791);
        vVar.o = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_other_month_lunar_text_color, -1973791);
        vVar.W = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarView_min_year, 1971);
        vVar.X = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarView_max_year, 2055);
        vVar.Y = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarView_min_year_month, 1);
        vVar.Z = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarView_max_year_month, 12);
        vVar.a0 = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarView_min_year_day, 1);
        vVar.b0 = typedArrayObtainStyledAttributes.getInt(R.styleable.CalendarView_max_year_day, -1);
        vVar.c0 = typedArrayObtainStyledAttributes.getDimensionPixelSize(R.styleable.CalendarView_day_text_size, a0.d(context, 16.0f));
        vVar.d0 = typedArrayObtainStyledAttributes.getDimensionPixelSize(R.styleable.CalendarView_lunar_text_size, a0.d(context, 10.0f));
        vVar.e0 = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.CalendarView_calendar_height, a0.d(context, 56.0f));
        vVar.f0 = typedArrayObtainStyledAttributes.getBoolean(R.styleable.CalendarView_calendar_match_parent, false);
        vVar.y = typedArrayObtainStyledAttributes.getDimensionPixelSize(R.styleable.CalendarView_year_view_month_text_size, a0.d(context, 18.0f));
        vVar.z = typedArrayObtainStyledAttributes.getDimensionPixelSize(R.styleable.CalendarView_year_view_day_text_size, a0.d(context, 7.0f));
        vVar.D = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_year_view_month_text_color, -15658735);
        vVar.E = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_year_view_day_text_color, -15658735);
        vVar.F = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_year_view_scheme_color, color);
        vVar.I = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_year_view_week_text_color, -13421773);
        vVar.H = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_year_view_current_day_text_color, color2);
        vVar.G = typedArrayObtainStyledAttributes.getColor(R.styleable.CalendarView_year_view_select_text_color, -13421773);
        vVar.A = typedArrayObtainStyledAttributes.getDimensionPixelSize(R.styleable.CalendarView_year_view_week_text_size, a0.d(context, 8.0f));
        vVar.B = typedArrayObtainStyledAttributes.getDimensionPixelSize(R.styleable.CalendarView_year_view_month_height, a0.d(context, 32.0f));
        vVar.C = typedArrayObtainStyledAttributes.getDimensionPixelSize(R.styleable.CalendarView_year_view_week_height, a0.d(context, 0.0f));
        int dimension = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.CalendarView_year_view_padding, a0.d(context, 12.0f));
        vVar.p = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.CalendarView_year_view_padding_left, a0.d(context, 12.0f));
        vVar.q = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.CalendarView_year_view_padding_right, a0.d(context, 12.0f));
        if (dimension != 0) {
            vVar.p = dimension;
            vVar.q = dimension;
        }
        vVar.t = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.CalendarView_year_view_month_padding_top, a0.d(context, 4.0f));
        vVar.u = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.CalendarView_year_view_month_padding_bottom, a0.d(context, 4.0f));
        vVar.r = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.CalendarView_year_view_month_padding_left, a0.d(context, 4.0f));
        vVar.s = (int) typedArrayObtainStyledAttributes.getDimension(R.styleable.CalendarView_year_view_month_padding_right, a0.d(context, 4.0f));
        if (vVar.W <= 1900) {
            vVar.W = 1900;
        }
        if (vVar.X >= 2099) {
            vVar.X = 2099;
        }
        typedArrayObtainStyledAttributes.recycle();
        vVar.h0 = new Calendar();
        Date date = new Date();
        vVar.h0.setYear(Integer.parseInt(new SimpleDateFormat("yyyy").format(date)));
        vVar.h0.setMonth(Integer.parseInt(new SimpleDateFormat("MM").format(date)));
        vVar.h0.setDay(Integer.parseInt(new SimpleDateFormat("dd").format(date)));
        vVar.h0.setCurrentDay(true);
        z.f(vVar.h0);
        int i13 = vVar.W;
        int i14 = vVar.Y;
        int i15 = vVar.X;
        int i16 = vVar.Z;
        vVar.W = i13;
        vVar.Y = i14;
        vVar.X = i15;
        vVar.Z = i16;
        if (i15 < vVar.h0.getYear()) {
            vVar.X = vVar.h0.getYear();
        }
        if (vVar.b0 == -1) {
            vVar.b0 = a0.h(vVar.X, vVar.Z);
        }
        vVar.l0 = (vVar.h0.getMonth() + ((vVar.h0.getYear() - vVar.W) * 12)) - vVar.Y;
        try {
            if (TextUtils.isEmpty(string4)) {
                cls2 = WeekBar.class;
                vVar.U = cls2;
            } else {
                cls2 = Class.forName(string4);
            }
            vVar.U = cls2;
        } catch (Exception e2) {
            e2.printStackTrace();
        }
        try {
            if (TextUtils.isEmpty(string2)) {
                cls = y.class;
                vVar.T = cls;
            } else {
                cls = Class.forName(string2);
            }
            vVar.T = cls;
        } catch (Exception e5) {
            e5.printStackTrace();
        }
        try {
            vVar.Q = TextUtils.isEmpty(string) ? w.class : Class.forName(string);
        } catch (Exception e10) {
            e10.printStackTrace();
        }
        try {
            vVar.R = TextUtils.isEmpty(string3) ? x.class : Class.forName(string3);
        } catch (Exception e11) {
            e11.printStackTrace();
        }
        this.a = vVar;
        LayoutInflater.from(context).inflate(d0.cv_layout_calendar_view, (ViewGroup) this, true);
        FrameLayout frameLayout = (FrameLayout) findViewById(c0.frameContent);
        WeekViewPager weekViewPager = (WeekViewPager) findViewById(c0.vp_week);
        this.c = weekViewPager;
        weekViewPager.setup(vVar);
        try {
            this.f = (WeekBar) vVar.U.getConstructor(Context.class).newInstance(getContext());
        } catch (Exception e12) {
            e12.printStackTrace();
        }
        frameLayout.addView(this.f, 2);
        this.f.setup(vVar);
        this.f.a(vVar.b);
        View viewFindViewById = findViewById(c0.line);
        this.d = viewFindViewById;
        viewFindViewById.setBackgroundColor(vVar.J);
        FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) this.d.getLayoutParams();
        int i17 = vVar.M;
        layoutParams.setMargins(i17, vVar.g0, i17, 0);
        this.d.setLayoutParams(layoutParams);
        var r02 = (MonthViewPager) findViewById(c0.vp_month);
        this.b = r02;
        r02.mWeekPager = this.c;
        r02.mWeekBar = this.f;
        FrameLayout.LayoutParams layoutParams2 = (FrameLayout.LayoutParams) r02.getLayoutParams();
        layoutParams2.setMargins(0, a0.d(context, 1.0f) + vVar.g0, 0, 0);
        this.c.setLayoutParams(layoutParams2);
        var r03 = (YearViewPager) findViewById(c0.selectLayout);
        this.e = r03;
        r03.setPadding(vVar.p, 0, vVar.q, 0);
        this.e.setBackgroundColor(vVar.K);
        this.e.addOnPageChangeListener(new ViewPager.OnPageChangeListener() { // from class: com.haibin.calendarview.CalendarView.1
            public void onPageScrollStateChanged(int i18) {
            }

            public void onPageScrolled(int i18, float f3, int i19) {
            }

            public void onPageSelected(int i18) {
                if (CalendarView.this.c.getVisibility() == 0) {
                    return;
                }
                CalendarView.this.a.getClass();
            }
        });
        vVar.p0 = new i(this);
        if (vVar.d != 0) {
            vVar.r0 = new Calendar();
        } else if (a(vVar.h0)) {
            vVar.r0 = vVar.b();
        } else {
            vVar.r0 = vVar.d();
        }
        vVar.s0 = vVar.r0;
        this.f.getClass();
        this.b.setup(vVar);
        this.b.setCurrentItem(vVar.l0);
        this.e.setOnMonthSelectedListener(new i(this));
        this.e.setup(vVar);
        this.c.updateSelected(vVar.b(), false);
    }

    private void setShowMode(int i10) {
        if (i10 == 0 || i10 == 1 || i10 == 2) {
            v vVar = this.a;
            if (vVar.c == i10) {
                return;
            }
            vVar.c = i10;
            this.c.updateShowMode();
            this.b.updateShowMode();
            this.c.notifyDataSetChanged();
        }
    }

    private void setWeekStart(int i10) throws Resources.NotFoundException {
        if (i10 == 1 || i10 == 2 || i10 == 7) {
            v vVar = this.a;
            if (i10 == vVar.b) {
                return;
            }
            vVar.b = i10;
            this.f.a(i10);
            WeekBar weekBar = this.f;
            Calendar calendar = vVar.r0;
            weekBar.getClass();
            this.c.updateWeekStart();
            this.b.updateWeekStart();
            this.e.updateWeekStart();
        }
    }

    public final boolean a(Calendar calendar) {
        v vVar = this.a;
        return vVar != null && a0.u(calendar, vVar);
    }

    public final boolean b(Calendar calendar) {
        k kVar = this.a.n0;
        return kVar != null && ((k) kVar).b(calendar);
    }

    public final void c(int i10, int i11, int i12) {
        Calendar calendar = new Calendar();
        calendar.setYear(i10);
        calendar.setMonth(i11);
        calendar.setDay(i12);
        if (calendar.isAvailable() && a(calendar)) {
            v vVar = this.a;
            k kVar = vVar.n0;
            if (kVar != null && ((k) kVar).b(calendar)) {
                vVar.n0.getClass();
            } else if (this.c.getVisibility() == 0) {
                this.c.scrollToCalendar(i10, i11, i12, false, true);
            } else {
                this.b.scrollToCalendar(i10, i11, i12, false, true);
            }
        }
    }

    public final void d() {
        setWeekStart(2);
    }

    public final void e() {
        setWeekStart(7);
    }

    public final void f() {
        setWeekStart(1);
    }

    public final void g() throws Resources.NotFoundException {
        this.f.a(this.a.b);
        this.e.update();
        this.b.updateScheme();
        this.c.updateScheme();
    }

    public int getCurDay() {
        return this.a.h0.getDay();
    }

    public int getCurMonth() {
        return this.a.h0.getMonth();
    }

    public int getCurYear() {
        return this.a.h0.getYear();
    }

    public List<Calendar> getCurrentMonthCalendars() {
        return this.b.getCurrentMonthCalendars();
    }

    public List<Calendar> getCurrentWeekCalendars() {
        return this.c.getCurrentWeekCalendars();
    }

    public final int getMaxMultiSelectSize() {
        return this.a.u0;
    }

    public Calendar getMaxRangeCalendar() {
        return this.a.c();
    }

    public final int getMaxSelectRange() {
        return this.a.y0;
    }

    public Calendar getMinRangeCalendar() {
        return this.a.d();
    }

    public final int getMinSelectRange() {
        return this.a.x0;
    }

    public MonthViewPager getMonthViewPager() {
        return this.b;
    }

    public final List<Calendar> getMultiSelectCalendars() {
        ArrayList arrayList = new ArrayList();
        v vVar = this.a;
        if (vVar.t0.size() == 0) {
            return arrayList;
        }
        arrayList.addAll(vVar.t0.values());
        Collections.sort(arrayList);
        return arrayList;
    }

    public final List<Calendar> getSelectCalendarRange() {
        v vVar = this.a;
        if (vVar.d != 2) {
            return null;
        }
        ArrayList arrayList = new ArrayList();
        if (vVar.v0 != null && vVar.w0 != null) {
            java.util.Calendar calendar = java.util.Calendar.getInstance();
            calendar.set(vVar.v0.getYear(), vVar.v0.getMonth() - 1, vVar.v0.getDay());
            calendar.set(vVar.w0.getYear(), vVar.w0.getMonth() - 1, vVar.w0.getDay());
            long timeInMillis = calendar.getTimeInMillis();
            for (long timeInMillis2 = calendar.getTimeInMillis(); timeInMillis2 <= timeInMillis; timeInMillis2 += 86400000) {
                calendar.setTimeInMillis(timeInMillis2);
                Calendar calendar2 = new Calendar();
                calendar2.setYear(calendar.get(1));
                calendar2.setMonth(calendar.get(2) + 1);
                calendar2.setDay(calendar.get(5));
                z.f(calendar2);
                Map map = vVar.m0;
                if (map != null && map.size() != 0) {
                    String string = calendar2.toString();
                    if (vVar.m0.containsKey(string)) {
                        calendar2.mergeScheme((Calendar) vVar.m0.get(string), vVar.V);
                    }
                }
                k kVar = vVar.n0;
                if (kVar == null || !((k) kVar).b(calendar2)) {
                    arrayList.add(calendar2);
                }
            }
            vVar.a(arrayList);
        }
        return arrayList;
    }

    public Calendar getSelectedCalendar() {
        return this.a.r0;
    }

    public WeekViewPager getWeekViewPager() {
        return this.c;
    }

    @Override // android.view.ViewGroup, android.view.View
    public final void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (getParent() == null || !(getParent() instanceof CalendarLayout)) {
            return;
        }
        CalendarLayout calendarLayout = (CalendarLayout) getParent();
        this.g = calendarLayout;
        this.b.mParentLayout = calendarLayout;
        this.c.mParentLayout = calendarLayout;
        calendarLayout.getClass();
        this.g.setup(this.a);
        CalendarLayout calendarLayout2 = this.g;
        int i10 = calendarLayout2.j;
        if ((calendarLayout2.b != 1 && i10 != 1) || i10 == 2) {
            calendarLayout2.u.getClass();
        } else if (calendarLayout2.h != null) {
            calendarLayout2.post(new f(calendarLayout2, 2));
        } else {
            calendarLayout2.f.setVisibility(0);
            calendarLayout2.d.setVisibility(8);
        }
    }

    @Override // android.widget.FrameLayout, android.view.View
    public final void onMeasure(int i10, int i11) {
        int size = View.MeasureSpec.getSize(i11);
        v vVar = this.a;
        if (vVar == null || !vVar.f0) {
            super.onMeasure(i10, i11);
        } else {
            setCalendarItemHeight((size - vVar.g0) / 6);
            super.onMeasure(i10, i11);
        }
    }

    @Override // android.view.View
    public final void onRestoreInstanceState(Parcelable parcelable) throws Resources.NotFoundException {
        Bundle bundle = (Bundle) parcelable;
        Parcelable parcelable2 = bundle.getParcelable("super");
        Calendar calendar = (Calendar) bundle.getSerializable("selected_calendar");
        v vVar = this.a;
        vVar.r0 = calendar;
        vVar.s0 = (Calendar) bundle.getSerializable("index_calendar");
        o oVar = vVar.o0;
        if (oVar != null) {
            ((o) oVar).c(vVar.r0);
        }
        Calendar calendar2 = vVar.s0;
        if (calendar2 != null) {
            c(calendar2.getYear(), vVar.s0.getMonth(), vVar.s0.getDay());
        }
        g();
        super.onRestoreInstanceState(parcelable2);
    }

    @Override // android.view.View
    public final Parcelable onSaveInstanceState() {
        v vVar = this.a;
        if (vVar == null) {
            return super.onSaveInstanceState();
        }
        Bundle bundle = new Bundle();
        bundle.putParcelable("super", super.onSaveInstanceState());
        bundle.putSerializable("selected_calendar", vVar.r0);
        bundle.putSerializable("index_calendar", vVar.s0);
        return bundle;
    }

    public final void setCalendarItemHeight(int i10) {
        v vVar = this.a;
        if (vVar.e0 == i10) {
            return;
        }
        vVar.e0 = i10;
        this.b.updateItemHeight();
        this.c.updateItemHeight();
        CalendarLayout calendarLayout = this.g;
        if (calendarLayout == null) {
            return;
        }
        v vVar2 = calendarLayout.u;
        calendarLayout.t = vVar2.e0;
        if (calendarLayout.h == null) {
            return;
        }
        Calendar calendar = vVar2.s0;
        calendarLayout.h(a0.q(calendar, vVar2.b));
        if (calendarLayout.u.c == 0) {
            calendarLayout.k = calendarLayout.t * 5;
        } else {
            calendarLayout.k = a0.j(calendar.getYear(), calendar.getMonth(), calendarLayout.t, calendarLayout.u.b) - calendarLayout.t;
        }
        calendarLayout.e();
        if (calendarLayout.f.getVisibility() == 0) {
            calendarLayout.h.setTranslationY(-calendarLayout.k);
        }
    }

    public void setCalendarPadding(int i10) throws Resources.NotFoundException {
        v vVar = this.a;
        if (vVar == null) {
            return;
        }
        vVar.v = i10;
        vVar.w = i10;
        vVar.x = i10;
        g();
    }

    public void setCalendarPaddingLeft(int i10) throws Resources.NotFoundException {
        v vVar = this.a;
        if (vVar == null) {
            return;
        }
        vVar.w = i10;
        g();
    }

    public void setCalendarPaddingRight(int i10) throws Resources.NotFoundException {
        v vVar = this.a;
        if (vVar == null) {
            return;
        }
        vVar.x = i10;
        g();
    }

    public final void setMaxMultiSelectSize(int i10) {
        this.a.u0 = i10;
    }

    public final void setMonthView(Class<?> cls) {
        if (cls == null) {
            return;
        }
        v vVar = this.a;
        if (vVar.Q.equals(cls)) {
            return;
        }
        vVar.Q = cls;
        this.b.updateMonthViewClass();
    }

    public final void setMonthViewScrollable(boolean z4) {
        this.a.i0 = z4;
    }

    public final void setOnCalendarInterceptListener(k kVar) {
        v vVar = this.a;
        if (kVar == null) {
            vVar.n0 = null;
        }
        if (kVar == null || vVar.d == 0) {
            return;
        }
        vVar.n0 = kVar;
        if (((k) kVar).b(vVar.r0)) {
            vVar.r0 = new Calendar();
        }
    }

    public void setOnCalendarLongClickListener(l lVar) {
        this.a.getClass();
    }

    public final void setOnCalendarMultiSelectListener(m mVar) {
        this.a.getClass();
    }

    public final void setOnCalendarRangeSelectListener(n nVar) {
        this.a.getClass();
    }

    public void setOnCalendarSelectListener(o oVar) {
        v vVar = this.a;
        vVar.o0 = oVar;
        if (oVar != null && vVar.d == 0 && a(vVar.r0)) {
            vVar.e();
        }
    }

    public final void setOnClickCalendarPaddingListener(p pVar) {
        v vVar = this.a;
        if (pVar == null) {
            vVar.getClass();
        }
        if (pVar == null) {
            return;
        }
        vVar.getClass();
    }

    public void setOnMonthChangeListener(q qVar) {
        this.a.q0 = qVar;
    }

    public void setOnViewChangeListener(r rVar) {
        this.a.getClass();
    }

    public void setOnWeekChangeListener(s sVar) {
        this.a.getClass();
    }

    public void setOnYearChangeListener(t tVar) {
        this.a.getClass();
    }

    public void setOnYearViewChangeListener(u uVar) {
        this.a.getClass();
    }

    public final void setSchemeDate(Map<String, Calendar> map) {
        v vVar = this.a;
        vVar.m0 = map;
        vVar.e();
        this.e.update();
        this.b.updateScheme();
        this.c.updateScheme();
    }

    public final void setSelectEndCalendar(Calendar calendar) {
        Calendar calendar2;
        int iDiffer;
        v vVar = this.a;
        int i10 = vVar.d;
        if (i10 == 2 && (calendar2 = vVar.v0) != null && i10 == 2 && calendar != null && !b(calendar2) && !b(calendar) && (iDiffer = calendar.differ(calendar2)) >= 0 && a(calendar2) && a(calendar)) {
            int i11 = vVar.x0;
            if (i11 == -1 || i11 <= iDiffer + 1) {
                int i12 = vVar.y0;
                if (i12 == -1 || i12 >= iDiffer + 1) {
                    if (i11 == -1 && iDiffer == 0) {
                        vVar.v0 = calendar2;
                        vVar.w0 = null;
                        c(calendar2.getYear(), calendar2.getMonth(), calendar2.getDay());
                    } else {
                        vVar.v0 = calendar2;
                        vVar.w0 = calendar;
                        c(calendar2.getYear(), calendar2.getMonth(), calendar2.getDay());
                    }
                }
            }
        }
    }

    public final void setSelectStartCalendar(Calendar calendar) {
        v vVar = this.a;
        if (vVar.d == 2 && calendar != null && a(calendar) && !b(calendar)) {
            vVar.w0 = null;
            vVar.v0 = calendar;
            c(calendar.getYear(), calendar.getMonth(), calendar.getDay());
        }
    }

    public final void setWeekBar(Class<?> cls) throws Resources.NotFoundException {
        if (cls == null) {
            return;
        }
        v vVar = this.a;
        if (vVar.U.equals(cls)) {
            return;
        }
        vVar.U = cls;
        FrameLayout frameLayout = (FrameLayout) findViewById(c0.frameContent);
        frameLayout.removeView(this.f);
        try {
            this.f = (WeekBar) cls.getConstructor(Context.class).newInstance(getContext());
        } catch (Exception e2) {
            e2.printStackTrace();
        }
        frameLayout.addView(this.f, 2);
        this.f.setup(vVar);
        this.f.a(vVar.b);
        MonthViewPager monthViewPager = this.b;
        WeekBar weekBar = this.f;
        monthViewPager.mWeekBar = weekBar;
        Calendar calendar = vVar.r0;
        int i10 = vVar.b;
        weekBar.getClass();
    }

    public final void setWeekView(Class<?> cls) {
        if (cls == null) {
            return;
        }
        v vVar = this.a;
        if (vVar.U.equals(cls)) {
            return;
        }
        vVar.R = cls;
        this.c.updateWeekViewClass();
    }

    public final void setWeekViewScrollable(boolean z4) {
        this.a.j0 = z4;
    }

    public final void setYearViewScrollable(boolean z4) {
        this.a.k0 = z4;
    }
}
