-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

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

# Media3, CameraX, Navigation, WorkManager, Room, and ZXing ship their own consumer rules
# (or are pure non-reflective bytecode); keep only RoomDatabase no-arg constructors under R8 full mode.
-dontwarn androidx.media3.**
-dontwarn com.google.zxing.**
-keep class * extends androidx.room.RoomDatabase {
    void <init>();
}

# Defensive keep for any @JavascriptInterface methods and release diagnostics line numbers
-keepattributes SourceFile,LineNumberTable
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
