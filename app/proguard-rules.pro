# Keep Kotlinx Serialization generated classes for Nearby Sync payloads
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.nofluffgym.sync.**$$serializer { *; }
-keepclassmembers class com.nofluffgym.sync.** {
    *** Companion;
}
-keepclasseswithmembers class com.nofluffgym.sync.** {
    kotlinx.serialization.KSerializer serializer(...);
}
