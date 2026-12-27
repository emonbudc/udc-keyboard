# UDC Keyboard release (R8) keep rules.
# Manifest-referenced components are kept by AGP automatically; these
# cover the IME service and ML Kit translation entry points explicitly.
-keep class xyz.repdoc.udckeyboard.** { *; }
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
