package com.ogaclejapan.smarttablayout.utils;

/**
 * SmartTabLayout 的 PagerItem 基类。
 *
 * 注：原版 APK 里该类被 R8 改名后挪到了 com.bumptech.glide.load.engine.bitmap_recycle.a
 * （反编译源码里 `PagerItems<T extends a>` 的 a 即本类），这里按上游语义还原为
 * 库内正常类名，仅保存标题。
 */
public abstract class PagerItem {

    private final CharSequence title;

    protected PagerItem(CharSequence title) {
        this.title = title;
    }

    public CharSequence getTitle() {
        return title;
    }
}
