package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class EngineStartTest {
    private static final class FakeEnv implements EngineStart.Env {
        boolean booted;
        int failuresLeft;
        int starts;
        int undos;
        final List<Long> delays = new ArrayList<>();
        final List<String> statuses = new ArrayList<>();

        @Override
        public boolean bootCompleted() {
            return booted;
        }

        @Override
        public void start() throws Throwable {
            starts++;
            if (failuresLeft > 0) {
                failuresLeft--;
                throw new IllegalStateException("no broadcast\nyet");
            }
        }

        @Override
        public void undo() {
            undos++;
        }

        @Override
        public void schedule(long delayMs) {
            delays.add(delayMs);
        }

        @Override
        public void status(String text) {
            statuses.add(text);
        }
    }

    @Test
    public void doesNotStartBeforeBootCompleted() {
        FakeEnv env = new FakeEnv();
        EngineStart s = new EngineStart(env);
        s.run();
        s.run();
        s.run();
        assertEquals(0, env.starts);
        assertEquals(List.of(1000L, 1000L, 1000L), env.delays);
        assertEquals(List.of("waiting-boot"), env.statuses); // reported on change only
        env.booted = true;
        s.run();
        assertEquals(1, env.starts);
        assertTrue(s.started());
        assertEquals(List.of("waiting-boot", "started"), env.statuses);
        assertEquals(3, env.delays.size()); // nothing scheduled after the start
    }

    @Test
    public void backoffSchedule() {
        assertEquals(2000, EngineStart.retryDelayMs(1));
        assertEquals(5000, EngineStart.retryDelayMs(2));
        assertEquals(15000, EngineStart.retryDelayMs(3));
        assertEquals(60000, EngineStart.retryDelayMs(4));
        assertEquals(60000, EngineStart.retryDelayMs(19));
    }

    @Test
    public void failedStartIsUndoneAndRetriedThenSucceeds() {
        FakeEnv env = new FakeEnv();
        env.booted = true;
        env.failuresLeft = 2;
        EngineStart s = new EngineStart(env);
        s.run();
        s.run();
        assertFalse(s.started());
        assertEquals(2, env.undos);
        assertEquals(List.of(2000L, 5000L), env.delays);
        assertEquals("failed: java.lang.IllegalStateException: no broadcast yet (try 1)", env.statuses.get(0));
        assertEquals("failed: java.lang.IllegalStateException: no broadcast yet (try 2)", env.statuses.get(1));
        s.run();
        assertTrue(s.started());
        assertEquals("started", env.statuses.get(2));
        s.run(); // a late retry must not start twice
        assertEquals(3, env.starts);
    }

    @Test
    public void givesUpAfterTwentyTries() {
        FakeEnv env = new FakeEnv();
        env.booted = true;
        env.failuresLeft = Integer.MAX_VALUE;
        EngineStart s = new EngineStart(env);
        for (int i = 0; i < 40; i++) {
            s.run();
        }
        assertEquals(EngineStart.MAX_TRIES, env.starts);
        assertEquals(EngineStart.MAX_TRIES, env.undos);
        assertEquals(EngineStart.MAX_TRIES - 1, env.delays.size());
        assertEquals(List.of(2000L, 5000L, 15000L, 60000L, 60000L), env.delays.subList(0, 5));
        assertTrue(env.statuses.get(env.statuses.size() - 1).endsWith("(try 20)"));
    }

    @Test
    public void failureTextHandlesNullAndLongMessages() {
        assertEquals("failed: java.lang.NullPointerException (try 3)", EngineStart.describeFailure(new NullPointerException(), 3));
        String text = EngineStart.describeFailure(new RuntimeException("x".repeat(500)), 1);
        assertTrue(text.length() < 200);
        assertTrue(text.contains("...") && text.endsWith("(try 1)"));
    }
}
