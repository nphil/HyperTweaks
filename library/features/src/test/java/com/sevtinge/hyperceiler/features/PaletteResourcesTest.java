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
    public void everyOverrideIsASystemPaletteColourInTheMatchingMode() throws IOException {
        Map<String, String> light = read("values/colors_palette.xml");
        Map<String, String> dark = read("values-night/colors_palette.xml");
        assertFalse(light.isEmpty());
        for (Map.Entry<String, String> e : light.entrySet()) {
            assertTrue(e.getKey(), e.getKey().startsWith("miuix_") && e.getKey().endsWith("_light"));
            assertTrue(e.getValue(), e.getValue().matches("@android:color/system_[a-z0-9_]+_light"));
        }
        for (Map.Entry<String, String> e : dark.entrySet()) {
            assertTrue(e.getKey(), e.getKey().startsWith("miuix_") && e.getKey().endsWith("_dark"));
            assertTrue(e.getValue(), e.getValue().matches("@android:color/system_[a-z0-9_]+_dark"));
        }
    }

    @Test
    public void lightAndNightOverrideTheSameColours() throws IOException {
        Map<String, String> light = read("values/colors_palette.xml");
        Map<String, String> dark = read("values-night/colors_palette.xml");
        Map<String, String> lightBase = new TreeMap<>();
        light.forEach((k, v) -> lightBase.put(k.replaceAll("_light$", ""), v.replaceAll("_light$", "")));
        Map<String, String> darkBase = new TreeMap<>();
        dark.forEach((k, v) -> darkBase.put(k.replaceAll("_dark$", ""), v.replaceAll("_dark$", "")));
        assertEquals(lightBase, darkBase);
    }
}
