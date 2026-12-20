# Triple ProGuard / R8 rules
# Keep WebView JavaScript bridge methods intact when R8/ProGuard minification is enabled.
-keepattributes *Annotation*
-keepclassmembers class com.triple.browser.webview.BlobDownloadBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
