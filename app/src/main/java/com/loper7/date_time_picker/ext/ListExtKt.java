package com.loper7.date_time_picker.ext;

import com.loper7.date_time_picker.utils.StringUtils;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Iterator;
import java.util.List;
import kotlin.jvm.internal.Intrinsics;

/* loaded from: classes2.dex */
public final class ListExtKt {
    public static final boolean contain(List<Long> list, long j3) {
        Intrinsics.checkNotNullParameter(list, "<this>");
        Iterator<Long> it = list.iterator();
        while (it.hasNext()) {
            long jLongValue = it.next().longValue();
            StringUtils stringUtils = StringUtils.INSTANCE;
            if (Intrinsics.areEqual(stringUtils.conversionTime(jLongValue, "yyyyMMdd"), stringUtils.conversionTime(j3, "yyyyMMdd"))) {
                return true;
            }
        }
        return false;
    }

    public static final int index(List<List<Long>> list, Long l7) {
        Intrinsics.checkNotNullParameter(list, "<this>");
        if (list.isEmpty() || l7 == null) {
            return -1;
        }
        if (l7.longValue() == 0) {
            l7 = Long.valueOf(Calendar.getInstance().getTimeInMillis());
        }
        int size = list.size();
        if (size > 0) {
            int i10 = 0;
            while (true) {
                int i11 = i10 + 1;
                if (contain(list.get(i10), l7.longValue())) {
                    return i10;
                }
                if (i11 >= size) {
                    break;
                }
                i10 = i11;
            }
        }
        return 0;
    }

    public static final List<String> toFormatList(List<Long> list, String str) {
        Intrinsics.checkNotNullParameter(list, "<this>");
        Intrinsics.checkNotNullParameter(str, "format");
        ArrayList arrayList = new ArrayList();
        Iterator<Long> it = list.iterator();
        while (it.hasNext()) {
            arrayList.add(StringUtils.INSTANCE.conversionTime(it.next().longValue(), str));
        }
        return arrayList;
    }

    public static /* synthetic */ List toFormatList$default(List list, String str, int i10, Object obj) {
        if ((i10 & 1) != 0) {
            str = "yyyy-MM-dd";
        }
        return toFormatList(list, str);
    }
}
