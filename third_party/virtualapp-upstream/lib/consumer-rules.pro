# RefClass maps fields/methods to Android APIs by their original names. JNI also
# resolves Java classes and callbacks by name; retain the engine's runtime ABI.
-keep class mirror.** { *; }
-keep class com.lody.virtual.** { *; }
-keep class com.xdja.** { *; }
-keep class android.** { *; }
-keep class com.android.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# These hidden framework types are provided by the device, never by this APK.
-dontwarn android.**
-dontwarn com.android.**

# The optional guest Firebase bridge compiles against this ABI; a host copy of
# Google Tasks must not be packaged in place of the guest's own implementation.
-dontwarn com.google.android.gms.tasks.**
