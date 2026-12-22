# Keep youtubedl-android, FFmpeg, Aria2c, commons-compress (ExtraFieldUtils reflection!), commons-io & Jackson
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class org.apache.commons.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.**
-dontwarn java.lang.invoke.**
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Keep Android entry points & WebView JS bridge
-keep class com.multidl.app.MultiDLApp { *; }
-keep class com.multidl.app.MainActivity { *; }
-keep class com.multidl.app.service.DownloadForegroundService { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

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
