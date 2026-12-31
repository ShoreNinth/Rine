package com.ogaclejapan.smarttablayout.utils.v4;

import android.os.Bundle;

import com.ogaclejapan.smarttablayout.utils.PagerItem;

/**
 * Fragment 的单个页面项（原反编译源码中被改名为 i7.a）。
 */
public class FragmentPagerItem extends PagerItem {

    public final String className;
    public final Bundle args;

    public FragmentPagerItem(CharSequence title, String className, Bundle args) {
        super(title);
        this.className = className;
        this.args = args;
    }
}
