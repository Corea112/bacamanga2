# BacaManga ProGuard / R8 Keep Rules for Release APK

# Preserve stack traces and line numbers
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Retrofit
-keepattributes *Annotation*
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-keep class com.bacamanga.data.remote.mangadex.MangaDexApiService { *; }
-dontwarn retrofit2.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# Moshi & Codegen / Reflection DTOs
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class com.bacamanga.data.remote.mangadex.** { *; }
-keep class *JsonAdapter { *; }
-dontwarn com.squareup.moshi.**

# Kotlinx Serialization (Nav routes & Supabase)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.bacamanga.navigation.**$$serializer { *; }
-keepclassmembers class com.bacamanga.navigation.** {
    *** Companion;
}
-keep @kotlinx.serialization.Serializable class * { *; }
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keep class com.bacamanga.data.remote.supabase.** { *; }
-keep class com.bacamanga.domain.model.** { *; }

# Supabase Kotlin SDK & Ktor OkHttp engine
-dontwarn io.ktor.**
-dontwarn io.github.jan.supabase.**
-dontwarn org.slf4j.**
-dontwarn java.lang.instrument.**
-keep class * implements io.ktor.client.HttpClientEngineContainer
-keep class io.ktor.client.engine.okhttp.** { *; }
-keep,includedescriptorclasses class io.github.jan.supabase.**$$serializer { *; }
-keepclassmembers class io.github.jan.supabase.** {
    *** Companion;
}

# Kotlin Metadata & Coroutines
-keep class kotlin.Metadata { *; }
-dontwarn kotlinx.coroutines.**

# Room Database
-keep class * extends androidx.room.RoomDatabase
-keep class com.bacamanga.data.local.** { *; }

# Coil
-dontwarn coil.**

# Penerus notifikasi (listener, receiver, foreground service)
-keep class com.bacamanga.relay.** { *; }
-keep class * extends android.service.notification.NotificationListenerService { *; }
-keep class * extends android.content.BroadcastReceiver { *; }
-keep class * extends android.app.Service { *; }
-dontwarn org.json.**