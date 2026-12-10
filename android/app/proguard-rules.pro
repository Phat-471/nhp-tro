# Keep Retrofit / OkHttp / Gson models & encrypted backup payloads
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*

-keep class com.roomcare.app.core.network.** { *; }
-keep class com.roomcare.app.core.local.BackupPayload { *; }
-keep class com.roomcare.app.core.local.EncryptedBackupEnvelope { *; }
-keep class com.roomcare.app.core.local.db.** { *; }

-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**
