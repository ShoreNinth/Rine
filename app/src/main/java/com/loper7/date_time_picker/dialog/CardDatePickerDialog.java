package com.loper7.date_time_picker.dialog;


import dev.shoreninth.rine.R;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Html;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.ColorInt;
import androidx.core.content.ContextCompat;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function1;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.loper7.date_time_picker.DateTimePicker;
import com.loper7.date_time_picker.dialog.CardDatePickerDialog;
import com.loper7.date_time_picker.utils.StringUtils;
import com.loper7.date_time_picker.utils.lunar.Lunar;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import kotlin.jvm.internal.DefaultConstructorMarker;
import kotlin.jvm.internal.Intrinsics;

/* loaded from: classes2.dex */
public class CardDatePickerDialog extends BottomSheetDialog implements View.OnClickListener {
    public static final int CARD = 0;
    public static final int CUBE = 1;
    public static final Companion Companion = new Companion(null);
    public static final int STACK = 2;
    private TextView btn_today;
    private Builder builder;
    private DateTimePicker datePicker;
    private View divider_bottom;
    private View divider_line;
    private View divider_top;
    private LinearLayout linear_bg;
    private LinearLayout linear_now;
    private BottomSheetBehavior<FrameLayout> mBehavior;
    private long millisecond;
    private TextView tv_cancel;
    private TextView tv_choose_date;
    private TextView tv_go_back;
    private TextView tv_submit;
    private TextView tv_title;

    public static final class Builder {
        public int assistColor;
        public boolean backNow;
        public String cancelText;
        public int chooseDateModel;
        public String chooseText;
        private Context context;
        public boolean dateLabel;
        private String dayLabel;
        public long defaultMillisecond;
        public int[] displayTypes;
        public int dividerColor;
        public boolean focusDateInfo;
        private String hourLabel;
        public long maxTime;
        private String minLabel;
        public long minTime;
        public int model;
        private String monthLabel;
        public Function0 onCancelListener;
        public Function1 onChooseListener;
        public int pickerLayoutResId;
        private String secondLabel;
        public int themeColor;
        public String titleValue;
        public boolean touchHideable;
        public boolean wrapSelectorWheel;
        public List<Integer> wrapSelectorWheelTypes;
        private String yearLabel;

        public Builder(Context context) {
            Intrinsics.checkNotNullParameter(context, "context");
            this.context = context;
            this.backNow = true;
            this.focusDateInfo = true;
            this.dateLabel = true;
            this.cancelText = "取消";
            this.chooseText = "确定";
            this.wrapSelectorWheel = true;
            this.wrapSelectorWheelTypes = new ArrayList();
            this.touchHideable = true;
            this.yearLabel = "年";
            this.monthLabel = "月";
            this.dayLabel = "日";
            this.hourLabel = "时";
            this.minLabel = "分";
            this.secondLabel = "秒";
        }

        public static /* synthetic */ Builder setLabelText$default(Builder builder, String str, String str2, String str3, String str4, String str5, String str6, int i10, Object obj) {
            if ((i10 & 1) != 0) {
                str = builder.yearLabel;
            }
            if ((i10 & 2) != 0) {
                str2 = builder.monthLabel;
            }
            if ((i10 & 4) != 0) {
                str3 = builder.dayLabel;
            }
            if ((i10 & 8) != 0) {
                str4 = builder.hourLabel;
            }
            if ((i10 & 16) != 0) {
                str5 = builder.minLabel;
            }
            if ((i10 & 32) != 0) {
                str6 = builder.secondLabel;
            }
            String str7 = str5;
            String str8 = str6;
            return builder.setLabelText(str, str2, str3, str4, str7, str8);
        }

        public static /* synthetic */ Builder setOnCancel$default(Builder builder, String str, Function0 aVar, int i10, Object obj) {
            if ((i10 & 1) != 0) {
                str = "取消";
            }
            if ((i10 & 2) != 0) {
                aVar = null;
            }
            return builder.setOnCancel(str, aVar);
        }

        public static /* synthetic */ Builder setOnChoose$default(Builder builder, String str, Function1 bVar, int i10, Object obj) {
            if ((i10 & 1) != 0) {
                str = "确定";
            }
            if ((i10 & 2) != 0) {
                bVar = null;
            }
            return builder.setOnChoose(str, bVar);
        }

        public static /* synthetic */ Builder setTouchHideable$default(Builder builder, boolean z4, int i10, Object obj) {
            if ((i10 & 1) != 0) {
                z4 = true;
            }
            return builder.setTouchHideable(z4);
        }

        public final CardDatePickerDialog build() {
            return new CardDatePickerDialog(this.context, this);
        }

        public final String getDayLabel() {
            return this.dayLabel;
        }

        public final String getHourLabel() {
            return this.hourLabel;
        }

        public final String getMinLabel() {
            return this.minLabel;
        }

        public final String getMonthLabel() {
            return this.monthLabel;
        }

        public final String getSecondLabel() {
            return this.secondLabel;
        }

        public final String getYearLabel() {
            return this.yearLabel;
        }

        public final Builder setAssistColor(@ColorInt int i10) {
            this.assistColor = i10;
            return this;
        }

        public final Builder setBackGroundModel(int i10) {
            this.model = i10;
            return this;
        }

        public final Builder setChooseDateModel(int i10) {
            this.chooseDateModel = i10;
            return this;
        }

        public final void setDayLabel(String str) {
            Intrinsics.checkNotNullParameter(str, "<set-?>");
            this.dayLabel = str;
        }

        public final Builder setDefaultTime(long j3) {
            this.defaultMillisecond = j3;
            return this;
        }

        public final Builder setDisplayType(int... iArr) {
            Intrinsics.checkNotNullParameter(iArr, "types");
            this.displayTypes = iArr;
            return this;
        }

        public final Builder setDividerColor(@ColorInt int i10) {
            this.dividerColor = i10;
            return this;
        }

        public final void setHourLabel(String str) {
            Intrinsics.checkNotNullParameter(str, "<set-?>");
            this.hourLabel = str;
        }

        public final Builder setLabelText(String str, String str2, String str3, String str4, String str5, String str6) {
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
            return this;
        }

        public final Builder setMaxTime(long j3) {
            this.maxTime = j3;
            return this;
        }

        public final void setMinLabel(String str) {
            Intrinsics.checkNotNullParameter(str, "<set-?>");
            this.minLabel = str;
        }

        public final Builder setMinTime(long j3) {
            this.minTime = j3;
            return this;
        }

        public final void setMonthLabel(String str) {
            Intrinsics.checkNotNullParameter(str, "<set-?>");
            this.monthLabel = str;
        }

        public final Builder setOnCancel(String str, Function0 aVar) {
            Intrinsics.checkNotNullParameter(str, "text");
            this.onCancelListener = aVar;
            this.cancelText = str;
            return this;
        }

        public final Builder setOnChoose(String str, Function1 bVar) {
            Intrinsics.checkNotNullParameter(str, "text");
            this.onChooseListener = bVar;
            this.chooseText = str;
            return this;
        }

        public final Builder setPickerLayout(int i10) {
            this.pickerLayoutResId = i10;
            return this;
        }

        public final void setSecondLabel(String str) {
            Intrinsics.checkNotNullParameter(str, "<set-?>");
            this.secondLabel = str;
        }

        public final Builder setThemeColor(@ColorInt int i10) {
            this.themeColor = i10;
            return this;
        }

        public final Builder setTitle(String str) {
            Intrinsics.checkNotNullParameter(str, "value");
            this.titleValue = str;
            return this;
        }

        public final Builder setTouchHideable(boolean z4) {
            this.touchHideable = z4;
            return this;
        }

        public final Builder setWrapSelectorWheel(int[] iArr, boolean z4) {
            Intrinsics.checkNotNullParameter(iArr, "types");
            return setWrapSelectorWheel(kotlin.collections.ArraysKt.toList(iArr), z4);
        }

        public final void setYearLabel(String str) {
            Intrinsics.checkNotNullParameter(str, "<set-?>");
            this.yearLabel = str;
        }

        public final Builder showBackNow(boolean z4) {
            this.backNow = z4;
            return this;
        }

        public final Builder showDateLabel(boolean z4) {
            this.dateLabel = z4;
            return this;
        }

        public final Builder showFocusDateInfo(boolean z4) {
            this.focusDateInfo = z4;
            return this;
        }

        public final Builder setDisplayType(List<Integer> list) {
            if (list == null) {
            this.displayTypes = null;
        } else {
            this.displayTypes = new int[list.size()];
            for (int i = 0; i < list.size(); i++) {
                Integer value = list.get(i);
                this.displayTypes[i] = value == null ? 0 : value.intValue();
            }
        }
            return this;
        }

        public final Builder setWrapSelectorWheel(boolean z4) {
            return setWrapSelectorWheel((List<Integer>) null, z4);
        }

        public final Builder setWrapSelectorWheel(List<Integer> list, boolean z4) {
            this.wrapSelectorWheelTypes = list;
            this.wrapSelectorWheel = z4;
            return this;
        }
    }

    public static final class Companion {
        public /* synthetic */ Companion(DefaultConstructorMarker gVar) {
            this();
        }

        public final Builder builder(final Context context) {
            Intrinsics.checkNotNullParameter(context, "context");
            return (Builder) kotlin.LazyKt.lazy(new Function0() { // from class: com.loper7.date_time_picker.dialog.CardDatePickerDialog$Companion$builder$1
                /* JADX WARN: 'super' call moved to the top of the method (can break code semantics) */

                @Override // Function0
                /* renamed from: invoke */
                public final CardDatePickerDialog.Builder invoke() {
                    return new CardDatePickerDialog.Builder(context);
                }
            }).getValue();
        }

        private Companion() {
        }
    }

    /* JADX WARN: 'super' call moved to the top of the method (can break code semantics) */
    public CardDatePickerDialog(Context context) {
        super(context, R.style.DateTimePicker_BottomSheetDialog);
        Intrinsics.checkNotNullParameter(context, "context");
        this.builder = Companion.builder(context);
    }

    /* JADX WARN: Multi-variable type inference failed */
    private final int dip2px(float f3) {
        return (int) ((f3 * getContext().getResources().getDisplayMetrics().density) + 0.5f);
    }

    /* JADX WARN: Multi-variable type inference failed */
    private final int px2dip(float f3) {
        return (int) ((f3 / getContext().getResources().getDisplayMetrics().density) + 0.5f);
    }

    @Override // android.view.View.OnClickListener
    public void onClick(View view) {
        Builder builder;
        Function0 aVar;
        Function1 bVar;
        Function1 bVar2;
        Intrinsics.checkNotNullParameter(view, "v");
        dismiss();
        int id = view.getId();
        if (id == R.id.btn_today) {
            Builder builder2 = this.builder;
            if (builder2 != null && (bVar2 = builder2.onChooseListener) != null) {
                bVar2.invoke(Long.valueOf(Calendar.getInstance().getTimeInMillis()));
            }
        } else if (id == R.id.dialog_submit) {
            Builder builder3 = this.builder;
            if (builder3 != null && (bVar = builder3.onChooseListener) != null) {
                bVar.invoke(Long.valueOf(this.millisecond));
            }
        } else if (id == R.id.dialog_cancel && (builder = this.builder) != null && (aVar = builder.onCancelListener) != null) {
            aVar.invoke();
        }
        dismiss();
    }

    /* JADX WARN: Multi-variable type inference failed */
    @SuppressLint({"SetTextI18n"})
    public void onCreate(Bundle bundle) {
        setContentView(R.layout.dt_dialog_time_picker);
        super.onCreate(bundle);
        FrameLayout frameLayout = (FrameLayout) getDelegate().findViewById(R.id.design_bottom_sheet);
        Intrinsics.checkNotNull(frameLayout);
        frameLayout.setBackgroundColor(0);
        this.tv_cancel = (TextView) findViewById(R.id.dialog_cancel);
        this.tv_submit = (TextView) findViewById(R.id.dialog_submit);
        this.datePicker = (DateTimePicker) findViewById(R.id.dateTimePicker);
        this.tv_title = (TextView) findViewById(R.id.tv_title);
        this.btn_today = (TextView) findViewById(R.id.btn_today);
        this.tv_choose_date = (TextView) findViewById(R.id.tv_choose_date);
        this.tv_go_back = (TextView) findViewById(R.id.tv_go_back);
        this.linear_now = (LinearLayout) findViewById(R.id.linear_now);
        this.linear_bg = (LinearLayout) findViewById(R.id.linear_bg);
        this.divider_top = findViewById(R.id.divider_top);
        this.divider_bottom = findViewById(R.id.divider_bottom);
        this.divider_line = findViewById(R.id.dialog_select_border);
        BottomSheetBehavior<FrameLayout> bottomSheetBehaviorFrom = BottomSheetBehavior.from(frameLayout);
        this.mBehavior = bottomSheetBehaviorFrom;
        if (bottomSheetBehaviorFrom != null) {
            Builder builder = this.builder;
            bottomSheetBehaviorFrom.setHideable(builder == null ? true : builder.touchHideable);
        }
        Builder builder2 = this.builder;
        Intrinsics.checkNotNull(builder2);
        if (builder2.model != 0) {
            LinearLayout linearLayout = this.linear_bg;
            Intrinsics.checkNotNull(linearLayout);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(linearLayout.getLayoutParams());
            Builder builder3 = this.builder;
            Intrinsics.checkNotNull(builder3);
            int i10 = builder3.model;
            if (i10 == 0) {
                layoutParams.setMargins(dip2px(12.0f), dip2px(12.0f), dip2px(12.0f), dip2px(12.0f));
                LinearLayout linearLayout2 = this.linear_bg;
                Intrinsics.checkNotNull(linearLayout2);
                linearLayout2.setLayoutParams(layoutParams);
                LinearLayout linearLayout3 = this.linear_bg;
                Intrinsics.checkNotNull(linearLayout3);
                linearLayout3.setBackgroundResource(R.drawable.shape_bg_round_white_5);
            } else if (i10 == 1) {
                layoutParams.setMargins(0, 0, 0, 0);
                LinearLayout linearLayout4 = this.linear_bg;
                Intrinsics.checkNotNull(linearLayout4);
                linearLayout4.setLayoutParams(layoutParams);
                LinearLayout linearLayout5 = this.linear_bg;
                Intrinsics.checkNotNull(linearLayout5);
                linearLayout5.setBackgroundColor(ContextCompat.getColor(getContext(), R.color.colorTextWhite));
            } else if (i10 != 2) {
                layoutParams.setMargins(0, 0, 0, 0);
                LinearLayout linearLayout6 = this.linear_bg;
                Intrinsics.checkNotNull(linearLayout6);
                linearLayout6.setLayoutParams(layoutParams);
                LinearLayout linearLayout7 = this.linear_bg;
                Intrinsics.checkNotNull(linearLayout7);
                Builder builder4 = this.builder;
                Intrinsics.checkNotNull(builder4);
                linearLayout7.setBackgroundResource(builder4.model);
            } else {
                layoutParams.setMargins(0, 0, 0, 0);
                LinearLayout linearLayout8 = this.linear_bg;
                Intrinsics.checkNotNull(linearLayout8);
                linearLayout8.setLayoutParams(layoutParams);
                LinearLayout linearLayout9 = this.linear_bg;
                Intrinsics.checkNotNull(linearLayout9);
                linearLayout9.setBackgroundResource(R.drawable.shape_bg_top_round_white_15);
            }
        }
        Builder builder5 = this.builder;
        Intrinsics.checkNotNull(builder5);
        String str = builder5.titleValue;
        if (str == null || str.length() == 0) {
            TextView textView = this.tv_title;
            Intrinsics.checkNotNull(textView);
            textView.setVisibility(8);
        } else {
            TextView textView2 = this.tv_title;
            if (textView2 != null) {
                Builder builder6 = this.builder;
                Intrinsics.checkNotNull(builder6);
                textView2.setText(builder6.titleValue);
            }
            TextView textView3 = this.tv_title;
            if (textView3 != null) {
                textView3.setVisibility(0);
            }
        }
        TextView textView4 = this.tv_cancel;
        if (textView4 != null) {
            Builder builder7 = this.builder;
            Intrinsics.checkNotNull(builder7);
            textView4.setText(builder7.cancelText);
        }
        TextView textView5 = this.tv_submit;
        if (textView5 != null) {
            Builder builder8 = this.builder;
            Intrinsics.checkNotNull(builder8);
            textView5.setText(builder8.chooseText);
        }
        DateTimePicker dateTimePicker = this.datePicker;
        Intrinsics.checkNotNull(dateTimePicker);
        Builder builder9 = this.builder;
        Intrinsics.checkNotNull(builder9);
        dateTimePicker.setLayout(builder9.pickerLayoutResId);
        DateTimePicker dateTimePicker2 = this.datePicker;
        Intrinsics.checkNotNull(dateTimePicker2);
        Builder builder10 = this.builder;
        Intrinsics.checkNotNull(builder10);
        dateTimePicker2.showLabel(builder10.dateLabel);
        DateTimePicker dateTimePicker3 = this.datePicker;
        Intrinsics.checkNotNull(dateTimePicker3);
        Builder builder11 = this.builder;
        Intrinsics.checkNotNull(builder11);
        String yearLabel = builder11.getYearLabel();
        Builder builder12 = this.builder;
        Intrinsics.checkNotNull(builder12);
        String monthLabel = builder12.getMonthLabel();
        Builder builder13 = this.builder;
        Intrinsics.checkNotNull(builder13);
        String dayLabel = builder13.getDayLabel();
        Builder builder14 = this.builder;
        Intrinsics.checkNotNull(builder14);
        String hourLabel = builder14.getHourLabel();
        Builder builder15 = this.builder;
        Intrinsics.checkNotNull(builder15);
        String minLabel = builder15.getMinLabel();
        Builder builder16 = this.builder;
        Intrinsics.checkNotNull(builder16);
        dateTimePicker3.setLabelText(yearLabel, monthLabel, dayLabel, hourLabel, minLabel, builder16.getSecondLabel());
        Builder builder17 = this.builder;
        Intrinsics.checkNotNull(builder17);
        if (builder17.displayTypes == null) {
            Builder builder18 = this.builder;
            Intrinsics.checkNotNull(builder18);
            builder18.displayTypes = new int[]{0, 1, 2, 3, 4, 5};
        }
        DateTimePicker dateTimePicker4 = this.datePicker;
        Intrinsics.checkNotNull(dateTimePicker4);
        Builder builder19 = this.builder;
        Intrinsics.checkNotNull(builder19);
        dateTimePicker4.setDisplayType(builder19.displayTypes);
        Builder builder20 = this.builder;
        Intrinsics.checkNotNull(builder20);
        if (builder20.displayTypes != null) {
            Builder builder21 = this.builder;
            Intrinsics.checkNotNull(builder21);
            int[] iArr = builder21.displayTypes;
            Intrinsics.checkNotNull(iArr);
            int length = iArr.length;
            int i11 = 0;
            char c = 0;
            while (i11 < length) {
                int i12 = iArr[i11];
                i11++;
                if (i12 == 0 && c <= 0) {
                    TextView textView6 = this.tv_go_back;
                    Intrinsics.checkNotNull(textView6);
                    textView6.setText("回到今年");
                    TextView textView7 = this.btn_today;
                    Intrinsics.checkNotNull(textView7);
                    textView7.setText("今");
                    c = 0;
                }
                if (i12 == 1 && c <= 1) {
                    TextView textView8 = this.tv_go_back;
                    Intrinsics.checkNotNull(textView8);
                    textView8.setText("回到本月");
                    TextView textView9 = this.btn_today;
                    Intrinsics.checkNotNull(textView9);
                    textView9.setText("本");
                    c = 1;
                }
                if (i12 == 2 && c <= 2) {
                    TextView textView10 = this.tv_go_back;
                    Intrinsics.checkNotNull(textView10);
                    textView10.setText("回到今日");
                    TextView textView11 = this.btn_today;
                    Intrinsics.checkNotNull(textView11);
                    textView11.setText("今");
                    c = 2;
                }
                if (i12 == 3 || i12 == 4) {
                    if (c <= 3) {
                        TextView textView12 = this.tv_go_back;
                        Intrinsics.checkNotNull(textView12);
                        textView12.setText("回到此刻");
                        TextView textView13 = this.btn_today;
                        Intrinsics.checkNotNull(textView13);
                        textView13.setText("此");
                        c = 3;
                    }
                }
            }
        }
        LinearLayout linearLayout10 = this.linear_now;
        Intrinsics.checkNotNull(linearLayout10);
        Builder builder22 = this.builder;
        Intrinsics.checkNotNull(builder22);
        linearLayout10.setVisibility(builder22.backNow ? 0 : 8);
        TextView textView14 = this.tv_choose_date;
        Intrinsics.checkNotNull(textView14);
        Builder builder23 = this.builder;
        Intrinsics.checkNotNull(builder23);
        textView14.setVisibility(builder23.focusDateInfo ? 0 : 8);
        DateTimePicker dateTimePicker5 = this.datePicker;
        Intrinsics.checkNotNull(dateTimePicker5);
        dateTimePicker5.setGlobal(1);
        DateTimePicker dateTimePicker6 = this.datePicker;
        Intrinsics.checkNotNull(dateTimePicker6);
        Builder builder24 = this.builder;
        Intrinsics.checkNotNull(builder24);
        dateTimePicker6.setMinMillisecond(builder24.minTime);
        DateTimePicker dateTimePicker7 = this.datePicker;
        Intrinsics.checkNotNull(dateTimePicker7);
        Builder builder25 = this.builder;
        Intrinsics.checkNotNull(builder25);
        dateTimePicker7.setMaxMillisecond(builder25.maxTime);
        DateTimePicker dateTimePicker8 = this.datePicker;
        Intrinsics.checkNotNull(dateTimePicker8);
        Builder builder26 = this.builder;
        Intrinsics.checkNotNull(builder26);
        dateTimePicker8.setDefaultMillisecond(builder26.defaultMillisecond);
        DateTimePicker dateTimePicker9 = this.datePicker;
        Intrinsics.checkNotNull(dateTimePicker9);
        Builder builder27 = this.builder;
        Intrinsics.checkNotNull(builder27);
        List<Integer> list = builder27.wrapSelectorWheelTypes;
        Builder builder28 = this.builder;
        Intrinsics.checkNotNull(builder28);
        dateTimePicker9.setWrapSelectorWheel(list, builder28.wrapSelectorWheel);
        DateTimePicker dateTimePicker10 = this.datePicker;
        Intrinsics.checkNotNull(dateTimePicker10);
        dateTimePicker10.setTextSize(13, 15);
        Builder builder29 = this.builder;
        Intrinsics.checkNotNull(builder29);
        if (builder29.themeColor != 0) {
            DateTimePicker dateTimePicker11 = this.datePicker;
            Intrinsics.checkNotNull(dateTimePicker11);
            Builder builder30 = this.builder;
            Intrinsics.checkNotNull(builder30);
            dateTimePicker11.setThemeColor(builder30.themeColor);
            TextView textView15 = this.tv_submit;
            Intrinsics.checkNotNull(textView15);
            Builder builder31 = this.builder;
            Intrinsics.checkNotNull(builder31);
            textView15.setTextColor(builder31.themeColor);
            GradientDrawable gradientDrawable = new GradientDrawable();
            Builder builder32 = this.builder;
            Intrinsics.checkNotNull(builder32);
            gradientDrawable.setColor(builder32.themeColor);
            gradientDrawable.setCornerRadius(dip2px(60.0f));
            TextView textView16 = this.btn_today;
            Intrinsics.checkNotNull(textView16);
            textView16.setBackground(gradientDrawable);
        }
        Builder builder33 = this.builder;
        Intrinsics.checkNotNull(builder33);
        if (builder33.assistColor != 0) {
            TextView textView17 = this.tv_title;
            if (textView17 != null) {
                Builder builder34 = this.builder;
                Intrinsics.checkNotNull(builder34);
                textView17.setTextColor(builder34.assistColor);
            }
            TextView textView18 = this.tv_choose_date;
            if (textView18 != null) {
                Builder builder35 = this.builder;
                Intrinsics.checkNotNull(builder35);
                textView18.setTextColor(builder35.assistColor);
            }
            TextView textView19 = this.tv_go_back;
            if (textView19 != null) {
                Builder builder36 = this.builder;
                Intrinsics.checkNotNull(builder36);
                textView19.setTextColor(builder36.assistColor);
            }
            TextView textView20 = this.tv_cancel;
            if (textView20 != null) {
                Builder builder37 = this.builder;
                Intrinsics.checkNotNull(builder37);
                textView20.setTextColor(builder37.assistColor);
            }
            DateTimePicker dateTimePicker12 = this.datePicker;
            Intrinsics.checkNotNull(dateTimePicker12);
            Builder builder38 = this.builder;
            Intrinsics.checkNotNull(builder38);
            dateTimePicker12.setTextColor(builder38.assistColor);
        }
        Builder builder39 = this.builder;
        Intrinsics.checkNotNull(builder39);
        if (builder39.dividerColor != 0) {
            View view = this.divider_top;
            if (view != null) {
                Builder builder40 = this.builder;
                Intrinsics.checkNotNull(builder40);
                view.setBackgroundColor(builder40.dividerColor);
            }
            View view2 = this.divider_bottom;
            if (view2 != null) {
                Builder builder41 = this.builder;
                Intrinsics.checkNotNull(builder41);
                view2.setBackgroundColor(builder41.dividerColor);
            }
            View view3 = this.divider_line;
            if (view3 != null) {
                Builder builder42 = this.builder;
                Intrinsics.checkNotNull(builder42);
                view3.setBackgroundColor(builder42.dividerColor);
            }
            DateTimePicker dateTimePicker13 = this.datePicker;
            Intrinsics.checkNotNull(dateTimePicker13);
            Builder builder43 = this.builder;
            Intrinsics.checkNotNull(builder43);
            dateTimePicker13.setDividerColor(builder43.dividerColor);
        }
        TextView textView21 = this.tv_cancel;
        Intrinsics.checkNotNull(textView21);
        textView21.setOnClickListener(this);
        TextView textView22 = this.tv_submit;
        Intrinsics.checkNotNull(textView22);
        textView22.setOnClickListener(this);
        TextView textView23 = this.btn_today;
        Intrinsics.checkNotNull(textView23);
        textView23.setOnClickListener(this);
        DateTimePicker dateTimePicker14 = this.datePicker;
        Intrinsics.checkNotNull(dateTimePicker14);
        dateTimePicker14.setOnDateTimeChangedListener(new Function1() { // from class: com.loper7.date_time_picker.dialog.CardDatePickerDialog.onCreate.1

            @Override // Function1
            public /* bridge */ /* synthetic */ Object invoke(Object obj) {
                invoke(((Number) obj).longValue());
                return kotlin.Unit.INSTANCE;
            }

            public final void invoke(long j3) {
                String str2;
                CardDatePickerDialog.this.millisecond = j3;
                Calendar calendar = Calendar.getInstance();
                calendar.clear();
                calendar.setTimeInMillis(j3);
                Builder builder44 = CardDatePickerDialog.this.builder;
                Integer numValueOf = builder44 == null ? null : Integer.valueOf(builder44.chooseDateModel);
                if (numValueOf == null || numValueOf.intValue() != 1) {
                    TextView textView24 = CardDatePickerDialog.this.tv_choose_date;
                    if (textView24 == null) {
                        return;
                    }
                    StringUtils stringUtils = StringUtils.INSTANCE;
                    textView24.setText(Intrinsics.stringPlus(stringUtils.getWeek(j3), stringUtils.conversionTime(j3, "yyyy年MM月dd日 ")));
                    return;
                }
                Lunar companion = Lunar.Companion.getInstance(calendar);
                CardDatePickerDialog cardDatePickerDialog = CardDatePickerDialog.this;
                if (companion == null) {
                    str2 = "暂无农历信息";
                } else {
                    str2 = "农历 " + companion.getYearName() + companion.getMonthName() + companion.getDayName() + ' ' + StringUtils.INSTANCE.getWeek(j3);
                }
                TextView textView25 = cardDatePickerDialog.tv_choose_date;
                if (textView25 == null) {
                    return;
                }
                textView25.setText(Html.fromHtml(str2));
            }
        });
    }

    public void onStart() {
        super.onStart();
        BottomSheetBehavior<FrameLayout> bottomSheetBehavior = this.mBehavior;
        if (bottomSheetBehavior == null) {
            return;
        }
        bottomSheetBehavior.setState(3);
    }

    /* JADX WARN: 'this' call moved to the top of the method (can break code semantics) */
    public CardDatePickerDialog(Context context, Builder builder) {
        this(context);
        Intrinsics.checkNotNullParameter(context, "context");
        Intrinsics.checkNotNullParameter(builder, "builder");
        this.builder = builder;
    }
}
