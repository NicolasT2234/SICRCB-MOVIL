# Reglas R8 / ProGuard para SICRCB (Release)

-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*

# DTOs y modelos de red (Gson @SerializedName)
-keep class com.example.sicrcb.data.remote.models.** { *; }
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Retrofit ApiService
-keep interface com.example.sicrcb.data.remote.ApiService { *; }

# Advertencias conocidas de Retrofit / OkHttp / Okio / Conscrypt
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
