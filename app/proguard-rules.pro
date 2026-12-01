# ===== WebView / JavaScript Interface রক্ষা =====
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class android.webkit.JavascriptInterface { *; }
-dontwarn android.webkit.**

# ===== androidx.webkit =====
-keep class androidx.webkit.** { *; }
-dontwarn androidx.webkit.**