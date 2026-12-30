# Keep PowerProfile reflection lookup safe
-dontwarn com.android.internal.os.PowerProfile

# Preserve Shizuku API reflection (newProcess) and provider
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }

# Preserve native RustCore JNI bridge
-keepclasseswithmembernames class com.riyal.batteryhealth.nativecore.RustCore {
    native <methods>;
}
-keep public class com.riyal.batteryhealth.nativecore.** { *; }

# Preserve manifest entry points: Activity, Services, Receivers, Widgets
-keep public class com.riyal.batteryhealth.MainActivity
-keep public class com.riyal.batteryhealth.service.** { *; }
-keep public class com.riyal.batteryhealth.widgets.** { *; }

# Preserve Kotlin metadata / Compose attributes + readable local crash traces
-keepattributes *Annotation*,InnerClasses,Signature,EnclosingMethod,SourceFile,LineNumberTable
