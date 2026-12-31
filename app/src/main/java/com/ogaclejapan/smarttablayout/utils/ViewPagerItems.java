package com.ogaclejapan.smarttablayout.utils;

import android.content.Context;

/* loaded from: classes2.dex */
public class ViewPagerItems extends PagerItems<ViewPagerItem> {
    public ViewPagerItems(Context context) {
        super(context);
    }

    public static ViewPagerItemsBuilder with(Context context) {
        return new ViewPagerItemsBuilder(context);
    }
}
