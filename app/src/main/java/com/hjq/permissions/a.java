package com.hjq.permissions;

import android.app.Activity;
import java.util.ArrayList;
import java.util.List;

/* loaded from: classes2.dex */
public abstract /* synthetic */ class a {
    public static void a(IPermissionInterceptor iPermissionInterceptor, Activity activity, List list, List list2, boolean z4, OnPermissionCallback onPermissionCallback) {
        if (onPermissionCallback == null) {
            return;
        }
        onPermissionCallback.onDenied(list2, z4);
    }

    public static void c(IPermissionInterceptor iPermissionInterceptor, Activity activity, List list, List list2, boolean z4, OnPermissionCallback onPermissionCallback) {
        if (onPermissionCallback == null) {
            return;
        }
        onPermissionCallback.onGranted(list2, z4);
    }

    public static void d(IPermissionInterceptor iPermissionInterceptor, Activity activity, List list, OnPermissionCallback onPermissionCallback) {
        PermissionFragment.launch(activity, new ArrayList(list), iPermissionInterceptor, onPermissionCallback);
    }

    public static void b(IPermissionInterceptor iPermissionInterceptor, Activity activity, List list, boolean z4, OnPermissionCallback onPermissionCallback) {
    }
}
