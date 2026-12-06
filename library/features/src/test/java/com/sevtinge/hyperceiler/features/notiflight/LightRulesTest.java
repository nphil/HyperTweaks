package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class LightRulesTest {
    private static final LedEffect DEF = LedEffect.solid(0x111111);
    private static final LedEffect APP = LedEffect.solid(0x222222);
    private static final LedEffect GROUP = LedEffect.solid(0x333333);
    private static final LedEffect CONTACT = LedEffect.solid(0x444444);

    private static LightRules all() {
        return LightRules.empty()
            .with(LightRules.DEFAULT, DEF)
            .with(LightRules.app("chat"), APP)
            .with(LightRules.group("chat", "Family"), GROUP)
            .with(LightRules.contact("chat", "Alice"), CONTACT);
    }

    @Test
    public void contactBeatsGroupBeatsAppBeatsDefault() {
        LightRules r = all();
        assertEquals(CONTACT, r.resolve("chat", "Alice", "Family"));
        assertEquals(GROUP, r.resolve("chat", "Bob", "Family"));
        assertEquals(APP, r.resolve("chat", "Bob", null));
        assertEquals(DEF, r.resolve("other", "Alice", "Family"));
        assertNull(LightRules.empty().resolve("chat", "Alice", null));
    }

    @Test
    public void namesMatchWithoutCaseOrExtraSpaces() {
        assertEquals(CONTACT, all().resolve("chat", "  alice ", null));
        assertEquals(GROUP, all().resolve("chat", null, "FAMILY"));
        assertEquals(CONTACT, LightRules.empty().with(LightRules.contact("c", "Mary  Ann"), CONTACT).resolve("c", "mary ann", null));
    }

    @Test
    public void storedTextRoundTripsEvenWithPipesAndLineBreaksInNames() {
        LightRules r = all().with(LightRules.contact("chat", "A|B\nC%"), GROUP);
        LightRules back = LightRules.parse(r.serialize());
        assertEquals(GROUP, back.resolve("chat", "a|b\nc%", null));
        assertEquals(r.serialize(), back.serialize());
        assertEquals(Arrays.asList("Alice", "A|B\nC%"), back.names("C", "chat"));
        assertEquals(Arrays.asList("Family"), back.names("G", "chat"));
    }

    @Test
    public void junkLinesAreSkipped() {
        LightRules r = LightRules.parse("nonsense\nA|only\nA||" + APP.serialize() + "\nC|p||" + APP.serialize()
            + "\nA|good|" + APP.serialize() + "\nA|bad|notAnEffect");
        assertEquals(Arrays.asList("good"), r.packages());
        assertTrue(LightRules.parse(null).isEmpty());
    }

    @Test
    public void onlyAppsWithPeopleRulesNeedTheirNotificationsRead() {
        assertTrue(all().hasPeopleRules("chat"));
        assertFalse(all().hasPeopleRules("other"));
        assertFalse(LightRules.empty().with(LightRules.app("x"), APP).hasPeopleRules("x"));
    }

    @Test
    public void removingRulesWorks() {
        LightRules r = all().without(LightRules.contact("chat", "alice"));
        assertEquals(GROUP, r.resolve("chat", "Alice", "Family"));
        LightRules none = all().withoutApp("chat");
        assertEquals(DEF, none.resolve("chat", "Alice", "Family"));
        assertEquals(Arrays.asList(), none.packages());
    }
}
