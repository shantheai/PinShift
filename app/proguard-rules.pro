# PinShift R8 / ProGuard keep rules

# Keep line numbers for crash diagnostics while obfuscating source file names
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Required for Retrofit and KSP-generated Moshi adapters
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Moshi KSP-generated adapters (consumer rules handle Retrofit, OkHttp, Room, Play Services, DataStore)
-keepclasseswithmembers class * {
    @com.squareup.moshi.Json <fields>;
}
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class **JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}

# Suppress benign optional dependency warnings from third-party libraries
-dontwarn kotlin.Unit
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn org.apache.http.**
-dontwarn okio.**
-dontwarn okhttp3.**
-dontwarn retrofit2.**
-dontwarn com.squareup.moshi.**
-dontwarn org.osmdroid.**
-dontwarn com.google.android.gms.**
