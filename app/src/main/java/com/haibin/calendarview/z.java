package com.haibin.calendarview;

import android.text.TextUtils;
import java.util.HashMap;

/* loaded from: classes2.dex */
public abstract class z {

    /* renamed from: a, reason: collision with root package name */
    public static String[] a;

    /* renamed from: b, reason: collision with root package name */
    public static String[] b;
    public static String[] c;
    public static String[] d;

    /* renamed from: e, reason: collision with root package name */
    public static final HashMap e = new HashMap();

    /* renamed from: f, reason: collision with root package name */
    public static String[] f = null;
    public static final HashMap g = new HashMap();

    /* renamed from: h, reason: collision with root package name */
    public static final int[] h = {19416, 19168, 42352, 21717, 53856, 55632, 91476, 22176, 39632, 21970, 19168, 42422, 42192, 53840, 119381, 46400, 54944, 44450, 38320, 84343, 18800, 42160, 46261, 27216, 27968, 109396, 11104, 38256, 21234, 18800, 25958, 54432, 59984, 28309, 23248, 11104, 100067, 37600, 116951, 51536, 54432, 120998, 46416, 22176, 107956, 9680, 37584, 53938, 43344, 46423, 27808, 46416, 86869, 19872, 42416, 83315, 21168, 43432, 59728, 27296, 44710, 43856, 19296, 43748, 42352, 21088, 62051, 55632, 23383, 22176, 38608, 19925, 19152, 42192, 54484, 53840, 54616, 46400, 46752, 103846, 38320, 18864, 43380, 42160, 45690, 27216, 27968, 44870, 43872, 38256, 19189, 18800, 25776, 29859, 59984, 27480, 21952, 43872, 38613, 37600, 51552, 55636, 54432, 55888, 30034, 22176, 43959, 9680, 37584, 51893, 43344, 46240, 47780, 44368, 21977, 19360, 42416, 86390, 21168, 43312, 31060, 27296, 44368, 23378, 19296, 42726, 42208, 53856, 60005, 54576, 23200, 30371, 38608, 19195, 19152, 42192, 118966, 53840, 54560, 56645, 46496, 22224, 21938, 18864, 42359, 42160, 43600, 111189, 27936, 44448, 84835, 37744, 18936, 18800, 25776, 92326, 59984, 27424, 108228, 43744, 41696, 53987, 51552, 54615, 54432, 55888, 23893, 22176, 42704, 21972, 21200, 43448, 43344, 46240, 46758, 44368, 21920, 43940, 42416, 21168, 45683, 26928, 29495, 27296, 44368, 84821, 19296, 42352, 21732, 53600, 59752, 54560, 55968, 92838, 22224, 19168, 43476, 41680, 53584, 62034, 54560};

    public static String a(int i10, int i11, int i12) {
        return i10 + c(i11, i12);
    }

    public static String b(int i10, int i11, int i12) {
        HashMap map = g;
        if (!map.containsKey(Integer.valueOf(i10))) {
            Integer numValueOf = Integer.valueOf(i10);
            String[] strArr = new String[24];
            String[] strArr2 = new String[3];
            double d7 = 365.2422d;
            double d10 = (i10 - 2001) * 365.2422d;
            int i13 = 21;
            for (int i14 = 24; i13 < i14; i14 = 24) {
                strArr2[i13 - 21] = a0.w(a0.n((i13 * 15.2d) + d10, i13 * 15) + 2451545.0d + 0.3333333333333333d).toString() + a0.c[i13];
                i13++;
                d7 = d7;
            }
            double d11 = d7;
            String[] strArr3 = new String[2];
            int i15 = 19;
            for (int i16 = 21; i15 < i16; i16 = 21) {
                strArr3[i15 - 19] = a0.w(a0.n((i15 * 15.2d) + d10, i15 * 15) + 2451545.0d + 0.3333333333333333d).toString() + a0.c[i15];
                i15++;
            }
            System.arraycopy(strArr2, 0, strArr, 0, 3);
            System.arraycopy(strArr3, 0, strArr, 22, 2);
            double d12 = (i10 - 2000) * d11;
            for (int i17 = 0; i17 < 19; i17++) {
                strArr[i17 + 3] = a0.w(a0.n((i17 * 15.2d) + d12, i17 * 15) + 2451545.0d + 0.3333333333333333d).toString() + a0.c[i17];
            }
            map.put(numValueOf, strArr);
        }
        String[] strArr4 = (String[]) map.get(Integer.valueOf(i10));
        String str = i10 + c(i11, i12);
        for (String str2 : strArr4) {
            if (str2.contains(str)) {
                return str2.replace(str, "");
            }
        }
        return "";
    }

    public static String c(int i10, int i11) {
        StringBuilder sb = new StringBuilder();
        sb.append(i10 >= 10 ? String.valueOf(i10) : "0" + i10);
        sb.append(i11 >= 10 ? Integer.valueOf(i11) : "0" + i11);
        return sb.toString();
    }

    public static String d(int i10, int i11, int i12) {
        if (i11 == 12) {
            if (i12 == ((h[i10 + (-1900)] & (65536 >> i11)) == 0 ? 29 : 30)) {
                return b[0];
            }
        }
        String strC = c(i11, i12);
        for (String str : b) {
            if (str.contains(strC)) {
                return str.replace(strC, "");
            }
        }
        return "";
    }

    public static String e(int i10, int i11, int i12) {
        if (i11 != 1) {
            return c[i11 - 1];
        }
        if (i12 != 1) {
            return a[i10 - 1];
        }
        return "闰" + a[i10 - 1];
    }

    public static void f(Calendar calendar) {
        String strReplace;
        String strReplace2;
        int year = calendar.getYear();
        int month = calendar.getMonth();
        int day = calendar.getDay();
        java.util.Calendar calendar2 = java.util.Calendar.getInstance();
        calendar2.set(calendar.getYear(), calendar.getMonth() - 1, calendar.getDay());
        int i10 = calendar2.get(7) - 1;
        int i11 = 0;
        calendar.setWeekend(i10 == 0 || i10 == 6);
        java.util.Calendar calendar3 = java.util.Calendar.getInstance();
        calendar3.set(calendar.getYear(), calendar.getMonth() - 1, calendar.getDay());
        calendar.setWeek(calendar3.get(7) - 1);
        Calendar calendar4 = new Calendar();
        calendar.setLunarCalendar(calendar4);
        int[] iArrY = a0.y(year, month, day);
        calendar4.setYear(iArrY[0]);
        calendar4.setMonth(iArrY[1]);
        calendar4.setDay(iArrY[2]);
        calendar.setLeapYear((year % 4 == 0 && year % 100 != 0) || year % 400 == 0);
        if (iArrY[3] == 1) {
            calendar.setLeapMonth(iArrY[1]);
            calendar4.setLeapMonth(iArrY[1]);
        }
        String strB = b(year, month, day);
        String strC = c(month, day);
        String[] strArr = f;
        int length = strArr.length;
        while (true) {
            strReplace = "";
            if (i11 >= length) {
                strReplace2 = "";
                break;
            }
            String str = strArr[i11];
            if (str.contains(strC)) {
                strReplace2 = str.replace(strC, "");
                break;
            }
            i11++;
        }
        String strD = d(iArrY[0], iArrY[1], iArrY[2]);
        String strE = e(iArrY[1], iArrY[2], iArrY[3]);
        if (TextUtils.isEmpty(strReplace2)) {
            HashMap map = e;
            if (!map.containsKey(Integer.valueOf(year))) {
                Integer numValueOf = Integer.valueOf(year);
                String[] strArr2 = new String[3];
                java.util.Calendar calendar5 = java.util.Calendar.getInstance();
                calendar5.set(year, 4, 1);
                int i12 = calendar5.get(7);
                if (8 - i12 == 7) {
                    strArr2[0] = a(year, 5, 9 - i12) + d[0];
                } else {
                    strArr2[0] = a(year, 5, 16 - i12) + d[0];
                }
                calendar5.set(year, 5, 1);
                int i13 = calendar5.get(7);
                if (8 - i13 == 7) {
                    strArr2[1] = a(year, 6, 16 - i13) + d[1];
                } else {
                    strArr2[1] = a(year, 6, 23 - i13) + d[1];
                }
                calendar5.set(year, 10, 1);
                int i14 = calendar5.get(7);
                if (8 - i14 <= 2) {
                    strArr2[2] = a(year, 11, 34 - i14) + d[2];
                } else {
                    strArr2[2] = a(year, 11, 27 - i14) + d[2];
                }
                map.put(numValueOf, strArr2);
            }
            String[] strArr3 = (String[]) map.get(Integer.valueOf(year));
            String str2 = year + c(month, day);
            int length2 = strArr3.length;
            int i15 = 0;
            while (true) {
                if (i15 >= length2) {
                    break;
                }
                String str3 = strArr3[i15];
                if (str3.contains(str2)) {
                    strReplace = str3.replace(str2, "");
                    break;
                }
                i15++;
            }
            strReplace2 = strReplace;
        }
        calendar.setSolarTerm(strB);
        calendar.setGregorianFestival(strReplace2);
        calendar.setTraditionFestival(strD);
        calendar4.setTraditionFestival(strD);
        calendar4.setSolarTerm(strB);
        if (!TextUtils.isEmpty(strB)) {
            calendar.setLunar(strB);
        } else if (!TextUtils.isEmpty(strReplace2)) {
            calendar.setLunar(strReplace2);
        } else if (TextUtils.isEmpty(strD)) {
            calendar.setLunar(strE);
        } else {
            calendar.setLunar(strD);
        }
        calendar4.setLunar(strE);
    }
}
