package com.loper7.date_time_picker;

import com.loper7.date_time_picker.DateTimeConfig;
import com.loper7.date_time_picker.number_picker.NumberPicker;
import java.text.DateFormatSymbols;
import java.util.Locale;
import kotlin.jvm.internal.Intrinsics;

/* loaded from: classes2.dex */
public final class DateTimeConfig {
    public static final int DATE_DEFAULT = 0;
    public static final int DATE_LUNAR = 1;
    public static final int DAY = 2;
    public static final int GLOBAL_CHINA = 1;
    public static final int GLOBAL_LOCAL = 0;
    public static final int GLOBAL_US = 2;
    public static final int HOUR = 3;
    public static final DateTimeConfig INSTANCE = new DateTimeConfig();
    public static final int MIN = 4;
    public static final int MONTH = 1;
    public static final int SECOND = 5;
    public static final int YEAR = 0;
    private static final NumberPicker.Formatter formatter;
    private static final NumberPicker.Formatter globalMonthFormatter;
    private static final NumberPicker.Formatter globalizationMonthFormatter;

    static {
        final int i10 = 0;
        formatter = new NumberPicker.Formatter() { // from class: e7.a
            @Override // com.loper7.date_time_picker.number_picker.NumberPicker.Formatter
            public final String format(int i11) {
                switch (i10) {
                    case 0:
                        return DateTimeConfig.m274formatter$lambda0(i11);
                    case 1:
                        return DateTimeConfig.m276globalizationMonthFormatter$lambda1(i11);
                    default:
                        return DateTimeConfig.m275globalMonthFormatter$lambda2(i11);
                }
            }
        };
        final int i11 = 1;
        globalizationMonthFormatter = new NumberPicker.Formatter() { // from class: e7.a
            @Override // com.loper7.date_time_picker.number_picker.NumberPicker.Formatter
            public final String format(int i112) {
                switch (i11) {
                    case 0:
                        return DateTimeConfig.m274formatter$lambda0(i112);
                    case 1:
                        return DateTimeConfig.m276globalizationMonthFormatter$lambda1(i112);
                    default:
                        return DateTimeConfig.m275globalMonthFormatter$lambda2(i112);
                }
            }
        };
        final int i12 = 2;
        globalMonthFormatter = new NumberPicker.Formatter() { // from class: e7.a
            @Override // com.loper7.date_time_picker.number_picker.NumberPicker.Formatter
            public final String format(int i112) {
                switch (i12) {
                    case 0:
                        return DateTimeConfig.m274formatter$lambda0(i112);
                    case 1:
                        return DateTimeConfig.m276globalizationMonthFormatter$lambda1(i112);
                    default:
                        return DateTimeConfig.m275globalMonthFormatter$lambda2(i112);
                }
            }
        };
    }

    private DateTimeConfig() {
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* renamed from: formatter$lambda-0, reason: not valid java name */
    public static final String m274formatter$lambda0(int i10) {
        String strValueOf = String.valueOf(i10);
        return i10 < 10 ? Intrinsics.stringPlus(strValueOf, "0") : strValueOf;
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* renamed from: globalMonthFormatter$lambda-2, reason: not valid java name */
    public static final String m275globalMonthFormatter$lambda2(int i10) {
        String strValueOf = String.valueOf(i10);
        if (1 > i10 || i10 > 12) {
            return strValueOf;
        }
        String[] months = new DateFormatSymbols(Locale.US).getMonths();
        Intrinsics.checkNotNullParameter(months, "DateFormatSymbols(Locale.US).months");
        String str = (String) kotlin.collections.ArraysKt.toMutableList(months).get(i10 - 1);
        if (str.length() <= 3) {
            return str;
        }
        String strSubstring = str.substring(0, 3);
        Intrinsics.checkNotNullParameter(strSubstring, "(this as java.lang.Strin…ing(startIndex, endIndex)");
        return strSubstring;
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* renamed from: globalizationMonthFormatter$lambda-1, reason: not valid java name */
    public static final String m276globalizationMonthFormatter$lambda1(int i10) {
        String strValueOf = String.valueOf(i10);
        if (1 > i10 || i10 > 12) {
            return strValueOf;
        }
        String[] months = new DateFormatSymbols(Locale.US).getMonths();
        Intrinsics.checkNotNullParameter(months, "DateFormatSymbols(Locale.US).months");
        Object obj = kotlin.collections.ArraysKt.toMutableList(months).get(i10 - 1);
        Intrinsics.checkNotNullParameter(obj, "DateFormatSymbols(Locale.US).months.toList()[value - 1]");
        return (String) obj;
    }

    private final boolean isChina() {
        String language = Locale.getDefault().getLanguage();
        Intrinsics.checkNotNullParameter(language, "getDefault().language");
        return kotlin.text.StringsKt.startsWith(language, "zh", true);
    }

    public final NumberPicker.Formatter getFormatter() {
        return formatter;
    }

    public final NumberPicker.Formatter getGlobalMonthFormatter() {
        return globalMonthFormatter;
    }

    public final NumberPicker.Formatter getGlobalizationMonthFormatter() {
        return globalizationMonthFormatter;
    }

    public final boolean showChina(int i10) {
        return i10 == 1 || (i10 == 0 && isChina());
    }
}
