package com.thegrizzlylabs.sardineandroid.report;

/* loaded from: classes2.dex */
public enum SyncCollectionReportSyncLevel {
    LEVEL_1("1"),
    LEVEL_INFINITY("infinite");

    private final String value;

    SyncCollectionReportSyncLevel(String str) {
        this.value = str;
    }

    @Override // java.lang.Enum
    public String toString() {
        return this.value;
    }
}
