# ProGuard / R8 keep rules for DocuSuite release builds

# PDFBox-Android (uses reflection for encodings and fonts)
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn com.tom_roush.**
-dontwarn org.bouncycastle.**

# Room entities
-keep @androidx.room.Entity class * { *; }

# ML Kit Text Recognition
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# ZXing Core
-keep class com.google.zxing.** { *; }

# Strip verbose debug logs in release
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
