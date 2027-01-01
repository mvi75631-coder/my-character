# Keep custom app classes and Kotlin serialization metadata
-keep class com.mycharacter.app.** { *; }
-keepclassmembers class com.mycharacter.app.** { *; }
-keep class org.jetbrains.compose.resources.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep,includedescriptorclasses class com.mycharacter.app.model.**$$serializer { *; }
-keepclassmembers class com.mycharacter.app.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.mycharacter.app.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
