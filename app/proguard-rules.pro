# Disable obfuscation to keep class and method names intact while allowing R8 to strip unused classes
-dontobfuscate
-dontoptimize

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# Keep all project application code
-keep class com.Tumbuhbersama.** { *; }
-keepclassmembers class com.Tumbuhbersama.** { *; }

# Keep kotlinx.serialization routes and serializers for Navigation Compose
-keep @kotlinx.serialization.Serializable class * { *; }
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class * implements kotlinx.serialization.KSerializer { *; }
-keepclassmembers class * implements kotlinx.serialization.internal.GeneratedSerializer { *; }

# Keep Firebase, Play Services, Credential Manager, and WorkManager
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class androidx.work.** { *; }

-dontwarn **
