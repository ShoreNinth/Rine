package com.yanzhenjie.recyclerview;

import android.view.View;
import androidx.recyclerview.widget.RecyclerView;

/* loaded from: classes2.dex */
public final class b implements View.OnLongClickListener {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ RecyclerView.ViewHolder f2310a;

    /* renamed from: b, reason: collision with root package name */
    public final /* synthetic */ AdapterWrapper f2311b;

    public b(AdapterWrapper adapterWrapper, RecyclerView.ViewHolder viewHolder) {
        this.f2311b = adapterWrapper;
        this.f2310a = viewHolder;
    }

    @Override // android.view.View.OnLongClickListener
    public final boolean onLongClick(View view) {
        this.f2311b.mOnItemLongClickListener.b(this.f2310a.getAdapterPosition(), view);
        return true;
    }
}
