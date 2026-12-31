package com.haibin.calendarview;

/* loaded from: classes2.dex */
public final class i implements g0 {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ CalendarView f2202a;

    public /* synthetic */ i(CalendarView calendarView) {
        this.f2202a = calendarView;
    }

    public void a(Calendar calendar, boolean z4) {
        int year = calendar.getYear();
        CalendarView calendarView = this.f2202a;
        v vVar = calendarView.a;
        if (year == vVar.h0.getYear() && calendar.getMonth() == vVar.h0.getMonth() && calendarView.b.getCurrentItem() != vVar.l0) {
            return;
        }
        vVar.s0 = calendar;
        if (vVar.d == 0 || z4) {
            vVar.r0 = calendar;
        }
        calendarView.c.updateSelected(calendar, false);
        calendarView.b.updateSelected();
        if (calendarView.f != null) {
            int i10 = vVar.d;
        }
    }

    public void b(Calendar calendar, boolean z4) {
        CalendarView calendarView = this.f2202a;
        v vVar = calendarView.a;
        vVar.s0 = calendar;
        if (vVar.d == 0 || z4 || calendar.equals(vVar.r0)) {
            vVar.r0 = calendar;
        }
        int month = (vVar.s0.getMonth() + ((calendar.getYear() - vVar.W) * 12)) - vVar.Y;
        calendarView.c.updateSingleSelect();
        calendarView.b.setCurrentItem(month, false);
        calendarView.b.updateSelected();
        if (calendarView.f != null) {
            if (vVar.d == 0 || z4 || vVar.s0.equals(vVar.r0)) {
                WeekBar weekBar = calendarView.f;
                int i10 = vVar.b;
                weekBar.getClass();
            }
        }
    }
}
