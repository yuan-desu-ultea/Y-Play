-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep local scanner and extractor entrypoints
-keep class com.yplay.player.media.DeviceMediaScanner { *; }
-keep class com.yplay.player.update.** { *; }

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

# Keep RoomDatabase subclasses (WorkManager WorkDatabase_Impl) and WorkManager under R8 full mode
-keep class * extends androidx.room.RoomDatabase {
    void <init>();
}
-keep class androidx.room.** { *; }
-keep class androidx.work.** { *; }

# Keep ZXing QR encoder/decoder, CameraX, Navigation Compose, AudioProcessor, and XiTrue offline card models
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**
-keep class androidx.camera.** { *; }
-keep class androidx.navigation.** { *; }
-keep class com.yplay.player.playback.YPlayParametricEqProcessor { *; }
-keep class com.yplay.player.xitrue.** { *; }

# Defensive keep for any @JavascriptInterface methods and release diagnostics line numbers
-keepattributes SourceFile,LineNumberTable
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
