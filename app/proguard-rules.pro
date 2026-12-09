-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep WebView JS bridge methods
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.yplay.player.bridge.AndroidBridge { *; }
-keep class com.yplay.player.media.DeviceMediaScanner { *; }

# Keep youtubedl-android, commons-compress, commons-io & Jackson JSON models
-keep class com.yausername.** { *; }
-keep class org.apache.commons.** { *; }
-dontwarn org.apache.commons.**
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**

# Keep NewPipeExtractor, NanoJson, Jsoup & Rhino script engine
-keep class org.schabi.newpipe.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class com.grack.nanojson.** { *; }
-keep class org.jsoup.** { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn javax.lang.model.**
-dontwarn java.awt.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Keep Media3 ExoPlayer & extractors
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keep class com.yplay.player.extract.** { *; }
