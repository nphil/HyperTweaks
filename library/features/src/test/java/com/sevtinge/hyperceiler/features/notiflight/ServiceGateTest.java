package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ServiceGateTest {
    /** A Context as Android has it: the first lookup before registration is remembered as "not found" for good. */
    private static final class StickyContext {
        boolean serviceRegistered;
        boolean notFound;
        int lookups;

        Object getSystemService() {
            lookups++;
            if (notFound) {
                return null;
            }
            if (!serviceRegistered) {
                notFound = true;
                return null;
            }
            return new Object();
        }
    }

    @Test
    public void startingBeforeThePowerServiceExistsStillFindsItLater() {
        StickyContext ctx = new StickyContext();
        ServiceGate<Object> gate = new ServiceGate<>(() -> ctx.serviceRegistered, ctx::getSystemService, 600);
        for (int i = 0; i < 40; i++) {
            assertNull(gate.poll());
        }
        assertEquals("the context was never asked while the service was missing", 0, ctx.lookups);
        ctx.serviceRegistered = true;
        assertNotNull(gate.poll());
        assertFalse(gate.exhausted());
    }

    @Test
    public void withoutTheGateTheStickyContextNeverRecovers() {
        StickyContext ctx = new StickyContext();
        assertNull(ctx.getSystemService());
        ctx.serviceRegistered = true;
        assertNull("this is the failure the gate prevents", ctx.getSystemService());
    }

    @Test
    public void theGateGivesUpAfterItsTries() {
        ServiceGate<Object> gate = new ServiceGate<>(() -> false, Object::new, 3);
        for (int i = 0; i < 3; i++) {
            assertNull(gate.poll());
        }
        assertTrue(gate.exhausted());
        assertNull(gate.poll());
    }
}
