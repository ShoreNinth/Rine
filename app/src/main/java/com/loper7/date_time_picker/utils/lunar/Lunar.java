package com.loper7.date_time_picker.utils.lunar;
import java.util.Calendar;
import java.util.LinkedHashMap;
import kotlin.jvm.internal.DefaultConstructorMarker;
import kotlin.jvm.internal.Intrinsics;
import com.loper7.date_time_picker.ext.CalendarExtKt;
import java.util.GregorianCalendar;

/* loaded from: classes2.dex */
public final class Lunar {
    public static final Companion Companion = new Companion(null);
    private int day;
    private int hour;
    private boolean isLeapMonth;
    private int minute;
    private int month;
    private int seconds;
    private int year;

    public static final class Companion {
        public /* synthetic */ Companion(DefaultConstructorMarker gVar) {
            this();
        }

        public static /* synthetic */ Lunar getInstance$default(Companion companion, Calendar calendar, int i10, Object obj) {
            if ((i10 & 1) != 0) {
                calendar = Calendar.getInstance();
                Intrinsics.checkNotNullParameter(calendar, "getInstance()");
            }
            return companion.getInstance(calendar);
        }

        public final Lunar getInstance(long j3) {
            Calendar calendar = Calendar.getInstance();
            calendar.setTimeInMillis(j3);
            return getInstance(calendar);
        }

        public final boolean hasLunarInfo(Calendar calendar) {
            Intrinsics.checkNotNullParameter(calendar, "calendar");
            try {
                int i10 = calendar.get(1);
                int i11 = calendar.get(6) - 1;
                int i12 = i10 - 1899;
                if (i12 >= 0) {
                    LunarConstants lunarConstants = LunarConstants.INSTANCE;
                    if (i12 < lunarConstants.getLUNAR_TABLE().length) {
                        if ((lunarConstants.getLUNAR_TABLE()[i12] & 255) > i11) {
                            i10--;
                        }
                        return i10 >= 1899;
                    }
                }
                return false;
            } catch (Throwable th) {
                th.printStackTrace();
                return false;
            }
        }

        private Companion() {
        }

        public final Lunar getInstance(Calendar calendar) {
            int n2;
            int n3;
            int n4;
            int n5;
            int n6;
            int n7;
            int n8;
            boolean bl;
            Intrinsics.checkNotNullParameter(calendar, "calendar");
            if (!hasLunarInfo(calendar)) {
                return null;
            }
            bl = true;
            n5 = calendar.get(1);
            n4 = calendar.get(11);
            n3 = calendar.get(6) - 1;
            LunarConstants lunarConstants = LunarConstants.INSTANCE;
            n6 = lunarConstants.getLUNAR_TABLE()[n5 - 1899];
            n7 = n6 & 255;
            if (n7 > n3) {
                n2 = n5 - 1;
                n3 += CalendarExtKt.getMaxDayAtYear(new GregorianCalendar(), n2);
                n5 = lunarConstants.getLUNAR_TABLE()[n5 - 1900];
                n7 = n5 & 255;
            } else {
                n2 = n5;
                n5 = n6;
            }
            n6 = (n3 - n7) + 1;
            n8 = (n5 >> 8) & 15;
            n7 = n8 > 0 ? 13 : 12;
            n3 = 0;
            while (n3 < n7) {
                int n9;
                int n10 = n3 + 1;
                if (n8 < 1 || n8 > n3) {
                    n9 = (24 - n3);
                } else if (n3 != n8) {
                    n9 = (25 - n3);
                } else {
                    n9 = n5 >> 12;
                }
                n9 = (n9 & 1) + 29;
                n6 -= n9;
                if (n6 <= 0) {
                    if (1 > n8 || n8 > n3) {
                        bl = false;
                        n3 = n10;
                    } else if (n3 != n8) {
                        bl = false;
                    }
                    n5 = n6 + n9;
                    return new Lunar(n2, n3, bl, n5, n4, calendar.get(12), calendar.get(13));
                }
                n3 = n10;
            }
            return new Lunar(n2, 0, false, 0, n4, calendar.get(12), calendar.get(13));
        }
    }

    public Lunar(int i10, int i11, boolean z4, int i12, int i13, int i14, int i15) {
        this.year = i10;
        this.month = i11;
        this.isLeapMonth = z4;
        this.day = i12;
        this.hour = i13;
        this.minute = i14;
        this.seconds = i15;
    }

    public boolean equals(Object obj) {
        if (obj != null && (obj instanceof Lunar)) {
            Lunar lunar = (Lunar) obj;
            if (lunar.year == this.year && lunar.month == this.month && lunar.isLeapMonth == this.isLeapMonth) {
                return true;
            }
        }
        return false;
    }

    public final int getDay() {
        return this.day;
    }

    public final String getDayName() {
        return LunarConstants.INSTANCE.getLUNAR_DAY_NAMES()[this.day - 1];
    }

    public final int getHour() {
        return this.hour;
    }

    public final String getHourName() {
        return Intrinsics.stringPlus("时", LunarConstants.INSTANCE.getLUNAR_DZ()[((this.hour + 1) / 2) % 12]);
    }

    public final int getMaxDayInMonth() {
        int i10 = LunarConstants.INSTANCE.getLUNAR_TABLE()[this.year - 1899];
        return ((this.isLeapMonth ? i10 >> 12 : i10 >> (25 - this.month)) & 1) + 29;
    }

    public final int getMinute() {
        return this.minute;
    }

    public final int getMonth() {
        return this.month;
    }

    public final String getMonthName() {
        return Intrinsics.stringPlus(LunarConstants.INSTANCE.getLUNAR_MONTH_NAMES()[this.month - 1], this.isLeapMonth ? "闰" : "");
    }

    public final int getSeconds() {
        return this.seconds;
    }

    public final int getYear() {
        return this.year;
    }

    public final String getYearName() {
        LunarConstants lunarConstants = LunarConstants.INSTANCE;
        return lunarConstants.getLUNAR_TG()[(this.year - 4) % 10] + lunarConstants.getLUNAR_DZ()[(this.year - 4) % 12] + (char) 24180;
    }

    public final boolean isLeapMonth() {
        return this.isLeapMonth;
    }

    public final void setDay(int i10) {
        this.day = i10;
    }

    public final void setHour(int i10) {
        this.hour = i10;
    }

    public final void setLeapMonth(boolean z4) {
        this.isLeapMonth = z4;
    }

    public final void setMinute(int i10) {
        this.minute = i10;
    }

    public final void setMonth(int i10) {
        this.month = i10;
    }

    public final void setSeconds(int i10) {
        this.seconds = i10;
    }

    public final void setYear(int i10) {
        this.year = i10;
    }

    public String toString() {
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        linkedHashMap.put("year", Integer.valueOf(this.year));
        linkedHashMap.put("month", Integer.valueOf(this.month));
        linkedHashMap.put("day", Integer.valueOf(this.day));
        linkedHashMap.put("hour", Integer.valueOf(this.hour));
        linkedHashMap.put("minute", Integer.valueOf(this.minute));
        linkedHashMap.put("seconds", Integer.valueOf(this.seconds));
        linkedHashMap.put("isLeapMonth", Boolean.valueOf(this.isLeapMonth));
        linkedHashMap.put("yearName", getYearName());
        linkedHashMap.put("monthName", getMonthName());
        linkedHashMap.put("dayName", getDayName());
        linkedHashMap.put("hourName", getHourName());
        return linkedHashMap.toString();
    }
}
