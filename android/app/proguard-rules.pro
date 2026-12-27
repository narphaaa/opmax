# Opmax: R8 rules.
#
# R8 only removes code it can see is never used. Anything looked up by name at runtime has to be listed
# here. Most libraries bring their own list (Room, WorkManager, Glance, Health Connect, Compose).

# The source is public, so hiding names gains nothing. Keeping them means crash reports are readable, and
# the worker names WorkManager has saved on the phone still match after an update.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# Built by name.
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
-keep class * extends androidx.work.InputMerger { <init>(); }
-keep class * extends androidx.lifecycle.ViewModel { <init>(...); }
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# The lifecycle library finds this one Compose function by name. Without it the app closes on its first screen
# with "CompositionLocal LocalLifecycleOwner not present".
-keep class androidx.compose.ui.platform.AndroidCompositionLocals_androidKt {
    public static androidx.compose.runtime.ProvidableCompositionLocal getLocalLifecycleOwner();
}

# Tink (the encrypted store for ring keys and the push token) reads its message fields by name.
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite { <fields>; }

# Only used while Tink itself is being compiled.
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn com.google.errorprone.annotations.CheckReturnValue
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn com.google.errorprone.annotations.RestrictedApi
