-keepattributes *Annotation*, InnerClasses
-dontwarn org.jetbrains.annotations.**

# kotlinx.serialization
-keepclassmembers class app.privatemedia.browser.** {
    *** Companion;
}
-keepclasseswithmembers class app.privatemedia.browser.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.privatemedia.browser.**$$serializer { *; }

# OkHttp / Coil / Media3
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn coil3.**
