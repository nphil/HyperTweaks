-keepnames class * extends com.sevtinge.hyperceiler.libhook.base.BaseHook
# HYPERTWEAKS: the look's style tables are read by Gson through the field names.
-keep class com.sevtinge.hyperceiler.features.look.StyleTable { *; }
-keep class com.sevtinge.hyperceiler.features.look.StyleTable$* { *; }
# HYPERTWEAKS: the design pack's data (pack.json) is read by Gson through the field names and the generic types of its maps.
-keep class com.sevtinge.hyperceiler.features.look.DesignPack { *; }
# HYPERTWEAKS: the pack's vector drawables (B12j) are read by Gson into VectorXml.Spec / PathSpec; nothing in code creates them, so without this R8 treats them as never instantiated and turns the cast of a looked-up Spec into a throw (SystemUI record came out empty).
-keep class com.sevtinge.hyperceiler.features.look.VectorXml$* { *; }
