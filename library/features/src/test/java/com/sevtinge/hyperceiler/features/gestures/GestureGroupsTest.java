/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features.gestures;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.sevtinge.hyperceiler.features.gestures.GestureGroups.Group;
import com.sevtinge.hyperceiler.features.gestures.GestureGroups.Side;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class GestureGroupsTest {
    private static Set<String> keys(Side side) {
        return GestureGroups.all().stream().filter(g -> g.side() == side).map(Group::key).collect(Collectors.toSet());
    }

    @Test
    public void everySwitchOnRunsEverythingOnItsSide() {
        assertEquals(keys(Side.MIUI_HOME), GestureGroups.runnable(Side.MIUI_HOME, k -> true));
        assertEquals(keys(Side.LAUNCHER), GestureGroups.runnable(Side.LAUNCHER, k -> true));
    }

    @Test
    public void nothingOnRunsNothing() {
        assertTrue(GestureGroups.runnable(Side.MIUI_HOME, k -> false).isEmpty());
        assertTrue(GestureGroups.runnable(Side.LAUNCHER, k -> false).isEmpty());
    }

    @Test
    public void aGroupWhoseNeedIsOffDoesNotRunAndTakesItsDependantsWithIt() {
        // home hand-off needs launcher lifecycle, which needs "launcher stays alive", which needs default home
        Set<String> run = GestureGroups.runnable(Side.MIUI_HOME, k -> !k.equals(GestureGroups.DEFAULT_HOME));
        assertTrue(run.contains(GestureGroups.APP_THREAD));
        for (String k : List.of(GestureGroups.STAYS_ALIVE, GestureGroups.LAUNCHER_LIFECYCLE, GestureGroups.HOME_HANDOFF,
            GestureGroups.LEAVING_RECENTS, GestureGroups.PICTURE_TOUCHES, GestureGroups.LIGHT_DESKTOP, GestureGroups.NO_DOCK,
            GestureGroups.FLOATING_ICON, GestureGroups.TRACKING)) {
            assertTrue(k + " must not run without default home", !run.contains(k));
        }
        assertEquals(Set.of(GestureGroups.APP_THREAD), run);
    }

    @Test
    public void aSingleSwitchWithItsNeedsOffRunsNothing() {
        assertTrue(GestureGroups.runnable(Side.MIUI_HOME, k -> k.equals(GestureGroups.NO_DOCK)).isEmpty());
        assertEquals(List.of(GestureGroups.NO_DOCK), GestureGroups.blocked(Side.MIUI_HOME, k -> k.equals(GestureGroups.NO_DOCK)));
        assertEquals(Set.of(GestureGroups.DEFAULT_HOME, GestureGroups.NO_DOCK),
            GestureGroups.runnable(Side.MIUI_HOME, k -> k.equals(GestureGroups.NO_DOCK) || k.equals(GestureGroups.DEFAULT_HOME)));
    }

    @Test
    public void launcherHandoverNeedsTheIconReports() {
        assertTrue(GestureGroups.runnable(Side.LAUNCHER, k -> k.equals(GestureGroups.LAUNCHER_HANDOVER)).isEmpty());
        assertEquals(Set.of(GestureGroups.LAUNCHER_WALLPAPER),
            GestureGroups.runnable(Side.LAUNCHER, k -> k.equals(GestureGroups.LAUNCHER_WALLPAPER)));
    }

    @Test
    public void aGroupIsGivenTheFirstNeedThatDidNotInstall() {
        Group handoff = GestureGroups.byKey(GestureGroups.HOME_HANDOFF);
        assertNull(GestureGroups.missingNeed(handoff, Set.of(GestureGroups.LAUNCHER_LIFECYCLE)));
        assertEquals(GestureGroups.LAUNCHER_LIFECYCLE, GestureGroups.missingNeed(handoff, Set.of()));
        // switched on is not enough: only what really went in counts
        assertNull(GestureGroups.missingNeed(GestureGroups.byKey(GestureGroups.APP_THREAD), Set.of()));
    }

    @Test
    public void installingInListOrderNeverMeetsAGroupBeforeItsNeeds() {
        Set<String> seen = new HashSet<>();
        for (Group g : GestureGroups.all()) {
            assertNull(g.key() + " comes before something it needs", GestureGroups.missingNeed(g, seen));
            seen.add(g.key());
        }
    }

    @Test
    public void aSwitchOfTheOtherSideIsIgnored() {
        assertTrue(GestureGroups.runnable(Side.LAUNCHER, k -> keys(Side.MIUI_HOME).contains(k)).isEmpty());
    }

    @Test
    public void onlyKnownPackagesTakePart() {
        assertEquals(Side.MIUI_HOME, GestureGroups.sideOf("com.miui.home"));
        assertEquals(Side.MIUI_HOME, GestureGroups.sideOf("com.mi.android.globallauncher"));
        assertEquals(Side.LAUNCHER, GestureGroups.sideOf("ginlemon.flowerfree"));
        assertEquals(Side.LAUNCHER, GestureGroups.sideOf("app.lawnchair"));
        assertNull(GestureGroups.sideOf("com.android.settings"));
        assertNull(GestureGroups.sideOf("com.miui.home.launcher.extension"));
        assertNull(GestureGroups.sideOf("system"));
        assertNull(GestureGroups.sideOf(null));
    }

    @Test
    public void keysAndRuleClassesAreUniqueAndRequirementsComeFirst() {
        Set<String> seenKeys = new HashSet<>();
        Set<String> seenClasses = new HashSet<>();
        for (Group g : GestureGroups.all()) {
            for (String need : g.requires()) {
                assertTrue(g.key() + " needs " + need + " which must be listed earlier", seenKeys.contains(need));
                assertEquals("a group needs only its own side", g.side(), GestureGroups.byKey(need).side());
            }
            assertTrue("duplicate key " + g.key(), seenKeys.add(g.key()));
            assertTrue("duplicate rule class " + g.ruleClass(), seenClasses.add(g.ruleClass()));
            assertTrue(g.key().startsWith("gestures_"));
        }
        assertEquals(18, seenKeys.size());
    }

    @Test
    public void everyRuleClassIsDeclaredInLibhook() throws IOException {
        Path dir = findGesturesDir();
        StringBuilder all = new StringBuilder();
        try (var files = Files.list(dir)) {
            for (Path p : (Iterable<Path>) files::iterator) {
                String n = p.getFileName().toString();
                if (n.endsWith(".kt") || n.endsWith(".java")) all.append(Files.readString(p)).append('\n');
            }
        }
        for (Group g : GestureGroups.all()) {
            Matcher m = Pattern.compile("\\b(class|object)\\s+" + g.ruleClass() + "\\b").matcher(all);
            assertTrue(g.ruleClass() + " has no declaration in libhook/gestures", m.find());
        }
    }

    private static Path findGesturesDir() {
        String rel = "src/main/java/" + GestureGroups.RULE_PACKAGE.replace('.', '/');
        for (Path base : List.of(Path.of("../libhook"), Path.of("library/libhook"))) {
            Path d = base.resolve(rel);
            if (Files.isDirectory(d)) return d;
        }
        throw new AssertionError("libhook gestures directory not found from " + Path.of("").toAbsolutePath());
    }
}
