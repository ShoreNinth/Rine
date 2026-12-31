package com.ogaclejapan.smarttablayout.utils.v4;

import android.content.Context;
import android.os.Bundle;

import androidx.fragment.app.Fragment;

/**
 * FragmentPagerItems 的构造器（原反编译源码中被改名为 i7.b）。
 */
public class FragmentPagerItemsBuilder {

    private final FragmentPagerItems items;

    public FragmentPagerItemsBuilder(Context context) {
        this.items = new FragmentPagerItems(context);
    }

    public FragmentPagerItemsBuilder add(int titleResId, Class<? extends Fragment> clazz, Bundle args) {
        items.add(new FragmentPagerItem(items.getContext().getString(titleResId), clazz.getName(), args));
        return this;
    }

    public FragmentPagerItemsBuilder add(Class<? extends Fragment> clazz, int titleResId) {
        items.add(new FragmentPagerItem(items.getContext().getString(titleResId), clazz.getName(), new Bundle()));
        return this;
    }

    public FragmentPagerItems create() {
        return items;
    }
}
