# Add default ProGuard rules here. You can edit this file and add your own rules.
# Default rules are already included via getDefaultProguardFile().

# Keep Hilt-generated classes
-keepclassmembers class * {
    @dagger.hilt.android.AndroidEntryPoint *;
}

# Keep Room entity field names for schema migration debugging
-keepclassmembers @androidx.room.Entity class * { *; }

# Keep DataStore generated classes
-keep class androidx.datastore.** { *; }
