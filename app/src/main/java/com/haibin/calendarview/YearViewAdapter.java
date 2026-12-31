package com.haibin.calendarview;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import androidx.recyclerview.widget.RecyclerView;
import java.util.Iterator;
import java.util.Map;

/* loaded from: classes2.dex */
final class YearViewAdapter extends BaseRecyclerAdapter<Month> {
    private v mDelegate;
    private int mItemHeight;
    private int mItemWidth;

    public static class YearViewHolder extends RecyclerView.ViewHolder {
        YearView mYearView;

        public YearViewHolder(View view, v vVar) {
            super(view);
            YearView yearView = (YearView) view;
            this.mYearView = yearView;
            yearView.setup(vVar);
        }
    }

    public YearViewAdapter(Context context) {
        super(context);
    }

    @Override // com.haibin.calendarview.BaseRecyclerAdapter
    public RecyclerView.ViewHolder onCreateDefaultViewHolder(ViewGroup viewGroup, int i10) {
        View yVar;
        if (TextUtils.isEmpty(this.mDelegate.S)) {
            yVar = new y(this.mContext);
        } else {
            try {
                yVar = (YearView) this.mDelegate.T.getConstructor(Context.class).newInstance(this.mContext);
            } catch (Exception e2) {
                e2.printStackTrace();
                yVar = new y(this.mContext);
            }
        }
        yVar.setLayoutParams(new RecyclerView.LayoutParams(-1, -1));
        return new YearViewHolder(yVar, this.mDelegate);
    }

    public final void setYearViewSize(int i10, int i11) {
        this.mItemWidth = i10;
        this.mItemHeight = i11;
    }

    public final void setup(v vVar) {
        this.mDelegate = vVar;
    }

    @Override // com.haibin.calendarview.BaseRecyclerAdapter
    public void onBindViewHolder(RecyclerView.ViewHolder viewHolder, Month month, int i10) {
        YearView yearView = ((YearViewHolder) viewHolder).mYearView;
        int year = month.getYear();
        int month2 = month.getMonth();
        yearView.p = year;
        yearView.q = month2;
        yearView.r = a0.i(year, month2, a0.h(year, month2), yearView.a.b);
        a0.l(yearView.p, yearView.q, yearView.a.b);
        int i11 = yearView.p;
        int i12 = yearView.q;
        v vVar = yearView.a;
        yearView.j = a0.s(i11, i12, vVar.h0, vVar.b);
        yearView.s = 6;
        Map map = yearView.a.m0;
        if (map != null && map.size() != 0) {
            Iterator it = yearView.j.iterator();
            while (it.hasNext()) {
                Calendar calendar = (Calendar) it.next();
                if (yearView.a.m0.containsKey(calendar.toString())) {
                    Calendar calendar2 = (Calendar) yearView.a.m0.get(calendar.toString());
                    if (calendar2 != null) {
                        calendar.setScheme(TextUtils.isEmpty(calendar2.getScheme()) ? yearView.a.V : calendar2.getScheme());
                        calendar.setSchemeColor(calendar2.getSchemeColor());
                        calendar.setSchemes(calendar2.getSchemes());
                    }
                } else {
                    calendar.setScheme("");
                    calendar.setSchemeColor(0);
                    calendar.setSchemes(null);
                }
            }
        }
        yearView.a(this.mItemWidth, this.mItemHeight);
    }
}
