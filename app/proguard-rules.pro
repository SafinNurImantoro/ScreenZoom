# Add project specific ProGuard rules here.
# Keep line numbers for clearer stack traces in release builds.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep Kotlin metadata annotations needed by coroutines / reflection if used
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}
