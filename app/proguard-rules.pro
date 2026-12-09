# readable crash reports
-keepattributes SourceFile,LineNumberTable

# kotlinx.serialization: keep the generated serializers of the app's data classes
-keepattributes *Annotation*,InnerClasses
-keepclassmembers class com.rs118.danbooru.** { *** Companion; }
-keepclasseswithmembers class com.rs118.danbooru.** { kotlinx.serialization.KSerializer serializer(...); }
-keep class com.rs118.danbooru.**$$serializer { *; }
