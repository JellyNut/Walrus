# Reglas ProGuard / R8 para Walrus (Release)

# 1. Métodos nativos JNI
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# 2. youtubedl-android, ffmpeg, aria2c y youtubedl_common (com.yausername / io.github.junkfood02)
-keep class com.yausername.** { *; }
-keepclassmembers class com.yausername.** { *; }
-dontwarn com.yausername.**

-keep class io.github.junkfood02.** { *; }
-keepclassmembers class io.github.junkfood02.** { *; }
-dontwarn io.github.junkfood02.**

-keep class org.apache.commons.** { *; }
-keepclassmembers class org.apache.commons.** { *; }
-dontwarn org.apache.commons.**

# 3. Jackson Databind & Core (Usado por youtubedl-android para mapear metadata de yt-dlp)
-keep class com.fasterxml.jackson.** { *; }
-keepclassmembers class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**

# 4. OkHttp3
-keep class okhttp3.** { *; }
-keepclassmembers class okhttp3.** { *; }
-dontwarn okhttp3.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement

# 5. Coil
-keep class coil.** { *; }
-keepclassmembers class coil.** { *; }
-dontwarn coil.**

# 6. Modelos de Datos de la aplicación
-keep class com.walrus.app.model.** { *; }
-keepclassmembers class com.walrus.app.model.** { *; }
-keep class com.walrus.app.data.** { *; }
-keepclassmembers class com.walrus.app.data.** { *; }

# 7. Kotlin Serialization, Reflexión y Atributos de Anotaciones
-keepattributes *Annotation*, ElementValueAttribute, InnerClasses, EnclosingMethod, Signature, Suppression, RuntimeVisibleAnnotations, RuntimeInvisibleAnnotations, RuntimeVisibleParameterAnnotations, RuntimeInvisibleParameterAnnotations, MethodParameters
-dontwarn kotlinx.serialization.**
-dontwarn kotlin.reflect.**
-keep class kotlinx.serialization.** { *; }
-keep class kotlin.reflect.** { *; }

