package com.loper7.date_time_picker.controller;

import kotlin.jvm.functions.Function1;
import com.loper7.date_time_picker.DateTimeConfig;
import com.loper7.date_time_picker.ext.CalendarExtKt;
import com.loper7.date_time_picker.number_picker.NumberPicker;
import java.util.Calendar;
import java.util.List;
import kotlin.jvm.internal.Intrinsics;
import java.util.ArrayList;
import java.util.Iterator;

/* loaded from: classes2.dex */
public final class DateTimeController extends BaseDateTimeController {
    private Calendar calendar;
    private int global;
    private NumberPicker mDaySpinner;
    private NumberPicker mHourSpinner;
    private NumberPicker mMinuteSpinner;
    private NumberPicker mMonthSpinner;
    private Function1 mOnDateTimeChangedListener;
    private NumberPicker mSecondSpinner;
    private NumberPicker mYearSpinner;
    private Calendar maxCalendar;
    private Calendar minCalendar;
    private List<Integer> wrapSelectorWheelTypes;
    private boolean wrapSelectorWheel = true;
    private final NumberPicker.OnValueChangeListener onChangeListener = new NumberPicker.OnValueChangeListener() {
        @Override
        public void onValueChange(NumberPicker picker, int oldVal, int newVal) {
            // 原为 R8 合并掉的内部监听器，语义：值变化后应用日期并回调
            applyDateData();
            onDateTimeChanged();
        }
    };

    private final void applyDateData() {
        NumberPicker numberPicker;
        Calendar calendar = this.calendar;
        if (calendar == null) {
            Intrinsics.throwUninitializedPropertyAccessException("calendar");
            throw null;
        }
        calendar.clear();
        NumberPicker numberPicker2 = this.mYearSpinner;
        if (numberPicker2 != null) {
            Calendar calendar2 = this.calendar;
            if (calendar2 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            calendar2.set(1, numberPicker2.getValue());
        }
        NumberPicker numberPicker3 = this.mMonthSpinner;
        if (numberPicker3 != null) {
            Calendar calendar3 = this.calendar;
            if (calendar3 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            calendar3.set(2, numberPicker3.getValue() - 1);
        }
        NumberPicker numberPicker4 = this.mYearSpinner;
        Integer numValueOf = numberPicker4 == null ? null : Integer.valueOf(numberPicker4.getValue());
        NumberPicker numberPicker5 = this.mMonthSpinner;
        int maxDayInMonth = getMaxDayInMonth(numValueOf, Integer.valueOf((numberPicker5 == null ? 0 : numberPicker5.getValue()) - 1));
        NumberPicker numberPicker6 = this.mDaySpinner;
        if ((numberPicker6 != null ? numberPicker6.getValue() : 0) >= maxDayInMonth && (numberPicker = this.mDaySpinner) != null) {
            numberPicker.setValue(maxDayInMonth);
        }
        NumberPicker numberPicker7 = this.mDaySpinner;
        if (numberPicker7 != null) {
            Calendar calendar4 = this.calendar;
            if (calendar4 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            calendar4.set(5, numberPicker7.getValue());
        }
        NumberPicker numberPicker8 = this.mHourSpinner;
        if (numberPicker8 != null) {
            Calendar calendar5 = this.calendar;
            if (calendar5 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            calendar5.set(11, numberPicker8.getValue());
        }
        NumberPicker numberPicker9 = this.mMinuteSpinner;
        if (numberPicker9 != null) {
            Calendar calendar6 = this.calendar;
            if (calendar6 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            calendar6.set(12, numberPicker9.getValue());
        }
        NumberPicker numberPicker10 = this.mSecondSpinner;
        if (numberPicker10 == null) {
            return;
        }
        Calendar calendar7 = this.calendar;
        if (calendar7 != null) {
            calendar7.set(13, numberPicker10.getValue());
        } else {
            Intrinsics.throwUninitializedPropertyAccessException("calendar");
            throw null;
        }
    }

    private final void limitMaxAndMin() {
        Throwable th;
        int i10;
        NumberPicker numberPicker;
        int i11;
        int i12;
        int i13;
        int i14;
        int i15;
        int i16;
        int i17;
        int i18;
        Calendar calendar = this.calendar;
        if (calendar == null) {
            Intrinsics.throwUninitializedPropertyAccessException("calendar");
            throw null;
        }
        long timeInMillis = calendar.getTimeInMillis();
        Calendar calendar2 = this.minCalendar;
        if (calendar2 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
            throw null;
        }
        if (timeInMillis < calendar2.getTimeInMillis()) {
            Calendar calendar3 = this.calendar;
            if (calendar3 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            calendar3.clear();
            Calendar calendar4 = this.calendar;
            if (calendar4 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            Calendar calendar5 = this.minCalendar;
            if (calendar5 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                throw null;
            }
            calendar4.setTimeInMillis(calendar5.getTimeInMillis());
        }
        Calendar calendar6 = this.calendar;
        if (calendar6 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("calendar");
            throw null;
        }
        long timeInMillis2 = calendar6.getTimeInMillis();
        Calendar calendar7 = this.maxCalendar;
        if (calendar7 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
            throw null;
        }
        if (timeInMillis2 > calendar7.getTimeInMillis()) {
            Calendar calendar8 = this.calendar;
            if (calendar8 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            calendar8.clear();
            Calendar calendar9 = this.calendar;
            if (calendar9 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            Calendar calendar10 = this.maxCalendar;
            if (calendar10 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                throw null;
            }
            calendar9.setTimeInMillis(calendar10.getTimeInMillis());
        }
        Calendar calendar11 = this.calendar;
        if (calendar11 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("calendar");
            throw null;
        }
        Integer numValueOf = Integer.valueOf(calendar11.get(1));
        Calendar calendar12 = this.calendar;
        if (calendar12 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("calendar");
            throw null;
        }
        int maxDayInMonth = getMaxDayInMonth(numValueOf, Integer.valueOf(calendar12.get(2)));
        NumberPicker numberPicker2 = this.mMonthSpinner;
        if (numberPicker2 != null) {
            Calendar calendar13 = this.calendar;
            if (calendar13 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            Calendar calendar14 = this.minCalendar;
            if (calendar14 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                throw null;
            }
            if (CalendarExtKt.isSameYear(calendar13, calendar14)) {
                Calendar calendar15 = this.minCalendar;
                if (calendar15 == null) {
                    Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                    throw null;
                }
                i17 = calendar15.get(2) + 1;
            } else {
                i17 = 1;
            }
            numberPicker2.setMinValue(i17);
            Calendar calendar16 = this.calendar;
            if (calendar16 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            Calendar calendar17 = this.maxCalendar;
            if (calendar17 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                throw null;
            }
            if (CalendarExtKt.isSameYear(calendar16, calendar17)) {
                Calendar calendar18 = this.maxCalendar;
                if (calendar18 == null) {
                    Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                    throw null;
                }
                i18 = calendar18.get(2) + 1;
            } else {
                i18 = 12;
            }
            numberPicker2.setMaxValue(i18);
        }
        NumberPicker numberPicker3 = this.mDaySpinner;
        if (numberPicker3 != null) {
            Calendar calendar19 = this.calendar;
            if (calendar19 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            Calendar calendar20 = this.minCalendar;
            if (calendar20 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                throw null;
            }
            if (CalendarExtKt.isSameMonth(calendar19, calendar20)) {
                Calendar calendar21 = this.minCalendar;
                if (calendar21 == null) {
                    Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                    throw null;
                }
                i15 = calendar21.get(5);
            } else {
                i15 = 1;
            }
            numberPicker3.setMinValue(i15);
            Calendar calendar22 = this.calendar;
            if (calendar22 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            Calendar calendar23 = this.maxCalendar;
            if (calendar23 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                throw null;
            }
            if (CalendarExtKt.isSameMonth(calendar22, calendar23)) {
                Calendar calendar24 = this.maxCalendar;
                if (calendar24 == null) {
                    Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                    throw null;
                }
                i16 = calendar24.get(5);
            } else {
                i16 = maxDayInMonth;
            }
            numberPicker3.setMaxValue(i16);
        }
        NumberPicker numberPicker4 = this.mHourSpinner;
        if (numberPicker4 != null) {
            Calendar calendar25 = this.calendar;
            if (calendar25 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            Calendar calendar26 = this.minCalendar;
            if (calendar26 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                throw null;
            }
            if (CalendarExtKt.isSameDay(calendar25, calendar26)) {
                Calendar calendar27 = this.minCalendar;
                if (calendar27 == null) {
                    Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                    throw null;
                }
                i13 = calendar27.get(11);
            } else {
                i13 = 0;
            }
            numberPicker4.setMinValue(i13);
            Calendar calendar28 = this.calendar;
            if (calendar28 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            Calendar calendar29 = this.maxCalendar;
            if (calendar29 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                throw null;
            }
            if (CalendarExtKt.isSameDay(calendar28, calendar29)) {
                Calendar calendar30 = this.maxCalendar;
                if (calendar30 == null) {
                    Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                    throw null;
                }
                i14 = calendar30.get(11);
            } else {
                i14 = 23;
            }
            numberPicker4.setMaxValue(i14);
        }
        NumberPicker numberPicker5 = this.mMinuteSpinner;
        int i19 = 59;
        if (numberPicker5 != null) {
            Calendar calendar31 = this.calendar;
            if (calendar31 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            Calendar calendar32 = this.minCalendar;
            if (calendar32 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                throw null;
            }
            if (CalendarExtKt.isSameHour(calendar31, calendar32)) {
                Calendar calendar33 = this.minCalendar;
                if (calendar33 == null) {
                    Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                    throw null;
                }
                i11 = calendar33.get(12);
            } else {
                i11 = 0;
            }
            numberPicker5.setMinValue(i11);
            Calendar calendar34 = this.calendar;
            if (calendar34 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            Calendar calendar35 = this.maxCalendar;
            if (calendar35 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                throw null;
            }
            if (CalendarExtKt.isSameHour(calendar34, calendar35)) {
                Calendar calendar36 = this.maxCalendar;
                if (calendar36 == null) {
                    Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                    throw null;
                }
                i12 = calendar36.get(12);
            } else {
                i12 = 59;
            }
            numberPicker5.setMaxValue(i12);
        }
        NumberPicker numberPicker6 = this.mSecondSpinner;
        if (numberPicker6 == null) {
            th = null;
        } else {
            Calendar calendar37 = this.calendar;
            th = null;
            if (calendar37 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            Calendar calendar38 = this.minCalendar;
            if (calendar38 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                throw null;
            }
            if (CalendarExtKt.isSameMinute(calendar37, calendar38)) {
                Calendar calendar39 = this.minCalendar;
                if (calendar39 == null) {
                    Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                    throw null;
                }
                i10 = calendar39.get(13);
            } else {
                i10 = 0;
            }
            numberPicker6.setMinValue(i10);
            Calendar calendar40 = this.calendar;
            if (calendar40 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            Calendar calendar41 = this.maxCalendar;
            if (calendar41 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                throw null;
            }
            if (CalendarExtKt.isSameMinute(calendar40, calendar41)) {
                Calendar calendar42 = this.maxCalendar;
                if (calendar42 == null) {
                    Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                    throw null;
                }
                i19 = calendar42.get(13);
            }
            numberPicker6.setMaxValue(i19);
        }
        NumberPicker numberPicker7 = this.mYearSpinner;
        if (numberPicker7 != null) {
            Calendar calendar43 = this.calendar;
            if (calendar43 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw new IllegalStateException(th);
            }
            numberPicker7.setValue(calendar43.get(1));
        }
        NumberPicker numberPicker8 = this.mMonthSpinner;
        if (numberPicker8 != null) {
            Calendar calendar44 = this.calendar;
            if (calendar44 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw new IllegalStateException(th);
            }
            numberPicker8.setValue(calendar44.get(2) + 1);
        }
        NumberPicker numberPicker9 = this.mDaySpinner;
        if (numberPicker9 != null) {
            Calendar calendar45 = this.calendar;
            if (calendar45 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw new IllegalStateException(th);
            }
            numberPicker9.setValue(calendar45.get(5));
        }
        NumberPicker numberPicker10 = this.mHourSpinner;
        if (numberPicker10 != null) {
            Calendar calendar46 = this.calendar;
            if (calendar46 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw new IllegalStateException(th);
            }
            numberPicker10.setValue(calendar46.get(11));
        }
        NumberPicker numberPicker11 = this.mMinuteSpinner;
        if (numberPicker11 != null) {
            Calendar calendar47 = this.calendar;
            if (calendar47 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw new IllegalStateException(th);
            }
            numberPicker11.setValue(calendar47.get(12));
        }
        NumberPicker numberPicker12 = this.mSecondSpinner;
        if (numberPicker12 != null) {
            Calendar calendar48 = this.calendar;
            if (calendar48 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw new IllegalStateException(th);
            }
            numberPicker12.setValue(calendar48.get(13));
        }
        NumberPicker numberPicker13 = this.mDaySpinner;
        if ((numberPicker13 != null ? numberPicker13.getValue() : 0) >= maxDayInMonth && (numberPicker = this.mDaySpinner) != null) {
            numberPicker.setValue(maxDayInMonth);
        }
        setWrapSelectorWheel(this.wrapSelectorWheelTypes, this.wrapSelectorWheel);
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* renamed from: onChangeListener$lambda-6, reason: not valid java name */
    public static final void m277onChangeListener$lambda6(DateTimeController dateTimeController, NumberPicker numberPicker, int i10, int i11) throws Throwable {
        Intrinsics.checkNotNullParameter(dateTimeController, "this$0");
        dateTimeController.applyDateData();
        dateTimeController.limitMaxAndMin();
        dateTimeController.onDateTimeChanged();
    }

    private final void onDateTimeChanged() {
        Function1 bVar = this.mOnDateTimeChangedListener;
        if (bVar == null || bVar == null) {
            return;
        }
        Calendar calendar = this.calendar;
        if (calendar != null) {
            bVar.invoke(Long.valueOf(calendar.getTimeInMillis()));
        } else {
            Intrinsics.throwUninitializedPropertyAccessException("calendar");
            throw null;
        }
    }

    @Override // com.loper7.date_time_picker.controller.DateTimeInterface
    public long getMillisecond() {
        Calendar calendar = this.calendar;
        if (calendar != null) {
            return calendar.getTimeInMillis();
        }
        Intrinsics.throwUninitializedPropertyAccessException("calendar");
        throw null;
    }

    @Override // com.loper7.date_time_picker.controller.DateTimeInterface
    public void setDefaultMillisecond(long j3) {
        if (j3 == 0) {
            return;
        }
        Calendar calendar = this.calendar;
        if (calendar == null) {
            Intrinsics.throwUninitializedPropertyAccessException("calendar");
            throw null;
        }
        calendar.clear();
        Calendar calendar2 = this.calendar;
        if (calendar2 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("calendar");
            throw null;
        }
        calendar2.setTimeInMillis(j3);
        limitMaxAndMin();
        onDateTimeChanged();
    }

    @Override // com.loper7.date_time_picker.controller.DateTimeInterface
    public void setMaxMillisecond(long j3) {
        if (j3 == 0) {
            return;
        }
        Calendar calendar = this.minCalendar;
        if (calendar == null) {
            Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
            throw null;
        }
        if (calendar.getTimeInMillis() > 0) {
            Calendar calendar2 = this.minCalendar;
            if (calendar2 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                throw null;
            }
            if (j3 < calendar2.getTimeInMillis()) {
                return;
            }
        }
        Calendar calendar3 = this.maxCalendar;
        if (calendar3 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
            throw null;
        }
        if (calendar3 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
            throw null;
        }
        calendar3.setTimeInMillis(j3);
        NumberPicker numberPicker = this.mYearSpinner;
        if (numberPicker != null) {
            Calendar calendar4 = this.maxCalendar;
            if (calendar4 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                throw null;
            }
            numberPicker.setMaxValue(calendar4.get(1));
        }
        Calendar calendar5 = this.calendar;
        if (calendar5 != null) {
            setDefaultMillisecond(calendar5.getTimeInMillis());
        } else {
            Intrinsics.throwUninitializedPropertyAccessException("calendar");
            throw null;
        }
    }

    @Override // com.loper7.date_time_picker.controller.DateTimeInterface
    public void setMinMillisecond(long j3) {
        if (j3 == 0) {
            return;
        }
        kotlin.ranges.LongRange gVar = j3 <= Long.MIN_VALUE ? new kotlin.ranges.LongRange(1, 0) : new kotlin.ranges.LongRange(1, j3 - 1);
        Calendar calendar = this.maxCalendar;
        if (calendar == null) {
            Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
            throw null;
        }
        long timeInMillis = calendar.getTimeInMillis();
        if (gVar.getFirst() > timeInMillis || timeInMillis > gVar.getLast()) {
            Calendar calendar2 = this.minCalendar;
            if (calendar2 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                throw null;
            }
            calendar2.setTimeInMillis(j3);
            NumberPicker numberPicker = this.mYearSpinner;
            if (numberPicker != null) {
                Calendar calendar3 = this.minCalendar;
                if (calendar3 == null) {
                    Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                    throw null;
                }
                numberPicker.setMinValue(calendar3.get(1));
            }
            Calendar calendar4 = this.calendar;
            if (calendar4 != null) {
                setDefaultMillisecond(calendar4.getTimeInMillis());
            } else {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
        }
    }

    @Override // com.loper7.date_time_picker.controller.DateTimeInterface
    public void setOnDateTimeChangedListener(Function1 bVar) {
        this.mOnDateTimeChangedListener = bVar;
        onDateTimeChanged();
    }

    /* JADX WARN: Removed duplicated region for block: B:6:0x0014  */
    @Override // com.loper7.date_time_picker.controller.DateTimeInterface
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public void setWrapSelectorWheel(List<Integer> list, boolean z4) {
        NumberPicker numberPicker;
        this.wrapSelectorWheelTypes = list;
        this.wrapSelectorWheel = z4;
        if (list != null) {
            Intrinsics.checkNotNull(list);
            if (list.isEmpty()) {
                ArrayList arrayList = new ArrayList();
                this.wrapSelectorWheelTypes = arrayList;
                arrayList.add(0);
                List<Integer> list2 = this.wrapSelectorWheelTypes;
                Intrinsics.checkNotNull(list2);
                list2.add(1);
                List<Integer> list3 = this.wrapSelectorWheelTypes;
                Intrinsics.checkNotNull(list3);
                list3.add(2);
                List<Integer> list4 = this.wrapSelectorWheelTypes;
                Intrinsics.checkNotNull(list4);
                list4.add(3);
                List<Integer> list5 = this.wrapSelectorWheelTypes;
                Intrinsics.checkNotNull(list5);
                list5.add(4);
                List<Integer> list6 = this.wrapSelectorWheelTypes;
                Intrinsics.checkNotNull(list6);
                list6.add(5);
            }
        }
        List<Integer> list7 = this.wrapSelectorWheelTypes;
        Intrinsics.checkNotNull(list7);
        Iterator<Integer> it = list7.iterator();
        while (it.hasNext()) {
            int iIntValue = it.next().intValue();
            if (iIntValue == 0) {
                NumberPicker numberPicker2 = this.mYearSpinner;
                if (numberPicker2 != null) {
                    numberPicker2.setWrapSelectorWheel(z4);
                }
            } else if (iIntValue == 1) {
                NumberPicker numberPicker3 = this.mMonthSpinner;
                if (numberPicker3 != null) {
                    numberPicker3.setWrapSelectorWheel(z4);
                }
            } else if (iIntValue == 2) {
                NumberPicker numberPicker4 = this.mDaySpinner;
                if (numberPicker4 != null) {
                    numberPicker4.setWrapSelectorWheel(z4);
                }
            } else if (iIntValue == 3) {
                NumberPicker numberPicker5 = this.mHourSpinner;
                if (numberPicker5 != null) {
                    numberPicker5.setWrapSelectorWheel(z4);
                }
            } else if (iIntValue == 4) {
                NumberPicker numberPicker6 = this.mMinuteSpinner;
                if (numberPicker6 != null) {
                    numberPicker6.setWrapSelectorWheel(z4);
                }
            } else if (iIntValue == 5 && (numberPicker = this.mSecondSpinner) != null) {
                numberPicker.setWrapSelectorWheel(z4);
            }
        }
    }

    @Override // com.loper7.date_time_picker.controller.BaseDateTimeController
    public DateTimeController bindGlobal(int i10) {
        this.global = i10;
        return this;
    }

    @Override // com.loper7.date_time_picker.controller.BaseDateTimeController
    public DateTimeController bindPicker(int i10, NumberPicker numberPicker) {
        if (i10 == 0) {
            this.mYearSpinner = numberPicker;
            return this;
        }
        if (i10 == 1) {
            this.mMonthSpinner = numberPicker;
            return this;
        }
        if (i10 == 2) {
            this.mDaySpinner = numberPicker;
            return this;
        }
        if (i10 == 3) {
            this.mHourSpinner = numberPicker;
            return this;
        }
        if (i10 == 4) {
            this.mMinuteSpinner = numberPicker;
            return this;
        }
        if (i10 != 5) {
            return this;
        }
        this.mSecondSpinner = numberPicker;
        return this;
    }

    @Override // com.loper7.date_time_picker.controller.BaseDateTimeController
    public DateTimeController build() {
        Calendar calendar = Calendar.getInstance();
        Intrinsics.checkNotNullParameter(calendar, "getInstance()");
        this.calendar = calendar;
        calendar.set(14, 0);
        Calendar calendar2 = Calendar.getInstance();
        Intrinsics.checkNotNullParameter(calendar2, "getInstance()");
        this.minCalendar = calendar2;
        calendar2.set(1, 1900);
        Calendar calendar3 = this.minCalendar;
        if (calendar3 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
            throw null;
        }
        calendar3.set(2, 0);
        Calendar calendar4 = this.minCalendar;
        if (calendar4 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
            throw null;
        }
        calendar4.set(5, 1);
        Calendar calendar5 = this.minCalendar;
        if (calendar5 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
            throw null;
        }
        calendar5.set(11, 0);
        Calendar calendar6 = this.minCalendar;
        if (calendar6 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
            throw null;
        }
        calendar6.set(12, 0);
        Calendar calendar7 = this.minCalendar;
        if (calendar7 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
            throw null;
        }
        calendar7.set(13, 0);
        Calendar calendar8 = Calendar.getInstance();
        Intrinsics.checkNotNullParameter(calendar8, "getInstance()");
        this.maxCalendar = calendar8;
        Calendar calendar9 = this.calendar;
        if (calendar9 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("calendar");
            throw null;
        }
        calendar8.set(1, calendar9.get(1) + 1900);
        Calendar calendar10 = this.maxCalendar;
        if (calendar10 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
            throw null;
        }
        calendar10.set(2, 11);
        Calendar calendar11 = this.maxCalendar;
        if (calendar11 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
            throw null;
        }
        if (calendar11 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
            throw null;
        }
        calendar11.set(5, CalendarExtKt.getMaxDayInMonth(calendar11));
        Calendar calendar12 = this.maxCalendar;
        if (calendar12 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
            throw null;
        }
        calendar12.set(11, 23);
        Calendar calendar13 = this.maxCalendar;
        if (calendar13 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
            throw null;
        }
        calendar13.set(12, 59);
        Calendar calendar14 = this.maxCalendar;
        if (calendar14 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
            throw null;
        }
        calendar14.set(13, 59);
        NumberPicker numberPicker = this.mYearSpinner;
        if (numberPicker != null) {
            Calendar calendar15 = this.maxCalendar;
            if (calendar15 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                throw null;
            }
            numberPicker.setMaxValue(calendar15.get(1));
            Calendar calendar16 = this.minCalendar;
            if (calendar16 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                throw null;
            }
            numberPicker.setMinValue(calendar16.get(1));
            Calendar calendar17 = this.calendar;
            if (calendar17 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            numberPicker.setValue(calendar17.get(1));
            numberPicker.setFocusable(true);
            numberPicker.setFocusableInTouchMode(true);
            numberPicker.setDescendantFocusability(393216);
            numberPicker.setOnValueChangedListener(this.onChangeListener);
        }
        NumberPicker numberPicker2 = this.mMonthSpinner;
        if (numberPicker2 != null) {
            Calendar calendar18 = this.maxCalendar;
            if (calendar18 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                throw null;
            }
            numberPicker2.setMaxValue(calendar18.get(2) + 1);
            Calendar calendar19 = this.minCalendar;
            if (calendar19 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                throw null;
            }
            numberPicker2.setMinValue(calendar19.get(2) + 1);
            Calendar calendar20 = this.calendar;
            if (calendar20 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            numberPicker2.setValue(calendar20.get(2) + 1);
            numberPicker2.setFocusable(true);
            numberPicker2.setFocusableInTouchMode(true);
            DateTimeConfig dateTimeConfig = DateTimeConfig.INSTANCE;
            numberPicker2.setFormatter(dateTimeConfig.showChina(this.global) ? dateTimeConfig.getFormatter() : dateTimeConfig.getGlobalMonthFormatter());
            numberPicker2.setDescendantFocusability(393216);
            numberPicker2.setOnValueChangedListener(this.onChangeListener);
        }
        NumberPicker numberPicker3 = this.mDaySpinner;
        if (numberPicker3 != null) {
            Calendar calendar21 = this.maxCalendar;
            if (calendar21 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                throw null;
            }
            numberPicker3.setMaxValue(calendar21.get(5));
            Calendar calendar22 = this.minCalendar;
            if (calendar22 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                throw null;
            }
            numberPicker3.setMinValue(calendar22.get(5));
            Calendar calendar23 = this.calendar;
            if (calendar23 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            numberPicker3.setValue(calendar23.get(5));
            numberPicker3.setFocusable(true);
            numberPicker3.setFocusableInTouchMode(true);
            numberPicker3.setFormatter(DateTimeConfig.INSTANCE.getFormatter());
            numberPicker3.setDescendantFocusability(393216);
            numberPicker3.setOnValueChangedListener(this.onChangeListener);
        }
        NumberPicker numberPicker4 = this.mHourSpinner;
        if (numberPicker4 != null) {
            Calendar calendar24 = this.maxCalendar;
            if (calendar24 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                throw null;
            }
            numberPicker4.setMaxValue(calendar24.get(11));
            Calendar calendar25 = this.minCalendar;
            if (calendar25 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                throw null;
            }
            numberPicker4.setMinValue(calendar25.get(11));
            numberPicker4.setFocusable(true);
            numberPicker4.setFocusableInTouchMode(true);
            Calendar calendar26 = this.calendar;
            if (calendar26 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            numberPicker4.setValue(calendar26.get(11));
            numberPicker4.setFormatter(DateTimeConfig.INSTANCE.getFormatter());
            numberPicker4.setDescendantFocusability(393216);
            numberPicker4.setOnValueChangedListener(this.onChangeListener);
        }
        NumberPicker numberPicker5 = this.mMinuteSpinner;
        if (numberPicker5 != null) {
            Calendar calendar27 = this.maxCalendar;
            if (calendar27 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
                throw null;
            }
            numberPicker5.setMaxValue(calendar27.get(12));
            Calendar calendar28 = this.minCalendar;
            if (calendar28 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
                throw null;
            }
            numberPicker5.setMinValue(calendar28.get(12));
            numberPicker5.setFocusable(true);
            numberPicker5.setFocusableInTouchMode(true);
            Calendar calendar29 = this.calendar;
            if (calendar29 == null) {
                Intrinsics.throwUninitializedPropertyAccessException("calendar");
                throw null;
            }
            numberPicker5.setValue(calendar29.get(12));
            numberPicker5.setFormatter(DateTimeConfig.INSTANCE.getFormatter());
            numberPicker5.setDescendantFocusability(393216);
            numberPicker5.setOnValueChangedListener(this.onChangeListener);
        }
        NumberPicker numberPicker6 = this.mSecondSpinner;
        if (numberPicker6 == null) {
            return this;
        }
        Calendar calendar30 = this.maxCalendar;
        if (calendar30 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("maxCalendar");
            throw null;
        }
        numberPicker6.setMaxValue(calendar30.get(13));
        Calendar calendar31 = this.minCalendar;
        if (calendar31 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("minCalendar");
            throw null;
        }
        numberPicker6.setMinValue(calendar31.get(13));
        numberPicker6.setFocusable(true);
        numberPicker6.setFocusableInTouchMode(true);
        Calendar calendar32 = this.calendar;
        if (calendar32 == null) {
            Intrinsics.throwUninitializedPropertyAccessException("calendar");
            throw null;
        }
        numberPicker6.setValue(calendar32.get(13));
        numberPicker6.setFormatter(DateTimeConfig.INSTANCE.getFormatter());
        numberPicker6.setDescendantFocusability(393216);
        numberPicker6.setOnValueChangedListener(this.onChangeListener);
        return this;
    }
    public static /* synthetic */ void a(DateTimeController dateTimeController, NumberPicker numberPicker, int i10, int i11) throws Throwable {
        m277onChangeListener$lambda6(dateTimeController, numberPicker, i10, i11);
    }
}
