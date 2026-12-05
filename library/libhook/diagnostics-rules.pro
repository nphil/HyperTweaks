-keepnames class * extends com.sevtinge.hyperceiler.libhook.base.BaseHook
# HYPERTWEAKS: the look's style tables are read by Gson through the field names.
-keep class com.sevtinge.hyperceiler.features.look.StyleTable { *; }
-keep class com.sevtinge.hyperceiler.features.look.StyleTable$* { *; }
# HYPERTWEAKS: the design pack's data (pack.json) is read by Gson through the field names and the generic types of its maps.
-keep class com.sevtinge.hyperceiler.features.look.DesignPack { *; }
