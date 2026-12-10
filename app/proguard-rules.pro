# Preserve stack trace line numbers and source filenames for R8 release builds
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlin & Kotlinx Serialization
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Moshi & Workflow Share Models
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class com.example.data.share.** { *; }
-keepclassmembers class com.squareup.moshi.** { *; }

# Room Entities & Database
-keep class * extends androidx.room.RoomDatabase
-keep class com.example.data.local.** { *; }

# Hilt & Dagger
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }

# Android Components (Activities, Services)
-keep public class com.example.VpnFlowApplication
-keep public class com.example.MainActivity
-keep public class com.example.automation.** extends android.app.Service
-keep public class com.example.automation.** extends android.accessibilityservice.AccessibilityService
-keep public class com.example.automation.** extends android.app.Activity

# Firebase AI Logic & App Check
 # Firebase libraries supply their own consumer rules.
-dontwarn com.google.firebase.**
