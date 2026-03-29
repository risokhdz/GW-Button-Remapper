# Keep our service and activity (required for Android manifest references)
-keep class org.freepoc.wearbuttonremapper.MyAccessibilityService { *; }
-keep class org.freepoc.wearbuttonremapper.MainActivity { *; }
-keep class org.freepoc.wearbuttonremapper.MyAccessibilityService$SettingsChangeReceiver { *; }

# Keep Kotlin coroutines (if added later)
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# AndroidX Wear
-keep class androidx.wear.** { *; }

# General Android rules
-keepattributes *Annotation*
-keepattributes SourceFile,LineNumberTable
