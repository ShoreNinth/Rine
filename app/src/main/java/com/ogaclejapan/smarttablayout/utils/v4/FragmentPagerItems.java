package com.ogaclejapan.smarttablayout.utils.v4;

import android.content.Context;
import com.ogaclejapan.smarttablayout.utils.PagerItems;

/* loaded from: classes2.dex */
public class FragmentPagerItems extends PagerItems<FragmentPagerItem> {
    public FragmentPagerItems(Context context) {
        super(context);
    }

    public static FragmentPagerItemsBuilder with(Context context) {
        return new FragmentPagerItemsBuilder(context);
    }
}
