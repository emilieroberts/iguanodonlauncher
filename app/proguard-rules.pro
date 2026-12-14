# Keep Iguanodon JNI bridge methods intact
-keep class iguanodon.compose.bridge.IguanodonNativeBridge { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
# Keep kotlinx.serialization generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class com.emilieroberts.iguanodonlauncher.**$$serializer {
    *;
}
-keepclassmembers class com.emilieroberts.iguanodonlauncher.** {
    *** Companion;
}
