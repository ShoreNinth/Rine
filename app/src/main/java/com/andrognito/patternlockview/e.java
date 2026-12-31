package com.andrognito.patternlockview;

import android.os.Parcel;
import android.os.Parcelable;
import com.andrognito.patternlockview.PatternLockView;

/* loaded from: classes.dex */
public final class e implements Parcelable.Creator {
    @Override // android.os.Parcelable.Creator
    public final Object createFromParcel(Parcel parcel) {
        PatternLockView.Dot dot = new PatternLockView.Dot();
        dot.f436b = parcel.readInt();
        dot.f435a = parcel.readInt();
        return dot;
    }

    @Override // android.os.Parcelable.Creator
    public final Object[] newArray(int i10) {
        return new PatternLockView.Dot[i10];
    }
}
