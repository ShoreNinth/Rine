package com.loper7.date_time_picker;


import dev.shoreninth.rine.R;
import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;
import androidx.annotation.ColorInt;
import androidx.annotation.Dimension;
import androidx.core.content.ContextCompat;
import kotlin.jvm.functions.Function1;
import com.loper7.date_time_picker.controller.BaseDateTimeController;
import com.loper7.date_time_picker.controller.DateTimeController;
import com.loper7.date_time_picker.controller.DateTimeInterface;
import com.loper7.date_time_picker.number_picker.NumberPicker;
import java.util.List;
import kotlin.jvm.internal.Intrinsics;

/* loaded from: classes2.dex */
public final class DateTimePicker extends FrameLayout implements DateTimeInterface {
    private BaseDateTimeController controller;
    private String dayLabel;
    private int[] displayType;
    private int dividerColor;
    private int global;
    private String hourLabel;
    private int layoutResId;
    private NumberPicker mDaySpinner;
    private NumberPicker mHourSpinner;
    private NumberPicker mMinuteSpinner;
    private NumberPicker mMonthSpinner;
    private NumberPicker mSecondSpinner;
    private NumberPicker mYearSpinner;
    private String minLabel;
    private String monthLabel;
    private int normalTextSize;
    private String secondLabel;
    private int selectTextSize;
    private boolean selectedTextBold;
    private boolean showLabel;
    private boolean textBold;
    private int textColor;
    private int themeColor;
    private String yearLabel;

    /* JADX WARN: 'this' call moved to the top of the method (can break code semantics) */
    public DateTimePicker(Context context, AttributeSet attributeSet, int i10) {
        this(context, attributeSet);
        Intrinsics.checkNotNullParameter(context, "context");
    }

    private final void init() {
        try {
            removeAllViews();
            try {
                if (DateTimeConfig.INSTANCE.showChina(this.global) || this.layoutResId != R.layout.dt_layout_date_picker) {
                    View.inflate(getContext(), this.layoutResId, this);
                } else {
                    View.inflate(getContext(), R.layout.dt_layout_date_picker_globalization, this);
                }
                NumberPicker numberPicker = (NumberPicker) findViewById(R.id.np_datetime_year);
                this.mYearSpinner = numberPicker;
                if (numberPicker == null) {
                    this.mYearSpinner = (NumberPicker) findViewWithTag("np_datetime_year");
                }
                NumberPicker numberPicker2 = (NumberPicker) findViewById(R.id.np_datetime_month);
                this.mMonthSpinner = numberPicker2;
                if (numberPicker2 == null) {
                    this.mMonthSpinner = (NumberPicker) findViewWithTag("np_datetime_month");
                }
                NumberPicker numberPicker3 = (NumberPicker) findViewById(R.id.np_datetime_day);
                this.mDaySpinner = numberPicker3;
                if (numberPicker3 == null) {
                    this.mDaySpinner = (NumberPicker) findViewWithTag("np_datetime_day");
                }
                NumberPicker numberPicker4 = (NumberPicker) findViewById(R.id.np_datetime_hour);
                this.mHourSpinner = numberPicker4;
                if (numberPicker4 == null) {
                    this.mHourSpinner = (NumberPicker) findViewWithTag("np_datetime_hour");
                }
                NumberPicker numberPicker5 = (NumberPicker) findViewById(R.id.np_datetime_minute);
                this.mMinuteSpinner = numberPicker5;
                if (numberPicker5 == null) {
                    this.mMinuteSpinner = (NumberPicker) findViewWithTag("np_datetime_minute");
                }
                NumberPicker numberPicker6 = (NumberPicker) findViewById(R.id.np_datetime_second);
                this.mSecondSpinner = numberPicker6;
                if (numberPicker6 == null) {
                    this.mSecondSpinner = (NumberPicker) findViewWithTag("np_datetime_second");
                }
                setThemeColor(this.themeColor);
                setTextSize(this.normalTextSize, this.selectTextSize);
                showLabel(this.showLabel);
                setDisplayType(this.displayType);
                setSelectedTextBold(this.selectedTextBold);
                setTextBold(this.textBold);
                setTextColor(this.textColor);
                setDividerColor(this.dividerColor);
                BaseDateTimeController dateTimeController = this.controller;
                if (dateTimeController == null) {
                    dateTimeController = new DateTimeController();
                }
                bindController(dateTimeController);
            } catch (Exception unused) {
                throw new Exception("layoutResId is it right or not?");
            }
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static /* synthetic */ void setLabelText$default(DateTimePicker dateTimePicker, String str, String str2, String str3, String str4, String str5, String str6, int i10, Object obj) {
        if ((i10 & 1) != 0) {
            str = dateTimePicker.yearLabel;
        }
        if ((i10 & 2) != 0) {
            str2 = dateTimePicker.monthLabel;
        }
        if ((i10 & 4) != 0) {
            str3 = dateTimePicker.dayLabel;
        }
        if ((i10 & 8) != 0) {
            str4 = dateTimePicker.hourLabel;
        }
        if ((i10 & 16) != 0) {
            str5 = dateTimePicker.minLabel;
        }
        if ((i10 & 32) != 0) {
            str6 = dateTimePicker.secondLabel;
        }
        String str7 = str5;
        String str8 = str6;
        dateTimePicker.setLabelText(str, str2, str3, str4, str7, str8);
    }

    public void _$_clearFindViewByIdCache() {
    }

    public final void bindController(BaseDateTimeController baseDateTimeController) {
        BaseDateTimeController baseDateTimeControllerBindPicker;
        BaseDateTimeController baseDateTimeControllerBindPicker2;
        BaseDateTimeController baseDateTimeControllerBindPicker3;
        BaseDateTimeController baseDateTimeControllerBindPicker4;
        BaseDateTimeController baseDateTimeControllerBindPicker5;
        BaseDateTimeController baseDateTimeControllerBindPicker6;
        BaseDateTimeController baseDateTimeControllerBindGlobal;
        this.controller = baseDateTimeController;
        if (baseDateTimeController == null) {
            DateTimeController dateTimeControllerBindGlobal = new DateTimeController().bindPicker(0, this.mYearSpinner).bindPicker(1, this.mMonthSpinner).bindPicker(2, this.mDaySpinner).bindPicker(3, this.mHourSpinner).bindPicker(4, this.mMinuteSpinner).bindPicker(5, this.mSecondSpinner).bindGlobal(this.global);
            this.controller = dateTimeControllerBindGlobal == null ? null : dateTimeControllerBindGlobal.build();
        } else {
            if (baseDateTimeController == null || (baseDateTimeControllerBindPicker = baseDateTimeController.bindPicker(0, this.mYearSpinner)) == null || (baseDateTimeControllerBindPicker2 = baseDateTimeControllerBindPicker.bindPicker(1, this.mMonthSpinner)) == null || (baseDateTimeControllerBindPicker3 = baseDateTimeControllerBindPicker2.bindPicker(2, this.mDaySpinner)) == null || (baseDateTimeControllerBindPicker4 = baseDateTimeControllerBindPicker3.bindPicker(3, this.mHourSpinner)) == null || (baseDateTimeControllerBindPicker5 = baseDateTimeControllerBindPicker4.bindPicker(4, this.mMinuteSpinner)) == null || (baseDateTimeControllerBindPicker6 = baseDateTimeControllerBindPicker5.bindPicker(5, this.mSecondSpinner)) == null || (baseDateTimeControllerBindGlobal = baseDateTimeControllerBindPicker6.bindGlobal(this.global)) == null) {
                return;
            }
            baseDateTimeControllerBindGlobal.build();
        }
    }

    @Override // com.loper7.date_time_picker.controller.DateTimeInterface
    public long getMillisecond() {
        BaseDateTimeController baseDateTimeController = this.controller;
        if (baseDateTimeController == null) {
            return 0L;
        }
        return baseDateTimeController.getMillisecond();
    }

    public final NumberPicker getPicker(int i10) {
        if (i10 == 0) {
            return this.mYearSpinner;
        }
        if (i10 == 1) {
            return this.mMonthSpinner;
        }
        if (i10 == 2) {
            return this.mDaySpinner;
        }
        if (i10 == 3) {
            return this.mHourSpinner;
        }
        if (i10 == 4) {
            return this.mMinuteSpinner;
        }
        if (i10 != 5) {
            return null;
        }
        return this.mSecondSpinner;
    }

    @Override // com.loper7.date_time_picker.controller.DateTimeInterface
    public void setDefaultMillisecond(long j3) {
        BaseDateTimeController baseDateTimeController = this.controller;
        if (baseDateTimeController == null) {
            return;
        }
        baseDateTimeController.setDefaultMillisecond(j3);
    }

    public final void setDisplayType(int[] iArr) {
        NumberPicker numberPicker;
        NumberPicker numberPicker2;
        NumberPicker numberPicker3;
        NumberPicker numberPicker4;
        NumberPicker numberPicker5;
        NumberPicker numberPicker6;
        if (iArr == null || iArr.length == 0) {
            return;
        }
        this.displayType = iArr;
        if (!kotlin.collections.ArraysKt.contains(iArr, 0) && (numberPicker6 = this.mYearSpinner) != null) {
            numberPicker6.setVisibility(8);
        }
        if (!kotlin.collections.ArraysKt.contains(this.displayType, 1) && (numberPicker5 = this.mMonthSpinner) != null) {
            numberPicker5.setVisibility(8);
        }
        if (!kotlin.collections.ArraysKt.contains(this.displayType, 2) && (numberPicker4 = this.mDaySpinner) != null) {
            numberPicker4.setVisibility(8);
        }
        if (!kotlin.collections.ArraysKt.contains(this.displayType, 3) && (numberPicker3 = this.mHourSpinner) != null) {
            numberPicker3.setVisibility(8);
        }
        if (!kotlin.collections.ArraysKt.contains(this.displayType, 4) && (numberPicker2 = this.mMinuteSpinner) != null) {
            numberPicker2.setVisibility(8);
        }
        if (kotlin.collections.ArraysKt.contains(this.displayType, 5) || (numberPicker = this.mSecondSpinner) == null) {
            return;
        }
        numberPicker.setVisibility(8);
    }

    public final void setDividerColor(@ColorInt int i10) {
        if (i10 == 0) {
            return;
        }
        this.dividerColor = i10;
        NumberPicker numberPicker = this.mYearSpinner;
        if (numberPicker != null) {
            numberPicker.setDividerColor(i10);
        }
        NumberPicker numberPicker2 = this.mMonthSpinner;
        if (numberPicker2 != null) {
            numberPicker2.setDividerColor(i10);
        }
        NumberPicker numberPicker3 = this.mDaySpinner;
        if (numberPicker3 != null) {
            numberPicker3.setDividerColor(i10);
        }
        NumberPicker numberPicker4 = this.mHourSpinner;
        if (numberPicker4 != null) {
            numberPicker4.setDividerColor(i10);
        }
        NumberPicker numberPicker5 = this.mMinuteSpinner;
        if (numberPicker5 != null) {
            numberPicker5.setDividerColor(i10);
        }
        NumberPicker numberPicker6 = this.mSecondSpinner;
        if (numberPicker6 == null) {
            return;
        }
        numberPicker6.setDividerColor(i10);
    }

    public final void setGlobal(int i10) {
        this.global = i10;
        init();
    }

    public final void setLabelText(String str, String str2, String str3, String str4, String str5, String str6) {
        Intrinsics.checkNotNullParameter(str, "year");
        Intrinsics.checkNotNullParameter(str2, "month");
        Intrinsics.checkNotNullParameter(str3, "day");
        Intrinsics.checkNotNullParameter(str4, "hour");
        Intrinsics.checkNotNullParameter(str5, "min");
        Intrinsics.checkNotNullParameter(str6, "second");
        this.yearLabel = str;
        this.monthLabel = str2;
        this.dayLabel = str3;
        this.hourLabel = str4;
        this.minLabel = str5;
        this.secondLabel = str6;
        showLabel(this.showLabel);
    }

    public final void setLayout(int i10) {
        if (i10 == 0) {
            return;
        }
        this.layoutResId = i10;
        init();
    }

    @Override // com.loper7.date_time_picker.controller.DateTimeInterface
    public void setMaxMillisecond(long j3) {
        BaseDateTimeController baseDateTimeController = this.controller;
        if (baseDateTimeController == null) {
            return;
        }
        baseDateTimeController.setMaxMillisecond(j3);
    }

    @Override // com.loper7.date_time_picker.controller.DateTimeInterface
    public void setMinMillisecond(long j3) {
        BaseDateTimeController baseDateTimeController = this.controller;
        if (baseDateTimeController == null) {
            return;
        }
        baseDateTimeController.setMinMillisecond(j3);
    }

    @Override // com.loper7.date_time_picker.controller.DateTimeInterface
    public void setOnDateTimeChangedListener(Function1 bVar) {
        BaseDateTimeController baseDateTimeController = this.controller;
        if (baseDateTimeController == null) {
            return;
        }
        baseDateTimeController.setOnDateTimeChangedListener(bVar);
    }

    public final void setSelectedTextBold(boolean z4) {
        this.selectedTextBold = z4;
        NumberPicker numberPicker = this.mYearSpinner;
        if (numberPicker != null) {
            numberPicker.setSelectedTextBold(z4);
        }
        NumberPicker numberPicker2 = this.mMonthSpinner;
        if (numberPicker2 != null) {
            numberPicker2.setSelectedTextBold(z4);
        }
        NumberPicker numberPicker3 = this.mDaySpinner;
        if (numberPicker3 != null) {
            numberPicker3.setSelectedTextBold(z4);
        }
        NumberPicker numberPicker4 = this.mHourSpinner;
        if (numberPicker4 != null) {
            numberPicker4.setSelectedTextBold(z4);
        }
        NumberPicker numberPicker5 = this.mMinuteSpinner;
        if (numberPicker5 != null) {
            numberPicker5.setSelectedTextBold(z4);
        }
        NumberPicker numberPicker6 = this.mSecondSpinner;
        if (numberPicker6 == null) {
            return;
        }
        numberPicker6.setSelectedTextBold(z4);
    }

    public final void setTextBold(boolean z4) {
        this.textBold = z4;
        NumberPicker numberPicker = this.mYearSpinner;
        if (numberPicker != null) {
            numberPicker.setTextBold(z4);
        }
        NumberPicker numberPicker2 = this.mMonthSpinner;
        if (numberPicker2 != null) {
            numberPicker2.setTextBold(z4);
        }
        NumberPicker numberPicker3 = this.mDaySpinner;
        if (numberPicker3 != null) {
            numberPicker3.setTextBold(z4);
        }
        NumberPicker numberPicker4 = this.mHourSpinner;
        if (numberPicker4 != null) {
            numberPicker4.setTextBold(z4);
        }
        NumberPicker numberPicker5 = this.mMinuteSpinner;
        if (numberPicker5 != null) {
            numberPicker5.setTextBold(z4);
        }
        NumberPicker numberPicker6 = this.mSecondSpinner;
        if (numberPicker6 == null) {
            return;
        }
        numberPicker6.setTextBold(z4);
    }

    public final void setTextColor(@ColorInt int i10) {
        if (i10 == 0) {
            return;
        }
        this.textColor = i10;
        NumberPicker numberPicker = this.mYearSpinner;
        if (numberPicker != null) {
            numberPicker.setTextColor(i10);
        }
        NumberPicker numberPicker2 = this.mMonthSpinner;
        if (numberPicker2 != null) {
            numberPicker2.setTextColor(this.textColor);
        }
        NumberPicker numberPicker3 = this.mDaySpinner;
        if (numberPicker3 != null) {
            numberPicker3.setTextColor(this.textColor);
        }
        NumberPicker numberPicker4 = this.mHourSpinner;
        if (numberPicker4 != null) {
            numberPicker4.setTextColor(this.textColor);
        }
        NumberPicker numberPicker5 = this.mMinuteSpinner;
        if (numberPicker5 != null) {
            numberPicker5.setTextColor(this.textColor);
        }
        NumberPicker numberPicker6 = this.mSecondSpinner;
        if (numberPicker6 == null) {
            return;
        }
        numberPicker6.setTextColor(this.textColor);
    }

    public final void setTextSize(@Dimension int i10, @Dimension int i11) {
        if (i10 == 0 || i11 == 0) {
            return;
        }
        Context context = getContext();
        Intrinsics.checkNotNull(context);
        int iG = (int) ((i11) * context.getResources().getDisplayMetrics().density + 0.5f);
        Context context2 = getContext();
        Intrinsics.checkNotNull(context2);
        int iG2 = (int) ((i10) * context2.getResources().getDisplayMetrics().density + 0.5f);
        NumberPicker numberPicker = this.mYearSpinner;
        if (numberPicker != null) {
            numberPicker.setTextSize(iG2);
        }
        NumberPicker numberPicker2 = this.mMonthSpinner;
        if (numberPicker2 != null) {
            numberPicker2.setTextSize(iG2);
        }
        NumberPicker numberPicker3 = this.mDaySpinner;
        if (numberPicker3 != null) {
            numberPicker3.setTextSize(iG2);
        }
        NumberPicker numberPicker4 = this.mHourSpinner;
        if (numberPicker4 != null) {
            numberPicker4.setTextSize(iG2);
        }
        NumberPicker numberPicker5 = this.mMinuteSpinner;
        if (numberPicker5 != null) {
            numberPicker5.setTextSize(iG2);
        }
        NumberPicker numberPicker6 = this.mSecondSpinner;
        if (numberPicker6 != null) {
            numberPicker6.setTextSize(iG2);
        }
        NumberPicker numberPicker7 = this.mYearSpinner;
        if (numberPicker7 != null) {
            numberPicker7.setSelectedTextSize(iG);
        }
        NumberPicker numberPicker8 = this.mMonthSpinner;
        if (numberPicker8 != null) {
            numberPicker8.setSelectedTextSize(iG);
        }
        NumberPicker numberPicker9 = this.mDaySpinner;
        if (numberPicker9 != null) {
            numberPicker9.setSelectedTextSize(iG);
        }
        NumberPicker numberPicker10 = this.mHourSpinner;
        if (numberPicker10 != null) {
            numberPicker10.setSelectedTextSize(iG);
        }
        NumberPicker numberPicker11 = this.mMinuteSpinner;
        if (numberPicker11 != null) {
            numberPicker11.setSelectedTextSize(iG);
        }
        NumberPicker numberPicker12 = this.mSecondSpinner;
        if (numberPicker12 == null) {
            return;
        }
        numberPicker12.setSelectedTextSize(iG);
    }

    public final void setThemeColor(@ColorInt int i10) {
        if (i10 == 0) {
            return;
        }
        this.themeColor = i10;
        NumberPicker numberPicker = this.mYearSpinner;
        if (numberPicker != null) {
            numberPicker.setSelectedTextColor(i10);
        }
        NumberPicker numberPicker2 = this.mMonthSpinner;
        if (numberPicker2 != null) {
            numberPicker2.setSelectedTextColor(this.themeColor);
        }
        NumberPicker numberPicker3 = this.mDaySpinner;
        if (numberPicker3 != null) {
            numberPicker3.setSelectedTextColor(this.themeColor);
        }
        NumberPicker numberPicker4 = this.mHourSpinner;
        if (numberPicker4 != null) {
            numberPicker4.setSelectedTextColor(this.themeColor);
        }
        NumberPicker numberPicker5 = this.mMinuteSpinner;
        if (numberPicker5 != null) {
            numberPicker5.setSelectedTextColor(this.themeColor);
        }
        NumberPicker numberPicker6 = this.mSecondSpinner;
        if (numberPicker6 == null) {
            return;
        }
        numberPicker6.setSelectedTextColor(this.themeColor);
    }

    public final void setWrapSelectorWheel(int[] iArr, boolean z4) {
        Intrinsics.checkNotNullParameter(iArr, "types");
        setWrapSelectorWheel(kotlin.collections.ArraysKt.toList(iArr), z4);
    }

    public final void showLabel(boolean z4) {
        this.showLabel = z4;
        if (z4) {
            NumberPicker numberPicker = this.mYearSpinner;
            if (numberPicker != null) {
                numberPicker.setLabel(this.yearLabel);
            }
            NumberPicker numberPicker2 = this.mMonthSpinner;
            if (numberPicker2 != null) {
                numberPicker2.setLabel(this.monthLabel);
            }
            NumberPicker numberPicker3 = this.mDaySpinner;
            if (numberPicker3 != null) {
                numberPicker3.setLabel(this.dayLabel);
            }
            NumberPicker numberPicker4 = this.mHourSpinner;
            if (numberPicker4 != null) {
                numberPicker4.setLabel(this.hourLabel);
            }
            NumberPicker numberPicker5 = this.mMinuteSpinner;
            if (numberPicker5 != null) {
                numberPicker5.setLabel(this.minLabel);
            }
            NumberPicker numberPicker6 = this.mSecondSpinner;
            if (numberPicker6 == null) {
                return;
            }
            numberPicker6.setLabel(this.secondLabel);
            return;
        }
        NumberPicker numberPicker7 = this.mYearSpinner;
        if (numberPicker7 != null) {
            numberPicker7.setLabel("");
        }
        NumberPicker numberPicker8 = this.mMonthSpinner;
        if (numberPicker8 != null) {
            numberPicker8.setLabel("");
        }
        NumberPicker numberPicker9 = this.mDaySpinner;
        if (numberPicker9 != null) {
            numberPicker9.setLabel("");
        }
        NumberPicker numberPicker10 = this.mHourSpinner;
        if (numberPicker10 != null) {
            numberPicker10.setLabel("");
        }
        NumberPicker numberPicker11 = this.mMinuteSpinner;
        if (numberPicker11 != null) {
            numberPicker11.setLabel("");
        }
        NumberPicker numberPicker12 = this.mSecondSpinner;
        if (numberPicker12 == null) {
            return;
        }
        numberPicker12.setLabel("");
    }

    /* JADX WARN: 'super' call moved to the top of the method (can break code semantics) */
    public DateTimePicker(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        Intrinsics.checkNotNullParameter(context, "context");
        this.displayType = new int[]{0, 1, 2, 3, 4, 5};
        this.showLabel = true;
        this.yearLabel = "年";
        this.monthLabel = "月";
        this.dayLabel = "日";
        this.hourLabel = "时";
        this.minLabel = "分";
        this.secondLabel = "秒";
        this.layoutResId = R.layout.dt_layout_date_picker;
        this.textBold = true;
        this.selectedTextBold = true;
        TypedArray typedArrayObtainStyledAttributes = context.obtainStyledAttributes(attributeSet, R.styleable.DateTimePicker);
        this.showLabel = typedArrayObtainStyledAttributes.getBoolean(R.styleable.DateTimePicker_dt_showLabel, true);
        this.themeColor = typedArrayObtainStyledAttributes.getColor(R.styleable.DateTimePicker_dt_themeColor, ContextCompat.getColor(context, R.color.colorAccent));
        this.textColor = typedArrayObtainStyledAttributes.getColor(R.styleable.DateTimePicker_dt_textColor, ContextCompat.getColor(context, R.color.colorTextGray));
        this.dividerColor = typedArrayObtainStyledAttributes.getColor(R.styleable.DateTimePicker_dt_dividerColor, ContextCompat.getColor(context, R.color.colorDivider));
        this.selectTextSize = (int) ((typedArrayObtainStyledAttributes.getDimensionPixelSize(R.styleable.DateTimePicker_dt_selectTextSize, (int) ((0.0f) * context.getResources().getDisplayMetrics().density + 0.5f)) / context.getResources().getDisplayMetrics().density) + 0.5f);
        this.normalTextSize = (int) ((typedArrayObtainStyledAttributes.getDimensionPixelSize(R.styleable.DateTimePicker_dt_normalTextSize, (int) ((0.0f) * context.getResources().getDisplayMetrics().density + 0.5f)) / context.getResources().getDisplayMetrics().density) + 0.5f);
        this.layoutResId = typedArrayObtainStyledAttributes.getResourceId(R.styleable.DateTimePicker_dt_layout, R.layout.dt_layout_date_picker);
        this.textBold = typedArrayObtainStyledAttributes.getBoolean(R.styleable.DateTimePicker_dt_textBold, this.textBold);
        this.selectedTextBold = typedArrayObtainStyledAttributes.getBoolean(R.styleable.DateTimePicker_dt_selectedTextBold, this.selectedTextBold);
        typedArrayObtainStyledAttributes.recycle();
        init();
    }

    public final void setWrapSelectorWheel(boolean z4) {
        setWrapSelectorWheel((List<Integer>) null, z4);
    }

    @Override // com.loper7.date_time_picker.controller.DateTimeInterface
    public void setWrapSelectorWheel(List<Integer> list, boolean z4) {
        BaseDateTimeController baseDateTimeController = this.controller;
        if (baseDateTimeController == null) {
            return;
        }
        baseDateTimeController.setWrapSelectorWheel(list, z4);
    }

    /* JADX WARN: 'super' call moved to the top of the method (can break code semantics) */
    public DateTimePicker(Context context) {
        super(context);
        Intrinsics.checkNotNullParameter(context, "context");
        this.displayType = new int[]{0, 1, 2, 3, 4, 5};
        this.showLabel = true;
        this.yearLabel = "年";
        this.monthLabel = "月";
        this.dayLabel = "日";
        this.hourLabel = "时";
        this.minLabel = "分";
        this.secondLabel = "秒";
        this.layoutResId = R.layout.dt_layout_date_picker;
        this.textBold = true;
        this.selectedTextBold = true;
        init();
    }
}
