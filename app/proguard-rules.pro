# Keep kotlinx.serialization generated serializers for polymorphic Condition models
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class io.github.mostafatarek00.alertflow.domain.** { *; }
-keep,includedescriptorclasses class io.github.mostafatarek00.alertflow.domain.**$$serializer { *; }

# Keep Shizuku UserService & AIDL binder classes instantiated dynamically in the Shizuku process
-keep class io.github.mostafatarek00.alertflow.monitor.ImsDumpUserService { *; }
-keep class io.github.mostafatarek00.alertflow.monitor.IImsDumpService { *; }
-keep class io.github.mostafatarek00.alertflow.monitor.IImsDumpService$** { *; }
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**
