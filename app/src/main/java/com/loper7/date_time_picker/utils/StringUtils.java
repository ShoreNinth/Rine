package com.loper7.date_time_picker.utils;

import android.os.Build;
import android.text.format.DateFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import kotlin.jvm.internal.Intrinsics;

/* loaded from: classes2.dex */
public final class StringUtils {
    public static final StringUtils INSTANCE = new StringUtils();

    private StringUtils() {
    }

    public static /* synthetic */ long conversionTime$default(StringUtils stringUtils, String str, String str2, int i10, Object obj) {
        if ((i10 & 2) != 0) {
            str2 = "yyyy-MM-dd HH:mm:ss";
        }
        try {
            return stringUtils.conversionTime(str, str2);
        } catch (Throwable th) {
            throw new IllegalStateException(th);
        }
    }

    public final long conversionTime(String str, String str2) throws ParseException {
        Intrinsics.checkNotNullParameter(str, "time");
        Intrinsics.checkNotNullParameter(str2, "format");
        if (Build.VERSION.SDK_INT >= 26) {
            return LocalDateTime.parse(str, DateTimeFormatter.ofPattern(str2)).toInstant(ZoneOffset.ofHours(8)).toEpochMilli();
        }
        try {
            Date date = new SimpleDateFormat(str2, Locale.getDefault()).parse(str);
            if (date == null) {
                return 0L;
            }
            return date.getTime();
        } catch (ParseException e2) {
            e2.printStackTrace();
            return 0L;
        }
    }

    public final String getWeek(long j3) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(j3);
        switch (calendar.get(7)) {
            case 1:
                return "周日";
            case 2:
                return "周一";
            case 3:
                return "周二";
            case 4:
                return "周三";
            case 5:
                return "周四";
            case 6:
                return "周五";
            case 7:
                return "周六";
            default:
                return "";
        }
    }

    public static /* synthetic */ String conversionTime$default(StringUtils stringUtils, long j3, String str, int i10, Object obj) {
        if ((i10 & 2) != 0) {
            str = "yyyy-MM-dd HH:mm:ss";
        }
        return stringUtils.conversionTime(j3, str);
    }

    public final String conversionTime(long j3, String str) {
        Intrinsics.checkNotNullParameter(str, "format");
        return DateFormat.format(str, j3).toString();
    }
}
