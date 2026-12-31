package com.ogaclejapan.smarttablayout.utils;

import android.content.Context;

/**
 * ViewPagerItems 的构造器（原反编译源码中被改名为 h7.b）。
 */
public class ViewPagerItemsBuilder {

    private final ViewPagerItems items;

    public ViewPagerItemsBuilder(Context context) {
        this.items = new ViewPagerItems(context);
    }

    public ViewPagerItemsBuilder add(int titleResId, int layoutResId) {
        return add(items.getContext().getString(titleResId), layoutResId);
    }

    public ViewPagerItemsBuilder add(CharSequence title, int layoutResId) {
        items.add(new ViewPagerItem(title, layoutResId));
        return this;
    }

    public ViewPagerItems create() {
        return items;
    }
}
