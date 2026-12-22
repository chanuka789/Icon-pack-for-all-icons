# Keep Kotlinx Serialization classes used in recipes and Room entities
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.iconpackforall.app.engine.**$$serializer { *; }
-keepclassmembers class com.iconpackforall.app.engine.** {
    *** Companion;
}
-keepclasseswithmembers class com.iconpackforall.app.engine.** {
    kotlinx.serialization.KSerializer serializer(...);
}
