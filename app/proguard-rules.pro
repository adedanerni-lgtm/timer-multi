# Seluruh kode aplikasi dijaga agar tidak diubah R8; library tetap dioptimalkan.
-keepattributes *Annotation*,Signature,InnerClasses
-keep class com.timermulti.** { *; }
-dontwarn kotlinx.coroutines.**
