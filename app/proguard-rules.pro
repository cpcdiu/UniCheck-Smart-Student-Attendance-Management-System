# Retrofit / OkHttp
-keepattributes Signature
-keepattributes *Annotation*
-keep class retrofit2.** { *; }
-keep interface retrofit2.** { *; }
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**
-dontwarn retrofit2.**

# Gson models — keep all fields (SerializedName-mapped)
-keep class com.Unicheck.attendance.tracker.network.** { *; }
-keep class com.Unicheck.attendance.tracker.models.** { *; }
-keep class com.Unicheck.attendance.tracker.auth.** { *; }
-keep class com.google.gson.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keepattributes EnclosingMethod,InnerClasses
