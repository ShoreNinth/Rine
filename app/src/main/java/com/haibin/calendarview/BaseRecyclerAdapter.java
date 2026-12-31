package com.haibin.calendarview;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

/* loaded from: classes2.dex */
abstract class BaseRecyclerAdapter<T> extends RecyclerView.Adapter {
    Context mContext;
    LayoutInflater mInflater;
    private List<T> mItems = new ArrayList();
    private c onClickListener = new b(this);
    public d onItemClickListener;

    public BaseRecyclerAdapter(Context context) {
        this.mContext = context;
        this.mInflater = LayoutInflater.from(context);
    }

    public void addAll(List<T> list) {
        if (list == null || list.size() <= 0) {
            return;
        }
        this.mItems.addAll(list);
        notifyItemRangeInserted(this.mItems.size(), list.size());
    }

    public final void addItem(T t10) {
        if (t10 != null) {
            this.mItems.add(t10);
            notifyItemChanged(this.mItems.size());
        }
    }

    public final T getItem(int i10) {
        if (i10 < 0 || i10 >= this.mItems.size()) {
            return null;
        }
        return this.mItems.get(i10);
    }

    public int getItemCount() {
        return this.mItems.size();
    }

    public final List<T> getItems() {
        return this.mItems;
    }

    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder viewHolder, int i10) {
        onBindViewHolder(viewHolder, this.mItems.get(i10), i10);
    }

    public abstract void onBindViewHolder(RecyclerView.ViewHolder viewHolder, T t10, int i10);

    public abstract RecyclerView.ViewHolder onCreateDefaultViewHolder(ViewGroup viewGroup, int i10);

    @NonNull
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup viewGroup, int i10) {
        RecyclerView.ViewHolder viewHolderOnCreateDefaultViewHolder = onCreateDefaultViewHolder(viewGroup, i10);
        if (viewHolderOnCreateDefaultViewHolder != null) {
            viewHolderOnCreateDefaultViewHolder.itemView.setTag(viewHolderOnCreateDefaultViewHolder);
            viewHolderOnCreateDefaultViewHolder.itemView.setOnClickListener(this.onClickListener);
        }
        return viewHolderOnCreateDefaultViewHolder;
    }

    public void setOnItemClickListener(d dVar) {
        this.onItemClickListener = dVar;
    }
}
