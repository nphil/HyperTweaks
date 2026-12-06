package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class LookGateTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private StyleTable table(Path apk) throws Exception {
        StyleTable t = TestTables.settings();
        StyleTable.Apk a = new StyleTable.Apk();
        a.path = "/system_ext/priv-app/Settings/Settings.apk";
        a.size = Files.size(apk);
        a.sha256 = LookGate.sha256(apk);
        t.apks = new ArrayList<>(List.of(a));
        return t;
    }

    private Path apk(String content) throws Exception {
        Path p = tmp.newFile().toPath();
        Files.writeString(p, content);
        Files.setLastModifiedTime(p, FileTime.fromMillis(1_700_000_000_000L));
        return p;
    }

    private static Function<String, LookGate.Stat> stat(Path p) {
        return path -> {
            try {
                return new LookGate.Stat(path, Files.size(p), Files.getLastModifiedTime(p).toMillis());
            } catch (Exception e) {
                return null;
            }
        };
    }

    private static final String APK = "/system_ext/priv-app/Settings/Settings.apk";
    private static final Set<String> COLORS = Set.of(StyleTable.LAYER_COLORS);
    private static final long UPDATED = 1_700_000_005_000L;

    private LookGate.Prepared prepared(StyleTable t, Path apk, List<String> installed) throws Exception {
        String json = LookGate.prepare(t, COLORS, path -> apk, installed, UPDATED);
        return LookGate.parse(json);
    }

    @Test
    public void theNameMapOfAnObfuscatedAppSurvivesTheRecordAndIsEmptyWithoutOne() throws Exception {
        Path apk = apk("settings apk");
        StyleTable t = table(apk);
        assertTrue(prepared(t, apk, List.of(APK)).names.isEmpty());
        t.names = new java.util.LinkedHashMap<>();
        t.names.put("miuix.preference.PreferenceGroupAdapter", "miuix.preference.k");
        t.names.put("miuix.preference.PreferenceGroupAdapter#onBindViewHolder", "q");
        LookGate.Prepared p = prepared(t, apk, List.of(APK));
        assertEquals("miuix.preference.k", p.names.get("miuix.preference.PreferenceGroupAdapter"));
        assertEquals("q", p.names.get("miuix.preference.PreferenceGroupAdapter#onBindViewHolder"));
        assertEquals(2, p.names.size());
    }

    @Test
    public void matchingBuildAndBundleApply() throws Exception {
        Path apk = apk("settings apk bytes");
        StyleTable t = table(apk);
        LookGate.Prepared p = prepared(t, apk, List.of(APK));
        assertNotNull(p);
        assertTrue(p.arsc.length > 0);
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(p.arsc);
        assertTrue("the stored table is the table that was built", (Long.toHexString(crc.getValue()) + "-" + p.arsc.length).equals(p.arscId));
        LookGate.Decision d = LookGate.decide(t.os_build, p, COLORS, null, stat(apk));
        assertTrue(d.reason(), d.apply());
    }

    @Test
    public void bundleIsOnlyForTheSurfacesItWasBuiltFor() throws Exception {
        Path apk = apk("settings apk bytes");
        StyleTable t = table(apk);
        String json = LookGate.prepare(t, COLORS, Set.of("settings"), path -> apk, List.of(APK), UPDATED);
        LookGate.Prepared p = LookGate.parse(json);
        assertEquals(List.of("settings"), p.surfaces);
        assertTrue(LookGate.decide(t.os_build, p, COLORS, Set.of("settings"), stat(apk)).apply());
        assertEquals(LookGate.REASON_NO_RECORD,
            LookGate.decide(t.os_build, p, COLORS, Set.of("settings", "shade"), stat(apk)).reason());
    }

    @Test
    public void tableWithNothingForTheSurfacesStillVerifiesFiles() throws Exception {
        Path apk = apk("plugin bytes");
        StyleTable t = table(apk);
        LookGate.Prepared p = LookGate.parse(LookGate.prepare(t, COLORS, Set.of("cc"), path -> apk, List.of(APK), UPDATED));
        assertNotNull(p);
        assertEquals(0, p.arsc.length);
        assertNull(LookGate.prepare(t, COLORS, Set.of("cc"), path -> apk, List.of(), UPDATED));
    }

    @Test
    public void anotherOsBuildAppliesNothing() throws Exception {
        Path apk = apk("x");
        StyleTable t = table(apk);
        LookGate.Prepared p = prepared(t, apk, List.of(APK));
        assertEquals(LookGate.REASON_OS, LookGate.decide("OS3.0.305.0.WPYMIXM", p, COLORS, null, stat(apk)).reason());
        assertEquals(LookGate.REASON_OS, LookGate.decide(null, p, COLORS, null, stat(apk)).reason());
    }

    @Test
    public void missingOrDamagedBundleAppliesNothing() throws Exception {
        Path apk = apk("x");
        StyleTable t = table(apk);
        assertNull(LookGate.parse((String) null));
        assertNull(LookGate.parse(""));
        assertNull(LookGate.parse("{not json"));
        assertNull(LookGate.parse("{\"table\":\"other\"}"));
        assertEquals(LookGate.REASON_NO_RECORD, LookGate.decide(t.os_build, null, COLORS, null, stat(apk)).reason());
    }

    @Test
    public void aBundleForOtherLayersIsNotUsed() throws Exception {
        Path apk = apk("x");
        StyleTable t = table(apk);
        LookGate.Prepared p = prepared(t, apk, List.of(APK));
        Set<String> more = Set.of(StyleTable.LAYER_COLORS, StyleTable.LAYER_SHAPES);
        assertEquals(LookGate.REASON_NO_RECORD, LookGate.decide(t.os_build, p, more, null, stat(apk)).reason());
    }

    @Test
    public void changedFileSizeOrTimeAppliesNothing() throws Exception {
        Path apk = apk("abc");
        StyleTable t = table(apk);
        LookGate.Prepared p = prepared(t, apk, List.of(APK));
        assertEquals(LookGate.REASON_FINGERPRINT, LookGate.decide(t.os_build, p, COLORS, null, x -> null).reason());
        assertEquals(LookGate.REASON_FINGERPRINT,
            LookGate.decide(t.os_build, p, COLORS, null, x -> new LookGate.Stat(x, 4, 1_700_000_000_000L)).reason());
        assertEquals(LookGate.REASON_FINGERPRINT,
            LookGate.decide(t.os_build, p, COLORS, null, x -> new LookGate.Stat(x, 3, 1_700_000_001_000L)).reason());
    }

    @Test
    public void aSplitAddedSinceTheDigestsWereCheckedAppliesNothing() throws Exception {
        Path apk = apk("abc");
        StyleTable t = table(apk);
        LookGate.Prepared p = prepared(t, apk, List.of(APK));
        // what the process loads now: the same base, other APKs elsewhere, and a split next to the base that the record never saw
        List<String> same = List.of("/system/framework/framework-res.apk", APK);
        assertTrue(LookGate.checkInstalledSet(p, same, stat(apk)).apply());
        List<String> withSplit = List.of("/system/framework/framework-res.apk", APK, "/system_ext/priv-app/Settings/split_config.xxhdpi.apk");
        assertEquals(List.of(APK, "/system_ext/priv-app/Settings/split_config.xxhdpi.apk"), LookGate.liveFiles(p, withSplit));
        assertEquals(LookGate.REASON_FINGERPRINT, LookGate.checkInstalledSet(p, withSplit, stat(apk)).reason());
    }

    @Test
    public void aBaseOrSplitThatIsGoneOrChangedAppliesNothing() throws Exception {
        Path apk = apk("abc");
        StyleTable t = table(apk);
        LookGate.Prepared p = prepared(t, apk, List.of(APK));
        assertEquals(LookGate.REASON_FINGERPRINT, LookGate.checkInstalledSet(p, List.of("/system/framework/framework-res.apk"), stat(apk)).reason());
        assertEquals(LookGate.REASON_FINGERPRINT, LookGate.checkInstalledSet(p, List.of(APK), x -> null).reason());
        assertEquals(LookGate.REASON_FINGERPRINT,
            LookGate.checkInstalledSet(p, List.of(APK), x -> new LookGate.Stat(x, 3, 1_700_000_009_000L)).reason());
        // a file in a sub-folder or another folder with a similar name is not part of the package
        assertEquals(List.of(APK), LookGate.liveFiles(p, List.of(APK, "/system_ext/priv-app/Settings/oat/Settings.vdex",
            "/system_ext/priv-app/SettingsOther/x.apk")));
    }

    @Test
    public void installingPackagesWithAnotherFileSetIsNotBundled() throws Exception {
        Path apk = apk("abc");
        StyleTable t = table(apk);
        // the table's file set is not what is installed: no bundle at all
        assertNull(LookGate.prepare(t, COLORS, path -> apk, List.of(APK, "/data/app/split_x.apk"), UPDATED));
        assertNull(LookGate.prepare(t, COLORS, path -> apk, List.of(), UPDATED));
    }

    @Test
    public void bundleIsNotCreatedWhenTheApkDiffers() throws Exception {
        Path apk = apk("original");
        StyleTable t = table(apk);
        List<String> inst = List.of(APK);
        Path other = apk("tampered");           // same length, other bytes
        assertNull(LookGate.prepare(t, COLORS, path -> other, inst, UPDATED));
        Path shorter = apk("short");
        assertNull(LookGate.prepare(t, COLORS, path -> shorter, inst, UPDATED));
        assertNull(LookGate.prepare(t, COLORS, path -> null, inst, UPDATED));
    }

    @Test
    public void aCanaryThatReadsDifferentlyStopsEverything() throws Exception {
        Path apk = apk("x");
        StyleTable t = table(apk);
        LookGate.Decision ok = LookGate.decide(t.os_build, prepared(t, apk, List.of(APK)), COLORS, null, stat(apk));
        assertTrue(LookGate.withCanaries(ok, List.of()).apply());
        LookGate.Decision bad = LookGate.withCanaries(ok, List.of("miuix_theme_radius_common"));
        assertFalse(bad.apply());
        assertEquals("skipped:canary:miuix_theme_radius_common", bad.reason());
    }
}
