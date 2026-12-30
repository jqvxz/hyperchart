# Keep Kotlinx Serialization generated serializers
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class com.hyperchart.dev.**$$serializer { *; }
-keepclassmembers class com.hyperchart.dev.** {
    *** Companion;
}
-keepclasseswithmembers class com.hyperchart.dev.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room entities, DAOs, and domain models intact under R8
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep class com.hyperchart.dev.data.local.** { *; }
-keep class com.hyperchart.dev.domain.model.** { *; }
-keep class com.hyperchart.dev.domain.indicators.** { *; }
-keepattributes RuntimeVisibleAnnotations

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
