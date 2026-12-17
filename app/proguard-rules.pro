# Keep kotlinx serialization models
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.envisio.astra.data.model.** { *; }

# Keep Ktor Client classes
-dontwarn io.ktor.**
-keep class io.ktor.** { *; }

# Keep ML Kit classes
-dontwarn com.google.mlkit.**
-keep class com.google.mlkit.** { *; }
