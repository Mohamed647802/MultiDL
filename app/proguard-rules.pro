# Keep youtubedl-android, FFmpeg, Aria2c & Jackson reflection models
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.**
-dontwarn java.lang.invoke.**
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Keep all kotlinx.serialization models and generated serializers
-dontnote kotlinx.serialization.AnnotationsKt
-keep class com.multidl.app.core.** { *; }
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.multidl.app.**$$serializer { *; }
-keepclassmembers class com.multidl.app.** {
    *** Companion;
}

# Keep raw resource IDs referenced dynamically by youtubedl-android
-keep class com.yausername.youtubedl_android.R$raw { *; }
-keep class com.multidl.app.R$raw { *; }
