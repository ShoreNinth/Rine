package com.hjq.toast.config;

import android.view.View;
import android.widget.TextView;

/* loaded from: classes2.dex */
public interface IToast {
    void cancel();

    /**
     * 原版 APK 中该方法是接口默认实现（被 R8 下沉到合成类 c7.a），这里还原。
     */
    default TextView findMessageView(View view) {
        if (!(view instanceof TextView)) {
            View messageView = view.findViewById(android.R.id.message);
            if (messageView instanceof TextView) {
                return (TextView) messageView;
            }
            throw new IllegalArgumentException("You must include a TextView with an ID value of message"
                    + " (xml code: android:id=\"@android:id/message\", java code: view.setId(android.R.id.message))");
        }
        if (view.getId() == View.NO_ID) {
            view.setId(android.R.id.message);
        } else if (view.getId() != android.R.id.message) {
            throw new IllegalArgumentException("You must set the ID value of TextView to android.R.id.message");
        }
        return (TextView) view;
    }

    int getDuration();

    int getGravity();

    float getHorizontalMargin();

    float getVerticalMargin();

    View getView();

    int getXOffset();

    int getYOffset();

    void setDuration(int i10);

    void setGravity(int i10, int i11, int i12);

    void setMargin(float f3, float f7);

    void setText(int i10);

    void setText(CharSequence charSequence);

    void setView(View view);

    void show();
}
