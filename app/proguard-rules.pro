# ProGuard / R8 rules for LinuxThor

# Keep kotlinx.serialization annotations and generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep all @Serializable data models and their generated Companion/serializer classes
-keep,includedescriptorclasses class com.linuxthor.app.data.**$$serializer { *; }
-keepclassmembers class com.linuxthor.app.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.linuxthor.app.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.linuxthor.app.data.** { *; }

# Keep LibretroDroid classes & JNI callbacks for built-in Thor Engine
-keep class com.swordfish.libretrodroid.** { *; }
