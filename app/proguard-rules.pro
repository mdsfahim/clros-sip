# Keep transparent class/method/source names while still shrinking unused code & resources
# (prevents trojan/packer false-positive heuristics on sideloaded dialer APKs)
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# Android app entry points and system-bound services
-keep class androidx.core.app.CoreComponentFactory { *; }
-keep class androidx.startup.** { *; }
-keep class * extends androidx.startup.Initializer { *; }
-keep class androidx.profileinstaller.** { *; }
-dontwarn androidx.profileinstaller.**
-keep class com.clros.CLrosSipApplication { *; }
-keep class com.clros.MainActivity { *; }
-keep class com.clros.CallActivity { *; }
-keep class com.clros.telecom.CLrosInCallService { *; }
-keep class com.clros.telecom.CLrosCallScreeningService { *; }
-keep class com.clros.telecom.MissedCallNotificationReceiver { *; }
-keep class com.clros.telecom.SimCallActionReceiver { *; }
-keep class com.clros.sip.SipConnectionService { *; }
-keep class com.clros.sip.SipForegroundService { *; }

# Linphone SDK (audio-only JNI bridge, Core/Call listeners, and native mediastreamer callbacks)
-keep class org.linphone.** { *; }
-keep interface org.linphone.** { *; }
-dontwarn org.linphone.**
-keep class com.clros.sip.Bcg729PluginBridge { *; }
-keep class com.example.sip.Bcg729PluginBridge { *; }

# Room local database, DAOs, and entity constructors
-keep class com.clros.data.local.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>(...);
}

# AndroidX Security Crypto & Tink Keystore primitives
-keep class androidx.security.crypto.** { *; }
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# OkHttp optional JVM TLS platform providers (unused on Android runtime)
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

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
