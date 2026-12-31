package com.haibin.calendarview;

import android.content.Context;
import android.content.res.Resources;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/* loaded from: classes2.dex */
public class WeekBar extends LinearLayout {

    /* renamed from: a, reason: collision with root package name */
    public v a;

    public WeekBar(Context context) {
        super(context);
        if ("com.haibin.calendarview.WeekBar".equals(getClass().getName())) {
            LayoutInflater.from(context).inflate(d0.cv_week_bar, (ViewGroup) this, true);
        }
    }

    public final void a(int i10) throws Resources.NotFoundException {
        String str;
        if ("com.haibin.calendarview.WeekBar".equalsIgnoreCase(getClass().getName())) {
            int i11 = 0;
            while (i11 < getChildCount()) {
                TextView textView = (TextView) getChildAt(i11);
                String[] stringArray = getContext().getResources().getStringArray(b0.week_string_array);
                if (i10 == 1) {
                    str = stringArray[i11];
                } else {
                    if (i10 == 2) {
                        str = stringArray[i11 == 6 ? 0 : i11 + 1];
                    } else {
                        str = stringArray[i11 != 0 ? i11 - 1 : 6];
                    }
                }
                textView.setText(str);
                i11++;
            }
        }
    }

    @Override // android.widget.LinearLayout, android.view.View
    public final void onMeasure(int i10, int i11) {
        v vVar = this.a;
        super.onMeasure(i10, vVar != null ? View.MeasureSpec.makeMeasureSpec(vVar.g0, 1073741824) : View.MeasureSpec.makeMeasureSpec(a0.d(getContext(), 40.0f), 1073741824));
    }

    public void setTextColor(int i10) {
        for (int i11 = 0; i11 < getChildCount(); i11++) {
            ((TextView) getChildAt(i11)).setTextColor(i10);
        }
    }

    public void setTextSize(int i10) {
        for (int i11 = 0; i11 < getChildCount(); i11++) {
            ((TextView) getChildAt(i11)).setTextSize(0, i10);
        }
    }

    public void setup(v vVar) {
        this.a = vVar;
        if ("com.haibin.calendarview.WeekBar".equalsIgnoreCase(getClass().getName())) {
            setTextSize(this.a.N);
            setTextColor(vVar.g);
            setBackgroundColor(vVar.L);
            setPadding(vVar.w, 0, vVar.x, 0);
        }
    }
}
