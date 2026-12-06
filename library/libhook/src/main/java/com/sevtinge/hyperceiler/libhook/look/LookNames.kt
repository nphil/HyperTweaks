package com.sevtinge.hyperceiler.libhook.look

/**
 * HYPERTWEAKS: the class and member names of the app being styled, for apps whose build is obfuscated (Security Center: R8 renamed its
 * miuix and androidx classes). The hooks are written with the stock names; this maps them to the names of the one build the verified style
 * table was made for. The map is the table's own "names" object (made by ht-names.py from the APK's structure, never typed in by hand), so
 * it comes with the same exact-build gate as the table: another version has no table, no map, and the look is off. An app with no map
 * (Settings) gets the stock names back unchanged.
 */
internal object LookNames {
    @Volatile
    private var map: Map<String, String> = emptyMap()

    fun set(names: Map<String, String>) {
        map = names
    }

    /** The class name to load for the stock class [stock]. */
    fun cls(stock: String): String = map[stock] ?: stock

    /** The name of [member] of the stock class [owner]. */
    fun member(owner: String, member: String): String = map["$owner#$member"] ?: member
}
