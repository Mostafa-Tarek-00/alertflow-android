# Keep kotlinx.serialization generated serializers for polymorphic Condition models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class io.github.mostafatarek00.alertflow.domain.**$$serializer { *; }
-keepclassmembers class io.github.mostafatarek00.alertflow.domain.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.mostafatarek00.alertflow.domain.** {
    kotlinx.serialization.KSerializer serializer(...);
}
