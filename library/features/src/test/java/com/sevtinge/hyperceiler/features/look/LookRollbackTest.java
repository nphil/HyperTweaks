package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class LookRollbackTest {
    @Test
    public void changesAreUndoneNewestFirstAndOnlyOnce() {
        LookRollback r = new LookRollback();
        List<String> log = new ArrayList<>();
        assertTrue(r.live());
        r.onRevoke(() -> log.add("font"));
        r.onRevoke(() -> log.add("cc-switch"));
        r.revoke();
        r.revoke();
        assertEquals(List.of("cc-switch", "font"), log);
        assertFalse(r.live());
    }

    @Test
    public void aFailingUndoDoesNotStopTheOthers() {
        LookRollback r = new LookRollback();
        List<String> log = new ArrayList<>();
        r.onRevoke(() -> log.add("first"));
        r.onRevoke(() -> {
            throw new IllegalStateException("boom");
        });
        r.onRevoke(() -> log.add("last"));
        r.revoke();
        assertEquals(List.of("last", "first"), log);
    }

    @Test
    public void aChangeThatArrivesAfterTheRollbackIsRefusedAndUndoneAtOnce() {
        LookRollback r = new LookRollback();
        r.revoke();
        List<String> log = new ArrayList<>();
        // the font swap that was queued before the rollback and runs after it
        assertFalse(r.onRevoke(() -> log.add("font undone")));
        assertEquals(List.of("font undone"), log);
    }

    @Test
    public void nothingRegisteredStillRevokesCleanly() {
        LookRollback r = new LookRollback();
        r.revoke();
        assertFalse(r.live());
    }
}
