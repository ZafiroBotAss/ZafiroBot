# Release-only shrinking rules. Debug builds do not run R8 (isMinifyEnabled = false).
# kotlinx.serialization and Room ship their own consumer rules; keep the
# generated serializers of the small @Serializable models used for Room columns.
-keepattributes *Annotation*, InnerClasses, Signature
-keepclassmembers class com.dremarc.zafiro.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.dremarc.zafiro.data.local.**$$serializer { *; }
-keepclassmembers class com.dremarc.zafiro.data.local.** {
    *** Companion;
}
-keepclasseswithmembers class com.dremarc.zafiro.data.local.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Termux terminal: su AAR no trae reglas propias y JNI resuelve métodos nativos por nombre.
-keep class com.termux.terminal.** { *; }
-keep class com.termux.view.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# Vosk y JNA: JNA enlaza los métodos nativos de org.vosk.LibVosk por nombre y reflexión.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
-dontwarn java.awt.**

-keep class com.dremarc.zafiro.data.localai.ForceStopService { *; }

# Tink (EncryptedSharedPreferences) referencia anotaciones de errorprone que no vienen en la APK.
-dontwarn com.google.errorprone.annotations.**
