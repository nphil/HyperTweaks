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

    @Test
    public void matchingBuildAndRecordApply() throws Exception {
        Path apk = apk("settings apk bytes");
        StyleTable t = table(apk);
        String record = LookGate.verify(t, path -> apk);
        assertNotNull(record);
        LookGate.Decision d = LookGate.decide(t.os_build, t, record, stat(apk));
        assertTrue(d.reason(), d.apply());
    }

    @Test
    public void anotherOsBuildAppliesNothing() throws Exception {
        Path apk = apk("x");
        StyleTable t = table(apk);
        String record = LookGate.verify(t, path -> apk);
        assertEquals(LookGate.REASON_OS, LookGate.decide("OS3.0.305.0.WPYMIXM", t, record, stat(apk)).reason());
        assertEquals(LookGate.REASON_OS, LookGate.decide(null, t, record, stat(apk)).reason());
    }

    @Test
    public void missingOrDamagedRecordAppliesNothing() throws Exception {
        Path apk = apk("x");
        StyleTable t = table(apk);
        assertEquals(LookGate.REASON_NO_RECORD, LookGate.decide(t.os_build, t, null, stat(apk)).reason());
        assertEquals(LookGate.REASON_NO_RECORD, LookGate.decide(t.os_build, t, "", stat(apk)).reason());
        assertEquals(LookGate.REASON_NO_RECORD, LookGate.decide(t.os_build, t, "{not json", stat(apk)).reason());
        assertEquals(LookGate.REASON_NO_RECORD, LookGate.decide(t.os_build, t, "{\"table\":\"other\",\"apks\":[]}", stat(apk)).reason());
    }

    @Test
    public void changedPathSizeOrTimeAppliesNothing() throws Exception {
        Path apk = apk("abc");
        StyleTable t = table(apk);
        String record = LookGate.verify(t, path -> apk);
        // path gone
        assertEquals(LookGate.REASON_FINGERPRINT, LookGate.decide(t.os_build, t, record, p -> null).reason());
        // size differs
        assertEquals(LookGate.REASON_FINGERPRINT,
            LookGate.decide(t.os_build, t, record, p -> new LookGate.Stat(p, 4, 1_700_000_000_000L)).reason());
        // modification time differs (package replaced)
        assertEquals(LookGate.REASON_FINGERPRINT,
            LookGate.decide(t.os_build, t, record, p -> new LookGate.Stat(p, 3, 1_700_000_001_000L)).reason());
        // another path
        StyleTable moved = table(apk);
        moved.apks.get(0).path = "/product/app/Other.apk";
        assertEquals(LookGate.REASON_FINGERPRINT, LookGate.decide(t.os_build, moved, record, stat(apk)).reason());
    }

    @Test
    public void digestRecordIsNotCreatedWhenTheApkDiffers() throws Exception {
        Path apk = apk("original");
        StyleTable t = table(apk);
        Path other = apk("tampered");           // same length, other bytes
        assertNull(LookGate.verify(t, path -> other));
        Path shorter = apk("short");
        assertNull(LookGate.verify(t, path -> shorter));
        assertNull(LookGate.verify(t, path -> null));
    }

    @Test
    public void aCanaryThatReadsDifferentlyStopsEverything() throws Exception {
        Path apk = apk("x");
        StyleTable t = table(apk);
        LookGate.Decision ok = LookGate.decide(t.os_build, t, LookGate.verify(t, path -> apk), stat(apk));
        assertTrue(LookGate.withCanaries(ok, List.of()).apply());
        LookGate.Decision bad = LookGate.withCanaries(ok, List.of("miuix_theme_radius_common"));
        assertFalse(bad.apply());
        assertEquals("skipped:canary:miuix_theme_radius_common", bad.reason());
    }
}
