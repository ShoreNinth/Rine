package com.ogaclejapan.smarttablayout.utils.v4;

import android.content.Context;
import android.os.Bundle;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.collection.SparseArrayCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentPagerAdapter;
import java.lang.ref.WeakReference;

/* loaded from: classes2.dex */
public class FragmentPagerItemAdapter extends FragmentPagerAdapter {
    private final SparseArrayCompat<WeakReference<Fragment>> holder;
    private final FragmentPagerItems pages;

    public FragmentPagerItemAdapter(FragmentManager fragmentManager, FragmentPagerItems fragmentPagerItems) {
        super(fragmentManager);
        this.pages = fragmentPagerItems;
        this.holder = new SparseArrayCompat<>(fragmentPagerItems.size());
    }

    public void destroyItem(@NonNull ViewGroup viewGroup, int i10, @NonNull Object obj) {
        this.holder.remove(i10);
        super.destroyItem(viewGroup, i10, obj);
    }

    public int getCount() {
        return this.pages.size();
    }

    public Fragment getItem(int i10) {
        FragmentPagerItem pagerItem = getPagerItem(i10);
        Context context = this.pages.getContext();
        Bundle bundle = pagerItem.args;
        bundle.putInt("FragmentPagerItem:Position", i10);
        return Fragment.instantiate(context, pagerItem.className, bundle);
    }

    public Fragment getPage(int i10) {
        WeakReference weakReference = (WeakReference) this.holder.get(i10);
        if (weakReference != null) {
            return (Fragment) weakReference.get();
        }
        return null;
    }

    public CharSequence getPageTitle(int i10) {
        return getPagerItem(i10).getTitle().toString();
    }

    public float getPageWidth(int i10) {
        return super/*androidx.viewpager.widget.PagerAdapter*/.getPageWidth(i10);
    }

    /* JADX WARN: Multi-variable type inference failed */
    public FragmentPagerItem getPagerItem(int i10) {
        return this.pages.get(i10);
    }

    @NonNull
    public Object instantiateItem(@NonNull ViewGroup viewGroup, int i10) {
        Object objInstantiateItem = super.instantiateItem(viewGroup, i10);
        if (objInstantiateItem instanceof Fragment) {
            this.holder.put(i10, new WeakReference((Fragment) objInstantiateItem));
        }
        return objInstantiateItem;
    }
}
