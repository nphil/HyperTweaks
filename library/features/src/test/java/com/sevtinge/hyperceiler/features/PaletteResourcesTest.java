package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.Test;

/** The app's own colour overrides must follow the system palette in light and in dark. */
public class PaletteResourcesTest {
    private static final Pattern COLOR = Pattern.compile("<color name=\"([^\"]+)\">([^<]+)</color>");

    private static Map<String, String> read(String file) throws IOException {
        String xml = Files.readString(Upstream.repo("app/src/main/res/" + file));
        Map<String, String> out = new TreeMap<>();
        Matcher m = COLOR.matcher(xml);
        while (m.find()) {
            out.put(m.group(1), m.group(2).trim());
        }
        return out;
    }

    @Test
    public void everyOverrideIsASystemPaletteColourOfTheMatchingMode() throws IOException {
        Map<String, String> all = read("values/colors_palette.xml");
        assertFalse(all.isEmpty());
        for (Map.Entry<String, String> e : all.entrySet()) {
            String mode = e.getKey().endsWith("_light") ? "light" : "dark";
            assertTrue(e.getKey(), e.getKey().startsWith("miuix_") && e.getKey().matches(".*_(light|dark)"));
            assertTrue(e.getValue(), e.getValue().matches("@android:color/system_[a-z0-9_]+_" + mode));
        }
    }

    @Test
    public void lightAndDarkOverrideTheSameColoursWithTheSameRole() throws IOException {
        Map<String, String> all = read("values/colors_palette.xml");
        Map<String, String> light = new TreeMap<>();
        Map<String, String> dark = new TreeMap<>();
        all.forEach((k, v) -> {
            if (k.endsWith("_light")) {
                light.put(k.replaceAll("_light$", ""), v.replaceAll("_light$", ""));
            } else {
                dark.put(k.replaceAll("_dark$", ""), v.replaceAll("_dark$", ""));
            }
        });
        assertEquals(light, dark);
    }
}
