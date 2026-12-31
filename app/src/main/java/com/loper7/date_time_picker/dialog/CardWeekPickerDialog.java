package com.loper7.date_time_picker.dialog;


import dev.shoreninth.rine.R;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.ColorInt;
import androidx.core.content.ContextCompat;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function1;
import kotlin.jvm.functions.Function2;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.loper7.date_time_picker.dialog.CardWeekPickerDialog;
import com.loper7.date_time_picker.ext.CalendarExtKt;
import com.loper7.date_time_picker.ext.ListExtKt;
import com.loper7.date_time_picker.number_picker.NumberPicker;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import kotlin.Lazy;
import kotlin.jvm.internal.DefaultConstructorMarker;
import kotlin.jvm.internal.Intrinsics;

/* loaded from: classes2.dex */
public class CardWeekPickerDialog extends BottomSheetDialog implements View.OnClickListener {
    public static final int CARD = 0;
    public static final int CUBE = 1;
    public static final Companion Companion = new Companion(null);
    public static final int STACK = 2;
    private Builder builder;
    private final Lazy calendar$delegate;
    private final Lazy divider_bottom$delegate;
    private final Lazy divider_line$delegate;
    private final Lazy linear_bg$delegate;
    private BottomSheetBehavior<FrameLayout> mBehavior;
    private final Lazy np_week$delegate;
    private final Lazy tv_cancel$delegate;
    private final Lazy tv_submit$delegate;
    private final Lazy tv_title$delegate;
    private List<List<Long>> weeksData;

    public static final class Builder {
        public int assistColor;
        public String cancelText;
        public String chooseText;
        private Context context;
        public long defaultMillisecond;
        public int dividerColor;
        public boolean endContain;
        public long endMillisecond;
        public Function1 formatter;
        public int model;
        public Function0 onCancelListener;
        public Function2 onChooseListener;
        public boolean startContain;
        public long startMillisecond;
        public int themeColor;
        public String titleValue;
        public boolean wrapSelectorWheel;

        public Builder(Context context) {
            Intrinsics.checkNotNullParameter(context, "context");
            this.context = context;
            this.cancelText = "取消";
            this.chooseText = "确定";
            this.wrapSelectorWheel = true;
            this.startContain = true;
            this.endContain = true;
        }

        public static /* synthetic */ Builder setEndMillisecond$default(Builder builder, long j3, boolean z4, int i10, Object obj) {
            if ((i10 & 2) != 0) {
                z4 = true;
            }
            return builder.setEndMillisecond(j3, z4);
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

        public static /* synthetic */ Builder setOnChoose$default(Builder builder, String str, Function2 cVar, int i10, Object obj) {
            if ((i10 & 1) != 0) {
                str = "确定";
            }
            if ((i10 & 2) != 0) {
                cVar = null;
            }
            return builder.setOnChoose(str, cVar);
        }

        public static /* synthetic */ Builder setStartMillisecond$default(Builder builder, long j3, boolean z4, int i10, Object obj) {
            if ((i10 & 2) != 0) {
                z4 = true;
            }
            return builder.setStartMillisecond(j3, z4);
        }

        public final CardWeekPickerDialog build() {
            return new CardWeekPickerDialog(this.context, this);
        }

        public final Builder setAssistColor(@ColorInt int i10) {
            this.assistColor = i10;
            return this;
        }

        public final Builder setBackGroundModel(int i10) {
            this.model = i10;
            return this;
        }

        public final Builder setDefaultMillisecond(long j3) {
            this.defaultMillisecond = j3;
            return this;
        }

        public final Builder setDividerColor(@ColorInt int i10) {
            this.dividerColor = i10;
            return this;
        }

        public final Builder setEndMillisecond(long j3, boolean z4) {
            this.endMillisecond = j3;
            this.endContain = z4;
            return this;
        }

        public final Builder setFormatter(Function1 bVar) {
            Intrinsics.checkNotNullParameter(bVar, "formatter");
            this.formatter = bVar;
            return this;
        }

        public final Builder setOnCancel(String str, Function0 aVar) {
            Intrinsics.checkNotNullParameter(str, "text");
            this.onCancelListener = aVar;
            this.cancelText = str;
            return this;
        }

        public final Builder setOnChoose(String str, Function2 cVar) {
            Intrinsics.checkNotNullParameter(str, "text");
            this.onChooseListener = cVar;
            this.chooseText = str;
            return this;
        }

        public final Builder setStartMillisecond(long j3, boolean z4) {
            this.startMillisecond = j3;
            this.startContain = z4;
            return this;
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

        public final Builder setWrapSelectorWheel(boolean z4) {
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
            return (Builder) kotlin.LazyKt.lazy(new Function0() { // from class: com.loper7.date_time_picker.dialog.CardWeekPickerDialog$Companion$builder$1
                /* JADX WARN: 'super' call moved to the top of the method (can break code semantics) */

                @Override // Function0
                /* renamed from: invoke */
                public final CardWeekPickerDialog.Builder invoke() {
                    return new CardWeekPickerDialog.Builder(context);
                }
            }).getValue();
        }

        private Companion() {
        }
    }

    /* JADX WARN: 'super' call moved to the top of the method (can break code semantics) */
    public CardWeekPickerDialog(Context context) {
        super(context);
        Intrinsics.checkNotNullParameter(context, "context");
        this.np_week$delegate = kotlin.LazyKt.lazy(new Function0() { // from class: com.loper7.date_time_picker.dialog.CardWeekPickerDialog$np_week$2

            @Override // Function0
            /* renamed from: invoke */
            public final NumberPicker invoke() {
                return (NumberPicker) CardWeekPickerDialog.this.getDelegate().findViewById(R.id.np_week);
            }
        });
        this.tv_cancel$delegate = kotlin.LazyKt.lazy(new Function0() { // from class: com.loper7.date_time_picker.dialog.CardWeekPickerDialog$tv_cancel$2

            @Override // Function0
            /* renamed from: invoke */
            public final TextView invoke() {
                return (TextView) CardWeekPickerDialog.this.getDelegate().findViewById(R.id.dialog_cancel);
            }
        });
        this.tv_submit$delegate = kotlin.LazyKt.lazy(new Function0() { // from class: com.loper7.date_time_picker.dialog.CardWeekPickerDialog$tv_submit$2

            @Override // Function0
            /* renamed from: invoke */
            public final TextView invoke() {
                return (TextView) CardWeekPickerDialog.this.getDelegate().findViewById(R.id.dialog_submit);
            }
        });
        this.tv_title$delegate = kotlin.LazyKt.lazy(new Function0() { // from class: com.loper7.date_time_picker.dialog.CardWeekPickerDialog$tv_title$2

            @Override // Function0
            /* renamed from: invoke */
            public final TextView invoke() {
                return (TextView) CardWeekPickerDialog.this.getDelegate().findViewById(R.id.tv_title);
            }
        });
        this.linear_bg$delegate = kotlin.LazyKt.lazy(new Function0() { // from class: com.loper7.date_time_picker.dialog.CardWeekPickerDialog$linear_bg$2

            @Override // Function0
            /* renamed from: invoke */
            public final LinearLayout invoke() {
                return (LinearLayout) CardWeekPickerDialog.this.getDelegate().findViewById(R.id.linear_bg);
            }
        });
        this.divider_bottom$delegate = kotlin.LazyKt.lazy(new Function0() { // from class: com.loper7.date_time_picker.dialog.CardWeekPickerDialog$divider_bottom$2

            @Override // Function0
            /* renamed from: invoke */
            public final View invoke() {
                return CardWeekPickerDialog.this.getDelegate().findViewById(R.id.divider_bottom);
            }
        });
        this.divider_line$delegate = kotlin.LazyKt.lazy(new Function0() { // from class: com.loper7.date_time_picker.dialog.CardWeekPickerDialog$divider_line$2

            @Override // Function0
            /* renamed from: invoke */
            public final View invoke() {
                return CardWeekPickerDialog.this.getDelegate().findViewById(R.id.dialog_select_border);
            }
        });
        this.calendar$delegate = kotlin.LazyKt.lazy(new Function0() { // from class: com.loper7.date_time_picker.dialog.CardWeekPickerDialog$calendar$2
            @Override // Function0
            /* renamed from: invoke */
            public final Calendar invoke() {
                return Calendar.getInstance();
            }
        });
        this.weeksData = new ArrayList();
        this.builder = Companion.builder(context);
    }

    private final Calendar getCalendar() {
        return (Calendar) this.calendar$delegate.getValue();
    }

    private final View getDivider_bottom() {
        return (View) this.divider_bottom$delegate.getValue();
    }

    private final View getDivider_line() {
        return (View) this.divider_line$delegate.getValue();
    }

    private final LinearLayout getLinear_bg() {
        return (LinearLayout) this.linear_bg$delegate.getValue();
    }

    private final NumberPicker getNp_week() {
        return (NumberPicker) this.np_week$delegate.getValue();
    }

    private final TextView getTv_cancel() {
        return (TextView) this.tv_cancel$delegate.getValue();
    }

    private final TextView getTv_submit() {
        return (TextView) this.tv_submit$delegate.getValue();
    }

    private final TextView getTv_title() {
        return (TextView) this.tv_title$delegate.getValue();
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* renamed from: onCreate$lambda-2$lambda-1, reason: not valid java name */
    public static final String m278onCreate$lambda2$lambda1(CardWeekPickerDialog cardWeekPickerDialog, int i10) {
        Intrinsics.checkNotNullParameter(cardWeekPickerDialog, "this$0");
        List<String> formatList = ListExtKt.toFormatList(cardWeekPickerDialog.weeksData.get(i10 - 1), "yyyy/MM/dd");
        return ((String) kotlin.collections.CollectionsKt.first(formatList)) + "  -  " + ((String) kotlin.collections.CollectionsKt.last(formatList));
    }

    @Override // android.view.View.OnClickListener
    public void onClick(View view) {
        Builder builder;
        Function0 aVar;
        Builder builder2;
        Function2 cVar;
        Intrinsics.checkNotNullParameter(view, "v");
        dismiss();
        int id = view.getId();
        if (id == R.id.dialog_submit) {
            NumberPicker np_week = getNp_week();
            if (np_week != null && (builder2 = this.builder) != null && (cVar = builder2.onChooseListener) != null) {
                List<Long> list = this.weeksData.get(np_week.getValue() - 1);
                String str = np_week.getFormatter().format(np_week.getValue());
                Intrinsics.checkNotNullParameter(str, "formatter.format(value)");
                cVar.invoke(list, str);
            }
        } else if (id == R.id.dialog_cancel && (builder = this.builder) != null && (aVar = builder.onCancelListener) != null) {
            aVar.invoke();
        }
        dismiss();
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void onCreate(Bundle bundle) {
        Function1 bVar;
        setContentView(R.layout.dt_dialog_week_picker);
        super.onCreate(bundle);
        FrameLayout frameLayout = (FrameLayout) getDelegate().findViewById(R.id.design_bottom_sheet);
        Intrinsics.checkNotNull(frameLayout);
        frameLayout.setBackgroundColor(0);
        this.mBehavior = BottomSheetBehavior.from(frameLayout);
        Calendar calendar = getCalendar();
        Intrinsics.checkNotNullParameter(calendar, "calendar");
        this.weeksData = CalendarExtKt.getWeeks$default(calendar, 0L, 0L, false, false, 15, null);
        Builder builder = this.builder;
        if (builder != null) {
            Calendar calendar2 = getCalendar();
            Intrinsics.checkNotNullParameter(calendar2, "calendar");
            try {
                this.weeksData = CalendarExtKt.getWeeks(calendar2, builder.startMillisecond, builder.endMillisecond, builder.startContain, builder.endContain);
            } catch (Throwable th) {
                throw new IllegalStateException(th);
            }
            if (builder.model != 0) {
                LinearLayout linear_bg = getLinear_bg();
                Intrinsics.checkNotNull(linear_bg);
                LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(linear_bg.getLayoutParams());
                int i10 = builder.model;
                if (i10 == 0) {
                    Context context = getContext();
                    Intrinsics.checkNotNullParameter(context, "context");
                    int iG = (int) ((12.0f) * context.getResources().getDisplayMetrics().density + 0.5f);
                    Context context2 = getContext();
                    Intrinsics.checkNotNullParameter(context2, "context");
                    int iG2 = (int) ((12.0f) * context2.getResources().getDisplayMetrics().density + 0.5f);
                    Context context3 = getContext();
                    Intrinsics.checkNotNullParameter(context3, "context");
                    int iG3 = (int) ((12.0f) * context3.getResources().getDisplayMetrics().density + 0.5f);
                    Context context4 = getContext();
                    Intrinsics.checkNotNullParameter(context4, "context");
                    layoutParams.setMargins(iG, iG2, iG3, (int) ((12.0f) * context4.getResources().getDisplayMetrics().density + 0.5f));
                    LinearLayout linear_bg2 = getLinear_bg();
                    Intrinsics.checkNotNull(linear_bg2);
                    linear_bg2.setLayoutParams(layoutParams);
                    LinearLayout linear_bg3 = getLinear_bg();
                    Intrinsics.checkNotNull(linear_bg3);
                    linear_bg3.setBackgroundResource(R.drawable.shape_bg_round_white_5);
                } else if (i10 == 1) {
                    layoutParams.setMargins(0, 0, 0, 0);
                    LinearLayout linear_bg4 = getLinear_bg();
                    Intrinsics.checkNotNull(linear_bg4);
                    linear_bg4.setLayoutParams(layoutParams);
                    LinearLayout linear_bg5 = getLinear_bg();
                    Intrinsics.checkNotNull(linear_bg5);
                    linear_bg5.setBackgroundColor(ContextCompat.getColor(getContext(), R.color.colorTextWhite));
                } else if (i10 != 2) {
                    layoutParams.setMargins(0, 0, 0, 0);
                    LinearLayout linear_bg6 = getLinear_bg();
                    Intrinsics.checkNotNull(linear_bg6);
                    linear_bg6.setLayoutParams(layoutParams);
                    LinearLayout linear_bg7 = getLinear_bg();
                    Intrinsics.checkNotNull(linear_bg7);
                    linear_bg7.setBackgroundResource(builder.model);
                } else {
                    layoutParams.setMargins(0, 0, 0, 0);
                    LinearLayout linear_bg8 = getLinear_bg();
                    Intrinsics.checkNotNull(linear_bg8);
                    linear_bg8.setLayoutParams(layoutParams);
                    LinearLayout linear_bg9 = getLinear_bg();
                    Intrinsics.checkNotNull(linear_bg9);
                    linear_bg9.setBackgroundResource(R.drawable.shape_bg_top_round_white_15);
                }
            }
            String str = builder.titleValue;
            if (str == null || str.length() == 0) {
                TextView tv_title = getTv_title();
                Intrinsics.checkNotNull(tv_title);
                tv_title.setVisibility(8);
            } else {
                TextView tv_title2 = getTv_title();
                if (tv_title2 != null) {
                    tv_title2.setText(builder.titleValue);
                }
                TextView tv_title3 = getTv_title();
                if (tv_title3 != null) {
                    tv_title3.setVisibility(0);
                }
            }
            TextView tv_cancel = getTv_cancel();
            if (tv_cancel != null) {
                tv_cancel.setText(builder.cancelText);
            }
            TextView tv_submit = getTv_submit();
            if (tv_submit != null) {
                tv_submit.setText(builder.chooseText);
            }
            if (builder.themeColor != 0) {
                TextView tv_submit2 = getTv_submit();
                Intrinsics.checkNotNull(tv_submit2);
                tv_submit2.setTextColor(builder.themeColor);
                NumberPicker np_week = getNp_week();
                Intrinsics.checkNotNull(np_week);
                np_week.setSelectedTextColor(builder.themeColor);
            }
            Builder builder2 = this.builder;
            Intrinsics.checkNotNull(builder2);
            if (builder2.assistColor != 0) {
                TextView tv_title4 = getTv_title();
                if (tv_title4 != null) {
                    Builder builder3 = this.builder;
                    Intrinsics.checkNotNull(builder3);
                    tv_title4.setTextColor(builder3.assistColor);
                }
                TextView tv_cancel2 = getTv_cancel();
                if (tv_cancel2 != null) {
                    Builder builder4 = this.builder;
                    Intrinsics.checkNotNull(builder4);
                    tv_cancel2.setTextColor(builder4.assistColor);
                }
                NumberPicker np_week2 = getNp_week();
                Intrinsics.checkNotNull(np_week2);
                Builder builder5 = this.builder;
                Intrinsics.checkNotNull(builder5);
                np_week2.setTextColor(builder5.assistColor);
            }
            Builder builder6 = this.builder;
            Intrinsics.checkNotNull(builder6);
            if (builder6.dividerColor != 0) {
                View divider_bottom = getDivider_bottom();
                if (divider_bottom != null) {
                    Builder builder7 = this.builder;
                    Intrinsics.checkNotNull(builder7);
                    divider_bottom.setBackgroundColor(builder7.dividerColor);
                }
                View divider_line = getDivider_line();
                if (divider_line != null) {
                    Builder builder8 = this.builder;
                    Intrinsics.checkNotNull(builder8);
                    divider_line.setBackgroundColor(builder8.dividerColor);
                }
                NumberPicker np_week3 = getNp_week();
                Intrinsics.checkNotNull(np_week3);
                Builder builder9 = this.builder;
                Intrinsics.checkNotNull(builder9);
                np_week3.setDividerColor(builder9.dividerColor);
            }
        }
        NumberPicker np_week4 = getNp_week();
        if (np_week4 != null) {
            List<List<Long>> list = this.weeksData;
            if (list == null || list.isEmpty()) {
                return;
            }
            np_week4.setMinValue(1);
            np_week4.setMaxValue(this.weeksData.size());
            List<List<Long>> list2 = this.weeksData;
            Builder builder10 = this.builder;
            NumberPicker.Formatter formatter = null;
            np_week4.setValue(ListExtKt.index(list2, builder10 == null ? null : Long.valueOf(builder10.defaultMillisecond)) + 1);
            np_week4.setFocusable(true);
            np_week4.setFocusableInTouchMode(true);
            np_week4.setDescendantFocusability(393216);
            Builder builder11 = this.builder;
            np_week4.setWrapSelectorWheel(builder11 != null ? builder11.wrapSelectorWheel : true);
            Builder builder12 = this.builder;
            if (builder12 != null && (bVar = builder12.formatter) != null) {
                formatter = (NumberPicker.Formatter) bVar.invoke(this.weeksData);
            }
            if (formatter == null) {
                formatter = new NumberPicker.Formatter() { // from class: com.loper7.date_time_picker.dialog.a
                    @Override // com.loper7.date_time_picker.number_picker.NumberPicker.Formatter
                    public final String format(int i11) {
                        return CardWeekPickerDialog.m278onCreate$lambda2$lambda1(CardWeekPickerDialog.this, i11);
                    }
                };
            }
            np_week4.setFormatter(formatter);
        }
        TextView tv_cancel3 = getTv_cancel();
        Intrinsics.checkNotNull(tv_cancel3);
        tv_cancel3.setOnClickListener(this);
        TextView tv_submit3 = getTv_submit();
        Intrinsics.checkNotNull(tv_submit3);
        tv_submit3.setOnClickListener(this);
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
    public CardWeekPickerDialog(Context context, Builder builder) {
        this(context);
        Intrinsics.checkNotNullParameter(context, "context");
        Intrinsics.checkNotNullParameter(builder, "builder");
        this.builder = builder;
    }
}
