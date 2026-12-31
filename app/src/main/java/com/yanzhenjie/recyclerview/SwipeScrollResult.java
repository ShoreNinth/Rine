package com.yanzhenjie.recyclerview;

/**
 * 滑动菜单的滚动目标位置。
 *
 * 说明：原版 APK 中该类被 R8 横向合并进 com.google.android.material.transition.c
 * （只有 int a、int b、boolean c 三个字段），这里按库内语义还原为独立类并改为可读字段名。
 */
public final class SwipeScrollResult {

    public int x;
    public int y;
    public boolean open;

    public SwipeScrollResult(int x, int y, boolean open) {
        this.x = x;
        this.y = y;
        this.open = open;
    }
}
