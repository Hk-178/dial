# Keep the public Glasmio API used from Compose.
-keep class io.github.neoruaa.glasmio.** { *; }
-dontwarn io.github.neoruaa.glasmio.**
# Keep Glasmio runtime-loaded symbol/asset classes and app data models used by reflection/adapters.
-keep class io.github.neoruaa.glasmio.** { *; }
-keep class com.hk.dial.data.** { *; }
-keep class com.hk.dial.ui.** { *; }
-dontwarn java.lang.invoke.StringConcatFactory
