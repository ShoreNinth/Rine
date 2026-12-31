package com.loper7.date_time_picker.ext;

import kotlin.jvm.functions.Function0;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Iterator;
import java.util.List;
import kotlin.Lazy;
import kotlin.jvm.internal.Intrinsics;

/* loaded from: classes2.dex */
public final class CalendarExtKt {
    public static final List<Long> getDaysOfWeek(Calendar calendar, int i10, int i11) {
        Intrinsics.checkNotNullParameter(calendar, "<this>");
        if (i10 < 1900 || i10 > 9999) {
            throw new NullPointerException("The year must be within 1900-9999");
        }
        calendar.setFirstDayOfWeek(2);
        calendar.set(7, 2);
        calendar.setMinimalDaysInFirstWeek(7);
        calendar.set(1, i10);
        calendar.set(3, i11);
        ArrayList arrayList = new ArrayList();
        int i12 = 0;
        while (true) {
            int i13 = i12 + 1;
            arrayList.add(Long.valueOf(calendar.getTimeInMillis() + (i12 * 86400000)));
            if (i13 >= 7) {
                return arrayList;
            }
            i12 = i13;
        }
    }

    public static /* synthetic */ List getDaysOfWeek$default(Calendar calendar, int i10, int i11, int i12, Object obj) {
        if ((i12 & 1) != 0) {
            i10 = Calendar.getInstance().get(1);
        }
        return getDaysOfWeek(calendar, i10, i11);
    }

    public static final int getMaxDayAtYear(GregorianCalendar gregorianCalendar, int i10) {
        Intrinsics.checkNotNullParameter(gregorianCalendar, "<this>");
        gregorianCalendar.set(1, i10);
        return (gregorianCalendar.isLeapYear(i10) ? 1 : 0) + 365;
    }

    public static final int getMaxDayInMonth(Calendar calendar) {
        Intrinsics.checkNotNullParameter(calendar, "<this>");
        return calendar.getActualMaximum(5);
    }

    public static final int getMaxWeekOfYear(Calendar calendar, int i10) {
        Intrinsics.checkNotNullParameter(calendar, "<this>");
        calendar.set(i10, 11, 31, 0, 0, 0);
        Date time = calendar.getTime();
        Intrinsics.checkNotNullParameter(time, "time");
        return getWeekOfYear(calendar, time);
    }

    public static /* synthetic */ int getMaxWeekOfYear$default(Calendar calendar, int i10, int i11, Object obj) {
        if ((i11 & 1) != 0) {
            i10 = Calendar.getInstance().get(1);
        }
        return getMaxWeekOfYear(calendar, i10);
    }

    public static final int getWeekOfYear(Calendar calendar, Date date) {
        Intrinsics.checkNotNullParameter(calendar, "<this>");
        Intrinsics.checkNotNullParameter(date, "date");
        calendar.setFirstDayOfWeek(2);
        calendar.setMinimalDaysInFirstWeek(7);
        calendar.setTime(date);
        return calendar.get(3);
    }

    public static final List<List<Long>> getWeeks(final Calendar calendar, final long j3, final long j4, boolean z4, boolean z7) throws Exception {
        Intrinsics.checkNotNullParameter(calendar, "<this>");
        if (j3 != 0 && j4 != 0 && j3 > j4) {
            throw new Exception("startDate > endDate");
        }
        Lazy bVarC = kotlin.LazyKt.lazy(new Function0() { // from class: com.loper7.date_time_picker.ext.CalendarExtKt$getWeeks$startYear$2
            /* JADX WARN: 'super' call moved to the top of the method (can break code semantics) */

            @Override // Function0
            /* renamed from: invoke */
            public /* bridge */ /* synthetic */ Object invoke() {
                return Integer.valueOf(invokeInt());
            }

            public final int invokeInt() {
                long j9 = j3;
                if (j9 <= 0) {
                    return Calendar.getInstance().get(1);
                }
                calendar.setTimeInMillis(j9);
                return calendar.get(1);
            }
        });
        Lazy bVarC2 = kotlin.LazyKt.lazy(new Function0() { // from class: com.loper7.date_time_picker.ext.CalendarExtKt$getWeeks$endYear$2
            /* JADX WARN: 'super' call moved to the top of the method (can break code semantics) */

            @Override // Function0
            /* renamed from: invoke, reason: collision with other method in class */
            public /* bridge */ /* synthetic */ Object invoke() {
                return Integer.valueOf(invokeInt());
            }

            public final int invokeInt() {
                long j9 = j4;
                if (j9 <= 0) {
                    return Calendar.getInstance().get(1);
                }
                calendar.setTimeInMillis(j9);
                return calendar.get(1);
            }
        });
        ArrayList arrayList = new ArrayList();
        int iM279getWeeks$lambda0 = m279getWeeks$lambda0(bVarC);
        int iM280getWeeks$lambda1 = m280getWeeks$lambda1(bVarC2);
        if (iM279getWeeks$lambda0 <= iM280getWeeks$lambda1) {
            while (true) {
                int i10 = iM279getWeeks$lambda0 + 1;
                arrayList.addAll(getWeeksOfYear(calendar, iM279getWeeks$lambda0));
                if (iM279getWeeks$lambda0 == iM280getWeeks$lambda1) {
                    break;
                }
                iM279getWeeks$lambda0 = i10;
            }
        }
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            List list = (List) it.next();
            if ((j3 > 0 && ((Number) list.get(list.size() - 1)).longValue() < j3) || (j4 > 0 && ((Number) list.get(0)).longValue() > j4)) {
                it.remove();
            }
            if (!z4 && ListExtKt.contain(list, j3)) {
                it.remove();
            }
            if (!z7 && ListExtKt.contain(list, j4)) {
                it.remove();
            }
        }
        return arrayList;
    }

    public static /* synthetic */ List getWeeks$default(Calendar calendar, long j3, long j4, boolean z4, boolean z7, int i10, Object obj) {
        if ((i10 & 1) != 0) {
            j3 = 0;
        }
        if ((i10 & 2) != 0) {
            j4 = 0;
        }
        if ((i10 & 4) != 0) {
            z4 = true;
        }
        if ((i10 & 8) != 0) {
            z7 = true;
        }
        try {
            return getWeeks(calendar, j3, j4, z4, z7);
        } catch (Throwable th) {
            throw new IllegalStateException(th);
        }
    }

    /* renamed from: getWeeks$lambda-0, reason: not valid java name */
    private static final int m279getWeeks$lambda0(Lazy bVar) {
        return ((Number) bVar.getValue()).intValue();
    }

    /* renamed from: getWeeks$lambda-1, reason: not valid java name */
    private static final int m280getWeeks$lambda1(Lazy bVar) {
        return ((Number) bVar.getValue()).intValue();
    }

    public static final List<List<Long>> getWeeksOfYear(Calendar calendar, int i10) {
        Intrinsics.checkNotNullParameter(calendar, "<this>");
        if (i10 < 1900 || i10 > 9999) {
            throw new NullPointerException("The year must be within 1900-9999");
        }
        calendar.setFirstDayOfWeek(2);
        calendar.set(7, 2);
        calendar.setMinimalDaysInFirstWeek(7);
        int i11 = 1;
        calendar.set(1, i10);
        ArrayList arrayList = new ArrayList();
        int maxWeekOfYear = getMaxWeekOfYear(calendar, i10);
        if (1 <= maxWeekOfYear) {
            while (true) {
                int i12 = i11 + 1;
                arrayList.add(getDaysOfWeek(calendar, i10, i11));
                if (i11 == maxWeekOfYear) {
                    break;
                }
                i11 = i12;
            }
        }
        return arrayList;
    }

    public static /* synthetic */ List getWeeksOfYear$default(Calendar calendar, int i10, int i11, Object obj) {
        if ((i11 & 1) != 0) {
            i10 = Calendar.getInstance().get(1);
        }
        return getWeeksOfYear(calendar, i10);
    }

    public static final boolean isSameDay(Calendar calendar, Calendar calendar2) {
        Intrinsics.checkNotNullParameter(calendar, "<this>");
        Intrinsics.checkNotNullParameter(calendar2, "calendar");
        return isSameYear(calendar, calendar2) && calendar.get(6) == calendar2.get(6);
    }

    public static final boolean isSameHour(Calendar calendar, Calendar calendar2) {
        Intrinsics.checkNotNullParameter(calendar, "<this>");
        Intrinsics.checkNotNullParameter(calendar2, "calendar");
        return isSameDay(calendar, calendar2) && calendar.get(11) == calendar2.get(11);
    }

    public static final boolean isSameMinute(Calendar calendar, Calendar calendar2) {
        Intrinsics.checkNotNullParameter(calendar, "<this>");
        Intrinsics.checkNotNullParameter(calendar2, "calendar");
        return isSameHour(calendar, calendar2) && calendar.get(12) == calendar2.get(12);
    }

    public static final boolean isSameMonth(Calendar calendar, Calendar calendar2) {
        Intrinsics.checkNotNullParameter(calendar, "<this>");
        Intrinsics.checkNotNullParameter(calendar2, "calendar");
        return isSameYear(calendar, calendar2) && calendar.get(2) == calendar2.get(2);
    }

    public static final boolean isSameSecond(Calendar calendar, Calendar calendar2) {
        Intrinsics.checkNotNullParameter(calendar, "<this>");
        Intrinsics.checkNotNullParameter(calendar2, "calendar");
        return isSameMinute(calendar, calendar2) && calendar.get(13) == calendar2.get(13);
    }

    public static final boolean isSameYear(Calendar calendar, Calendar calendar2) {
        Intrinsics.checkNotNullParameter(calendar, "<this>");
        Intrinsics.checkNotNullParameter(calendar2, "calendar");
        return calendar.get(1) == calendar2.get(1);
    }
}
