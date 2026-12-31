package com.hjq.toast;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AppOpsManager;
import android.app.Application;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import com.hjq.toast.config.IToast;
import com.hjq.toast.config.IToastStrategy;
import com.hjq.toast.config.IToastStyle;
import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/* loaded from: classes2.dex */
public class ToastStrategy implements IToastStrategy {
    private static final int DEFAULT_DELAY_TIMEOUT = 200;
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    public static final int SHOW_STRATEGY_TYPE_IMMEDIATELY = 0;
    public static final int SHOW_STRATEGY_TYPE_QUEUE = 1;
    private Application mApplication;
    private final Object mCancelMessageToken;
    private volatile long mLastShowToastMillis;
    private final Object mShowMessageToken;
    private final int mShowStrategyType;
    private WeakReference<IToast> mToastReference;

    public class CancelToastRunnable implements Runnable {
        public /* synthetic */ CancelToastRunnable(ToastStrategy toastStrategy, int i10) {
            this();
        }

        @Override // java.lang.Runnable
        public void run() {
            IToast iToast = ToastStrategy.this.mToastReference != null ? (IToast) ToastStrategy.this.mToastReference.get() : null;
            if (iToast == null) {
                return;
            }
            iToast.cancel();
        }

        private CancelToastRunnable() {
        }
    }

    public class ShowToastRunnable implements Runnable {
        private final ToastParams mToastParams;

        public /* synthetic */ ShowToastRunnable(ToastStrategy toastStrategy, ToastParams toastParams, int i10) {
            this(toastParams);
        }

        @Override // java.lang.Runnable
        public void run() {
            IToast iToast = ToastStrategy.this.mToastReference != null ? (IToast) ToastStrategy.this.mToastReference.get() : null;
            if (iToast != null) {
                iToast.cancel();
            }
            IToast iToastCreateToast = ToastStrategy.this.createToast(this.mToastParams);
            ToastStrategy.this.mToastReference = new WeakReference(iToastCreateToast);
            iToastCreateToast.setDuration(this.mToastParams.duration);
            iToastCreateToast.setText(this.mToastParams.text);
            iToastCreateToast.show();
        }

        private ShowToastRunnable(ToastParams toastParams) {
            this.mToastParams = toastParams;
        }
    }

    public ToastStrategy() {
        this(0);
    }

    @SuppressLint({"PrivateApi"})
    public boolean areNotificationsEnabled(Context context) throws NoSuchMethodException, SecurityException {
        if (Build.VERSION.SDK_INT >= 24) {
            return ((NotificationManager) context.getSystemService(NotificationManager.class)).areNotificationsEnabled();
        }
        AppOpsManager appOpsManager = (AppOpsManager) context.getSystemService("appops");
        try {
            Class<?> cls = appOpsManager.getClass();
            Class<?> cls2 = Integer.TYPE;
            Method method = cls.getMethod("checkOpNoThrow", cls2, cls2, String.class);
            Integer num = (Integer) appOpsManager.getClass().getDeclaredField("OP_POST_NOTIFICATION").get(Integer.class);
            num.getClass();
            return ((Integer) method.invoke(appOpsManager, num, Integer.valueOf(context.getApplicationInfo().uid), context.getPackageName())).intValue() == 0;
        } catch (IllegalAccessException | NoSuchFieldException | NoSuchMethodException | RuntimeException | InvocationTargetException e2) {
            e2.printStackTrace();
            return true;
        }
    }

    @Override // com.hjq.toast.config.IToastStrategy
    public void cancelToast() {
        Handler handler = HANDLER;
        handler.removeCallbacksAndMessages(this.mCancelMessageToken);
        handler.postAtTime(new CancelToastRunnable(this, 0), this.mCancelMessageToken, SystemClock.uptimeMillis());
    }

    @Override // com.hjq.toast.config.IToastStrategy
    public IToast createToast(ToastParams toastParams) {
        IToast globalToast = null;
        Activity foregroundActivity = getForegroundActivity();
        if (toastParams.crossPageShow || !isActivityAvailable(foregroundActivity)) {
            int i10 = Build.VERSION.SDK_INT;
            try {
                globalToast = Settings.canDrawOverlays(this.mApplication) ? new GlobalToast(this.mApplication) : i10 == 25 ? new SafeToast(this.mApplication) : (i10 >= 29 || areNotificationsEnabled(this.mApplication)) ? new SystemToast(this.mApplication) : new NotificationToast(this.mApplication);
            } catch (Throwable th) {
            }
        } else {
            globalToast = new ActivityToast(foregroundActivity);
        }
        if (!isSupportToastStyle(globalToast) && onlyShowSystemToastStyle()) {
            return globalToast;
        }
        diyToastStyle(globalToast, toastParams.style);
        return globalToast;
    }

    public void diyToastStyle(IToast iToast, IToastStyle<?> iToastStyle) {
        iToast.setView(iToastStyle.createView(this.mApplication));
        iToast.setGravity(iToastStyle.getGravity(), iToastStyle.getXOffset(), iToastStyle.getYOffset());
        iToast.setMargin(iToastStyle.getHorizontalMargin(), iToastStyle.getVerticalMargin());
    }

    public int generateToastWaitMillis(ToastParams toastParams) {
        int i10 = toastParams.duration;
        if (i10 == 0) {
            return 1000;
        }
        return i10 == 1 ? 1500 : 0;
    }

    public Activity getForegroundActivity() {
        return ActivityStack.getInstance().getForegroundActivity();
    }

    public boolean isActivityAvailable(Activity activity) {
        if (activity == null || activity.isFinishing()) {
            return false;
        }
        return !activity.isDestroyed();
    }

    @SuppressLint({"PrivateApi"})
    public boolean isChangeEnabledCompat(long j3) throws NoSuchMethodException, SecurityException {
        if (Build.VERSION.SDK_INT < 30) {
            return true;
        }
        try {
            Method method = Class.forName("android.app.compat.CompatChanges").getMethod("isChangeEnabled", Long.TYPE);
            method.setAccessible(true);
            return Boolean.parseBoolean(String.valueOf(method.invoke(null, Long.valueOf(j3))));
        } catch (ClassNotFoundException | IllegalAccessException | NoSuchMethodException | InvocationTargetException e2) {
            e2.printStackTrace();
            return false;
        }
    }

    public boolean isSupportToastStyle(IToast iToast) {
        return (iToast instanceof CustomToast) || Build.VERSION.SDK_INT < 30 || this.mApplication.getApplicationInfo().targetSdkVersion < 30;
    }

    public boolean onlyShowSystemToastStyle() {
        try {
            return isChangeEnabledCompat(147798919L);
        } catch (Throwable th) {
    throw new IllegalStateException(th);
        }
    }

    @Override // com.hjq.toast.config.IToastStrategy
    public void registerStrategy(Application application) {
        this.mApplication = application;
    }

    @Override // com.hjq.toast.config.IToastStrategy
    public void showToast(ToastParams toastParams) {
        int i10 = this.mShowStrategyType;
        int i11 = 0;
        int i12 = DEFAULT_DELAY_TIMEOUT;
        if (i10 == 0) {
            Handler handler = HANDLER;
            handler.removeCallbacksAndMessages(this.mShowMessageToken);
            long jUptimeMillis = SystemClock.uptimeMillis() + toastParams.delayMillis;
            if (toastParams.crossPageShow) {
                i12 = 0;
            }
            handler.postAtTime(new ShowToastRunnable(this, toastParams, i11), this.mShowMessageToken, jUptimeMillis + i12);
            return;
        }
        if (i10 != 1) {
            return;
        }
        long jUptimeMillis2 = SystemClock.uptimeMillis() + toastParams.delayMillis;
        if (toastParams.crossPageShow) {
            i12 = 0;
        }
        long j3 = jUptimeMillis2 + i12;
        long jGenerateToastWaitMillis = generateToastWaitMillis(toastParams);
        if (j3 < this.mLastShowToastMillis + jGenerateToastWaitMillis) {
            j3 = this.mLastShowToastMillis + jGenerateToastWaitMillis;
        }
        HANDLER.postAtTime(new ShowToastRunnable(this, toastParams, i11), this.mShowMessageToken, j3);
        this.mLastShowToastMillis = j3;
    }

    public ToastStrategy(int i10) {
        this.mShowMessageToken = new Object();
        this.mCancelMessageToken = new Object();
        this.mShowStrategyType = i10;
        if (i10 != 0 && i10 != 1) {
            throw new IllegalArgumentException("Please don't pass non-existent toast show strategy");
        }
    }
}
