# Keep Xposed / LSPosed module entry point and self-check bridge intact
-keep class com.example.xposed.FacebookGlassEntry { *; }
-keep class com.example.xposed.ModuleStatusBridge { *; }
-keep class com.example.config.GlassConfig { *; }
-dontwarn de.robv.android.xposed.**
