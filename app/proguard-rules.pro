# Gym Tracker R8 / ProGuard Rules (Milestone 8 — Release QA)
# Default Android rules are already included via getDefaultProguardFile('proguard-android-optimize.txt').

# Keep Hilt-generated classes & EntryPoints
-keepclassmembers class * {
    @dagger.hilt.android.AndroidEntryPoint *;
}
-keep @dagger.hilt.EntryPoint interface * { *; }

# Keep Room entity field names for schema migration debugging
-keepclassmembers @androidx.room.Entity class * { *; }

# Keep all domain & data enums intact because Room TypeConverters, DataStore Preferences,
# and BackupValidator serialize/deserialize via enum.name and enumValueOf(String).
-keep enum com.cycoel.gymtracker.** { *; }
-keepclassmembers enum com.cycoel.gymtracker.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep kotlinx.serialization backup DTOs and generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.cycoel.gymtracker.data.backup.**$$serializer { *; }
-keepclassmembers class com.cycoel.gymtracker.data.backup.** {
    *** Companion;
}
-keepclasseswithmembers class com.cycoel.gymtracker.data.backup.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep WorkManager CoroutineWorker & BroadcastReceivers instantiated reflectively by Android/WorkManager
-keep class com.cycoel.gymtracker.data.backup.AutoBackupRetryWorker { *; }
-keep class com.cycoel.gymtracker.platform.alarm.RestTimerAlarmReceiver { *; }
-keep class com.cycoel.gymtracker.platform.boot.RestTimerBootReceiver { *; }

# Keep DataStore generated classes
-keep class androidx.datastore.** { *; }
