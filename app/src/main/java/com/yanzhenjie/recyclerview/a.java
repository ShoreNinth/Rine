package com.yanzhenjie.recyclerview;

import android.view.View;
import androidx.recyclerview.widget.RecyclerView;

/* loaded from: classes2.dex */
public final class a implements View.OnClickListener {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ RecyclerView.ViewHolder f2308a;

    /* renamed from: b, reason: collision with root package name */
    public final /* synthetic */ AdapterWrapper f2309b;

    public a(AdapterWrapper adapterWrapper, RecyclerView.ViewHolder viewHolder) {
        this.f2309b = adapterWrapper;
        this.f2308a = viewHolder;
    }

    @Override // android.view.View.OnClickListener
    public final void onClick(View view) {
        this.f2309b.mOnItemClickListener.e(this.f2308a.getAdapterPosition(), view);
    }
}
