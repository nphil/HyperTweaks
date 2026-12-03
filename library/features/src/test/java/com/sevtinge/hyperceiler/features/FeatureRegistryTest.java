package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.FileReader;
import java.io.StringReader;
import org.junit.Test;

public class FeatureRegistryTest {
    private static final String SECTIONS = "\"sections\":[{\"id\":\"a\",\"title\":\"t_a\",\"order\":2},{\"id\":\"b\",\"title\":\"t_b\",\"order\":1}]";

    private static String feature(String id, String keys) {
        return "{\"id\":\"" + id + "\",\"section\":\"a\",\"target\":\"p\",\"keys\":" + keys
            + ",\"screen\":{\"xml\":\"x\"},\"status\":\"untested\"}";
    }

    private static FeatureRegistry parse(String featuresArray) {
        return FeatureRegistry.parse(new StringReader("{" + SECTIONS + ",\"features\":[" + featuresArray + "]}"));
    }

    private static void rejects(String featuresArray, String messagePart) {
        try {
            parse(featuresArray);
            fail("expected a rejection mentioning " + messagePart);
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage(), e.getMessage().contains(messagePart));
        }
    }

    @Test
    public void sortsSectionsByOrderAndIndexesKeys() {
        FeatureRegistry r = parse(feature("one", "[\"k1\",\"k2\"]"));
        assertEquals("b", r.sections().get(0).id());
        assertEquals("one", r.byKey("k2").id());
        assertEquals("k1", r.byId("one").primaryKey());
        assertNull(r.byKey("missing"));
        assertEquals(1, r.inSection("a").size());
    }

    @Test
    public void unlistedKeyIsNotAllowed() {
        FeatureRegistry r = parse(feature("one", "[\"k1\"]"));
        assertNull(r.byKey("k2"));
        assertEquals("k1", r.byKey(FeatureRegistry.stripPrefix("prefs_key_k1")).primaryKey());
    }

    @Test
    public void rejectsKeyListedByTwoFeatures() {
        rejects(feature("one", "[\"k1\"]") + "," + feature("two", "[\"k1\"]"), "listed by both");
    }

    @Test
    public void rejectsDuplicateFeatureId() {
        rejects(feature("one", "[\"k1\"]") + "," + feature("one", "[\"k2\"]"), "duplicate feature");
    }

    @Test
    public void rejectsPrefixedAndEmptyKeys() {
        rejects(feature("one", "[\"prefs_key_k1\"]"), "without the prefs_key_ prefix");
        rejects(feature("one", "[]"), "keys is empty");
    }

    @Test
    public void rejectsUnknownSectionStatusAndField() {
        rejects(feature("one", "[\"k1\"]").replace("\"section\":\"a\"", "\"section\":\"zzz\""), "unknown section");
        rejects(feature("one", "[\"k1\"]").replace("untested", "maybe"), "unknown status");
        rejects(feature("one", "[\"k1\"]").replace("\"target\"", "\"targt\":\"x\",\"target\""), "unknown field");
    }

    @Test
    public void screenIsRequiredExceptForAppSurface() {
        String noScreen = feature("one", "[\"k1\"]").replace(",\"screen\":{\"xml\":\"x\"}", "");
        rejects(noScreen, "screen is required");
        FeatureRegistry r = parse(noScreen.substring(0, noScreen.length() - 1) + ",\"surface\":\"app\"}");
        assertTrue(r.byId("one").isAppSurface());
        assertNull(r.byId("one").screen());
    }

    @Test
    public void osRangeIsParsed() {
        String f = feature("one", "[\"k1\"]");
        FeatureRegistry r = parse(f.substring(0, f.length() - 1) + ",\"os\":{\"min\":4}}");
        OsRange os = r.byId("one").os();
        assertTrue(os.contains(4f));
        assertTrue(os.contains(5f));
        assertTrue(!os.contains(3f));
        assertEquals("HyperOS 4 or newer", os.describe());
    }

    @Test
    public void realRegistryParses() throws Exception {
        FeatureRegistry r = Upstream.registry();
        assertNotNull(r.byId("home_recent_corner_size"));
        assertTrue(r.features().size() > 0);
    }

    @Test
    public void everyPreferenceXmlNamedByTheShippedRegistryExists() throws Exception {
        File root = new File("../..").getCanonicalFile();
        FeatureRegistry r = FeatureRegistry.parse(new FileReader(new File(root, "app/src/main/assets/hypertweaks/features.json")));
        java.util.List<String> missing = new java.util.ArrayList<>();
        for (Feature f : r.features()) {
            if (f.screen() == null) continue;
            String xml = f.screen().xml();
            if (xml == null) continue;
            if (!new File(root, "library/core/src/main/res/xml/" + xml + ".xml").exists()
                && !new File(root, "app/src/main/res/xml/" + xml + ".xml").exists()) {
                missing.add(f.id() + " -> " + xml);
            }
        }
        assertTrue("features name preference XML files that do not exist: " + missing, missing.isEmpty());
    }
}
