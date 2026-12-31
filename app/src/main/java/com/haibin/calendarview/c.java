package com.haibin.calendarview;

import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

/* loaded from: classes2.dex */
public abstract class c implements View.OnClickListener {
    @Override // android.view.View.OnClickListener
    public final void onClick(View view) {
        RecyclerView.ViewHolder viewHolder = (RecyclerView.ViewHolder) view.getTag();
        int adapterPosition = viewHolder.getAdapterPosition();
        BaseRecyclerAdapter baseRecyclerAdapter = ((b) this).f2193a;
        if (baseRecyclerAdapter.onItemClickListener != null) {
            baseRecyclerAdapter.onItemClickListener.onItemClick(adapterPosition);
        }
    }
}
