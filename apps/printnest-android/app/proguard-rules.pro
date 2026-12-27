# Job and printer states are stored by name, so these names must survive shrinking.
-keepclassmembers enum app.printnest.** { *; }
# Room, Hilt, Compose and the PDF library bring their own rules.
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**
# Since version 9 the build no longer keeps constructors that only a name in a text leads to. The rules inside the libraries
# still count on that, so without the next lines the reader of letters is missing in the finished app and nowhere else.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
-keep class com.google.mlkit.vision.text.bundled.** { *; }
-keep class com.google.android.gms.dynamite.descriptors.** { *; }
-keepclassmembers class com.google.mlkit.** { <init>(...); }
-keepclassmembers class com.google.android.libraries.** { <init>(...); }
