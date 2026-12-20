# ProGuard rules for MochiTube
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep WebView JavascriptInterface bridge methods
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.mochitube.player.MainActivity$Bridge { *; }
-keep class com.mochitube.player.BackgroundWebView { *; }
