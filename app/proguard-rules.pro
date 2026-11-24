# Keep line numbers and source file names for readable crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Android app entry points and system-bound services
-keep class com.example.CLrosSipApplication { *; }
-keep class com.example.MainActivity { *; }
-keep class com.example.telecom.CLrosInCallService { *; }
-keep class com.example.telecom.SimCallActionReceiver { *; }
-keep class com.example.sip.SipForegroundService { *; }

# Linphone SDK (audio-only JNI bridge, Core/Call listeners, and native mediastreamer callbacks)
-keep class org.linphone.** { *; }
-keep interface org.linphone.** { *; }
-dontwarn org.linphone.**

# Room local database, DAOs, and entity constructors
-keep class com.example.data.local.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>(...);
}

# AndroidX Security Crypto & Tink Keystore primitives
-keep class androidx.security.crypto.** { *; }
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.debug.**

# Strip verbose and debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
