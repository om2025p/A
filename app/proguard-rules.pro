# Keep source information for readable crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# The app does not use reflection or a JavaScript bridge. These rules only
# protect AndroidX/WebView entry points that the platform instantiates.
-keep class androidx.webkit.** { *; }
-dontwarn org.chromium.**
