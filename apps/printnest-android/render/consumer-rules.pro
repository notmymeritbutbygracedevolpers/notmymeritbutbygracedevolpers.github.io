# JPEG 2000 support is an optional extra of the PDF library that PrintNest does not include.
-dontwarn com.gemalto.jp2.**
# The PDF library finds these classes by name.
-keep class com.tom_roush.pdfbox.pdmodel.font.** { *; }
-keep class com.tom_roush.pdfbox.filter.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
# Opening and setting passwords: the constructors are only called through their class.
-keep class com.tom_roush.pdfbox.pdmodel.encryption.** { *; }
# This class has to stay in Android's own package to reach the print callbacks.
-keep class android.print.** { *; }
