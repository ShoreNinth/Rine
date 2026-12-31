# Category and account pickers look up saved drawable names through R.drawable.
-keep class dev.shoreninth.rine.R$drawable { public static <fields>; }

# CalendarView constructs the week bar and page views with getConstructor(Context.class).
-keepclassmembers class com.haibin.calendarview.* extends android.view.View {
    public <init>(android.content.Context);
}
# The month_view XML attribute names this class for Class.forName().
-keep class dev.shoreninth.rine.detail.widget.DetailCalendarMonthView {
    public <init>(android.content.Context);
}

# Settings use class-name intents. WorkManager stores worker names in its database.
-keepnames class dev.shoreninth.rine.** extends android.app.Activity
-keep class dev.shoreninth.rine.** extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Gson uses these field names in backups, filters, templates and saved preferences.
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
-keep class com.google.gson.reflect.TypeToken
-keep class * extends com.google.gson.reflect.TypeToken
-keep class dev.shoreninth.rine.data.entity.** { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.transfer.backup.BackupSnapshot { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.transfer.export.ExportConfig { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.transfer.import.ImportBatch { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.auto.data.AutoSourceConfig { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.auto.parser.ParserModel { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.auto.parser.AutoDraftModel { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.auto.parser.MultiAccountItem { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.auto.parser.ParsedDetail { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.budget.cycle.CycleDetailModel { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.detail.extra.InstallmentItem { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.detail.extra.InstallmentCustom* { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.detail.extra.RefundRecord { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.extra.CommonRemark { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.extra.DetailFilter { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.extra.SavedFilter { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.manage.DetailAction*Model { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.misc.DetailPhotoStore$PhotoModel { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.scheme.SchemeModel { <fields>; <init>(...); }
-keep class dev.shoreninth.rine.sms.SmsRecord { <fields>; <init>(...); }

# WebDAV XML models are instantiated reflectively by Simple XML.
-keep class com.thegrizzlylabs.sardineandroid.model.** { *; }
