package com.andrognito.patternlockview.listener;

import com.andrognito.patternlockview.PatternLockView.Dot;

import java.util.List;

/**
 * PatternLockView 的解锁过程回调。
 *
 * 说明：原版 APK 中该接口被 R8 合并成 r1.a，实现类被折叠进业务类 LockActivity，
 * 反编译源码里只剩业务分支；这里按库的上游 API 还原。
 */
public interface PatternLockViewListener {

    void onStarted();

    void onProgress(List<Dot> progressPattern);

    void onComplete(List<Dot> pattern);

    void onCleared();
}
