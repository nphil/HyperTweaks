package com.sevtinge.hyperceiler.features;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The allowlist of features the app exposes. A preference key that no feature lists is hidden.
 * Parsed from {@code assets/hypertweaks/features.json}; any malformed entry fails loudly.
 */
public final class FeatureRegistry {
    public static final String KEY_PREFIX = "prefs_key_";

    private static final Set<String> TOP_FIELDS = Set.of("sections", "features");
    private static final Set<String> SECTION_FIELDS = Set.of("id", "title", "order");
    private static final Set<String> FEATURE_FIELDS = Set.of(
        "id", "section", "target", "keys", "screen", "hooks", "status", "os", "note", "title", "kind", "surface", "requires");

    private final List<Section> sections;
    private final List<Feature> features;
    private final Map<String, Feature> byKey = new LinkedHashMap<>();
    private final Map<String, Feature> byId = new LinkedHashMap<>();

    private FeatureRegistry(List<Section> sections, List<Feature> features) {
        this.sections = Collections.unmodifiableList(sections);
        this.features = Collections.unmodifiableList(features);
        for (Feature f : features) {
            byId.put(f.id(), f);
            for (String key : f.keys()) {
                byKey.put(key, f);
            }
        }
    }

    public static FeatureRegistry parse(Reader reader) {
        JsonObject root = object(JsonParser.parseReader(reader), "registry");
        checkFields(root, TOP_FIELDS, "registry");

        List<Section> sections = new ArrayList<>();
        Map<String, Section> sectionIds = new LinkedHashMap<>();
        for (JsonElement e : array(root, "sections")) {
            JsonObject o = object(e, "section");
            checkFields(o, SECTION_FIELDS, "section");
            Section s = new Section(string(o, "id"), string(o, "title"), integer(o, "order"));
            if (sectionIds.put(s.id(), s) != null) {
                throw new IllegalArgumentException("duplicate section '" + s.id() + "'");
            }
            sections.add(s);
        }
        sections.sort((a, b) -> Integer.compare(a.order(), b.order()));

        List<Feature> features = new ArrayList<>();
        Map<String, Feature> ids = new LinkedHashMap<>();
        Map<String, Feature> keyOwner = new LinkedHashMap<>();
        for (JsonElement e : array(root, "features")) {
            Feature f = parseFeature(object(e, "feature"));
            if (!sectionIds.containsKey(f.section())) {
                throw new IllegalArgumentException("feature '" + f.id() + "' uses unknown section '" + f.section() + "'");
            }
            if (ids.put(f.id(), f) != null) {
                throw new IllegalArgumentException("duplicate feature '" + f.id() + "'");
            }
            for (String key : f.keys()) {
                Feature other = keyOwner.put(key, f);
                if (other != null) {
                    throw new IllegalArgumentException(
                        "key '" + key + "' is listed by both '" + other.id() + "' and '" + f.id() + "'");
                }
            }
            features.add(f);
        }
        return new FeatureRegistry(sections, features);
    }

    private static Feature parseFeature(JsonObject o) {
        checkFields(o, FEATURE_FIELDS, "feature");
        String id = string(o, "id");
        String where = "feature '" + id + "'";

        List<String> keys = new ArrayList<>();
        for (JsonElement k : array(o, "keys")) {
            String key = k.getAsString();
            if (key.isEmpty() || key.startsWith(KEY_PREFIX)) {
                throw new IllegalArgumentException(where + ": key '" + key + "' must be non-empty and without the prefs_key_ prefix");
            }
            if (keys.contains(key)) {
                throw new IllegalArgumentException(where + ": key '" + key + "' listed twice");
            }
            keys.add(key);
        }
        if (keys.isEmpty()) {
            throw new IllegalArgumentException(where + ": keys is empty");
        }

        boolean appSurface = false;
        if (o.has("surface")) {
            if (!"app".equals(string(o, "surface"))) {
                throw new IllegalArgumentException(where + ": surface must be \"app\"");
            }
            appSurface = true;
        }

        ScreenRef screen = null;
        if (o.has("screen")) {
            JsonObject s = object(o.get("screen"), where + " screen");
            checkFields(s, Set.of("fragment", "xml"), where + " screen");
            screen = new ScreenRef(s.has("fragment") ? string(s, "fragment") : null, string(s, "xml"));
        } else if (!appSurface) {
            throw new IllegalArgumentException(where + ": screen is required");
        }

        List<String> hooks = new ArrayList<>();
        if (o.has("hooks")) {
            for (JsonElement h : array(o, "hooks")) {
                hooks.add(h.getAsString());
            }
        }

        OsRange os = OsRange.ANY;
        if (o.has("os")) {
            JsonObject r = object(o.get("os"), where + " os");
            checkFields(r, Set.of("min", "max"), where + " os");
            os = new OsRange(
                r.has("min") ? r.get("min").getAsFloat() : 0f,
                r.has("max") ? r.get("max").getAsFloat() : Float.MAX_VALUE);
        }

        Feature.Kind kind = null;
        if (o.has("kind")) {
            try {
                kind = Feature.Kind.valueOf(string(o, "kind").toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(where + ": kind must be \"switch\" or \"screen\"");
            }
        }

        return new Feature(id, string(o, "section"), string(o, "target"),
            Collections.unmodifiableList(keys), screen, Collections.unmodifiableList(hooks),
            FeatureStatus.parse(string(o, "status")), os,
            o.has("note") ? string(o, "note") : "", o.has("title") ? string(o, "title") : "",
            kind, appSurface, o.has("requires") ? string(o, "requires") : null);
    }

    private static JsonObject object(JsonElement e, String what) {
        if (e == null || !e.isJsonObject()) {
            throw new IllegalArgumentException(what + " must be an object");
        }
        return e.getAsJsonObject();
    }

    private static JsonArray array(JsonObject o, String name) {
        JsonElement e = o.get(name);
        if (e == null || !e.isJsonArray()) {
            throw new IllegalArgumentException("'" + name + "' must be an array");
        }
        return e.getAsJsonArray();
    }

    private static String string(JsonObject o, String name) {
        JsonElement e = o.get(name);
        if (e == null || !e.isJsonPrimitive() || e.getAsString().isEmpty()) {
            throw new IllegalArgumentException("'" + name + "' must be a non-empty string");
        }
        return e.getAsString();
    }

    private static int integer(JsonObject o, String name) {
        JsonElement e = o.get(name);
        if (e == null || !e.isJsonPrimitive()) {
            throw new IllegalArgumentException("'" + name + "' must be a number");
        }
        return e.getAsInt();
    }

    private static void checkFields(JsonObject o, Set<String> allowed, String what) {
        for (String name : o.keySet()) {
            if (!allowed.contains(name)) {
                throw new IllegalArgumentException(what + ": unknown field '" + name + "'");
            }
        }
    }

    public List<Section> sections() {
        return sections;
    }

    public List<Feature> features() {
        return features;
    }

    public Feature byId(String id) {
        return byId.get(id);
    }

    /** The feature that lists this key (without prefix), or null when the key is not allowed. */
    public Feature byKey(String key) {
        return byKey.get(key);
    }

    public List<Feature> inSection(String sectionId) {
        List<Feature> out = new ArrayList<>();
        for (Feature f : features) {
            if (f.section().equals(sectionId)) {
                out.add(f);
            }
        }
        return out;
    }

    /** Every key any feature lists. */
    public Set<String> allKeys() {
        return Collections.unmodifiableSet(byKey.keySet());
    }

    /** Removes the {@code prefs_key_} prefix if present. */
    public static String stripPrefix(String key) {
        return key != null && key.startsWith(KEY_PREFIX) ? key.substring(KEY_PREFIX.length()) : key;
    }
}
