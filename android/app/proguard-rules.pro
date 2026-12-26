# Keep WebView JavaScript bridge methods.
-keepclassmembers class tv.vicro.iptv.MainActivity$* {
    @android.webkit.JavascriptInterface <methods>;
}
