# Room entities and database
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# WorkManager periodic watchdog worker constructor
-keep class com.shieldnet.firewall.worker.FirewallWatchdogWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# EncryptedSharedPreferences / Google Tink (keep protobuf schema fields; allow R8 to shake unused KeysDownloader)
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite {
    <fields>;
}
-dontwarn com.google.api.client.http.**
-dontwarn org.joda.time.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
