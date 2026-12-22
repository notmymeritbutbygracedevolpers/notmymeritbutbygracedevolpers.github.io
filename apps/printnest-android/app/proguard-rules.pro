# Job and printer states are stored by name, so these names must survive shrinking.
-keepclassmembers enum app.printnest.** { *; }
# Room, Hilt, Compose and the PDF library bring their own rules.
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**
