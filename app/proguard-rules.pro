# Keep kotlinx.serialization generated serializers (backup DTOs).
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.damir.budget.**$$serializer { *; }
-keepclassmembers class com.damir.budget.** {
    *** Companion;
}
-keepclasseswithmembers class com.damir.budget.** {
    kotlinx.serialization.KSerializer serializer(...);
}
