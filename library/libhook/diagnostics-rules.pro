-keepnames class * extends com.sevtinge.hyperceiler.libhook.base.BaseHook
# HYPERTWEAKS: the look's style tables are read by Gson through the field names.
-keep class com.sevtinge.hyperceiler.features.look.StyleTable { *; }
-keep class com.sevtinge.hyperceiler.features.look.StyleTable$* { *; }
