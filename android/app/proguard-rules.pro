# Keep Retrofit / OkHttp / Gson models, Outbox sync & encrypted backup payloads
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations
-keepattributes *Annotation*

-keep class com.roomcare.app.core.network.** { *; }
-keep class com.roomcare.app.core.local.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
