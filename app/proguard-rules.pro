# The only object the web pages can call.
-keepclassmembers class et.digihealth.app.WebBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes *Annotation*
