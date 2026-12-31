package com.hjq.toast.config;

import android.content.Context;
import android.view.Gravity;
import android.view.View;

/* loaded from: classes2.dex */
public interface IToastStyle<V extends View> {
    V createView(Context context);

    /**
     * 以下 5 个方法在原版 APK 中是接口默认实现，被 R8 下沉到了合成类 c7.b，
     * 这里还原为默认方法（取值与原实现一致）。
     */
    default int getGravity() {
        return Gravity.CENTER;
    }

    default float getHorizontalMargin() {
        return 0.0f;
    }

    default float getVerticalMargin() {
        return 0.0f;
    }

    default int getXOffset() {
        return 0;
    }

    default int getYOffset() {
        return 0;
    }
}
