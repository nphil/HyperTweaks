package com.sevtinge.hyperceiler.features.look;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.io.Reader;
import java.util.List;
import java.util.Map;

/**
 * One style table (LOOK section 5): the values we put in place of an app's own resources, plus the
 * fingerprint of the exact build the names and ids were read from. Plain data read from JSON; the
 * generator is {@code hl-test/ht-styletable.py}.
 */
public final class StyleTable {
    public static final String LAYER_COLORS = "colors";
    public static final String LAYER_SHAPES = "shapes";
    public static final String LAYER_TYPE = "type";
    /** How a name-map colour takes its slot: light role only, dark role only, or light for the entry and dark for its night variant. */
    public static final String MODE_LIGHT = "light";
    public static final String MODE_DARK = "dark";
    public static final String MODE_BOTH = "both";

    public String table_id;
    public String os_build;
    @SerializedName("package")
    public String package_name;
    public String surface;
    public int version_code;
    public List<Apk> apks;
    public List<Canary> canaries;
    public List<Entry> entries;
    public List<String> missing;
    public Layout layout;
    /** The stock class and member names the hooks use, mapped to this build's obfuscated ones (only where they differ; empty for an app that is not obfuscated). */
    public java.util.Map<String, String> names;

    public static final class Apk {
        public String path;
        public long size;
        public String sha256;
    }

    public static final class Canary {
        public String name;
        public String id;
        public String value;
    }

    public static final class Config {
        public String config;
        public String stock;
    }

    /**
     * One changed resource. A per-build name map carries only the resource ({@code name}, {@code id}, {@code type}, {@code layer},
     * {@code configs}) and the {@code slot} it takes its value from ({@code mode} too, for colours); {@link TableComposer} then fills
     * {@code ours} for dimensions and {@code ref}/{@code ref_night} (framework colour names) for colours from a design pack.
     */
    public static final class Entry {
        public String name;
        public String id;
        public String type;
        public String layer;
        /** The surface this value belongs to (dialogs, shade, cc, volume ...); null means the table's own surface. */
        public String surface;
        /** The slot of the engine's {@link SlotList} this resource takes its value from. */
        public String slot;
        /** For colours: {@link #MODE_LIGHT}, {@link #MODE_DARK} or {@link #MODE_BOTH}. */
        public String mode;
        /** {@code "float"} for a float resource (the value is a decimal number, not a dimension); null otherwise. */
        public String value_type;
        public String ours;
        public String ref;
        public String ref_id;
        public String ref_night;
        public String ref_night_id;
        public List<Config> configs;
        /** A file-backed entry (a vector drawable the pack draws): the key of the pack's {@code vectors} and the fill of this resource. */
        public String vector;
        public String fill;
        /** Set by the composer: the path the table points to and the binary XML behind it. */
        public String file;
        public transient byte[] xml;

        public boolean isVector() {
            return vector != null;
        }

        public int idValue() {
            return (int) Long.parseLong(id.substring(2), 16);
        }

        public boolean isFloat() {
            return "float".equals(value_type);
        }

        /** True when this value is part of one of the given surfaces ({@code null}: every surface). */
        public boolean inSurfaces(String tableSurface, java.util.Set<String> surfaces) {
            return surfaces == null || surfaces.contains(surface != null ? surface : tableSurface);
        }
    }

    /** What the writer needs to rebuild a table for the same package: its name and id and the entry counts per type. */
    public static final class Layout {
        public String pkg_name;
        public int pkg_id;
        public Map<String, TypeInfo> types;
    }

    public static final class TypeInfo {
        public String name;
        public int entries;
    }

    public static StyleTable parse(Reader reader) {
        return new Gson().fromJson(reader, StyleTable.class);
    }

    public String toJson() {
        return new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(this);
    }
}
