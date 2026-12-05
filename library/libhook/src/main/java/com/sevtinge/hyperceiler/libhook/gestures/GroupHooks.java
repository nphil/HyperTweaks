/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.libhook.gestures;

import java.lang.reflect.Executable;
import java.util.ArrayList;
import java.util.List;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedInterface.HookHandle;
import io.github.libxposed.api.XposedModule;

/**
 * Installs one gesture group all or nothing. While a group is being set up, every hook it asks for is only noted down: the
 * group first finds all the classes and methods it needs (a missing one throws and nothing is installed), and only then are
 * the hooks put in, in the order asked. Should one of those fail, the ones already put in are taken out again. So the app
 * never runs with half a group. Hooks asked for at any other time (later, from a hooker) are installed at once.
 */
final class GroupHooks {
    private record Held(Executable target, XposedInterface.Hooker hooker) {
    }

    private final XposedModule xposed;
    private final List<Held> held = new ArrayList<>();
    private volatile Thread collector;
    private String group;

    GroupHooks(XposedModule xposed) {
        this.xposed = xposed;
    }

    /** What a group's code gets in place of the framework's builder. */
    final class Hook {
        private final Executable target;

        private Hook(Executable target) {
            this.target = target;
        }

        void intercept(XposedInterface.Hooker hooker) {
            if (collector == Thread.currentThread()) {
                held.add(new Held(target, hooker));
            } else {
                install(target, hooker);
            }
        }
    }

    Hook hook(Executable target) {
        return new Hook(target);
    }

    /** From now on this thread's hooks are held for {@code key}. */
    void begin(String key) {
        held.clear();
        group = key;
        collector = Thread.currentThread();
    }

    /** Installs everything held, or nothing: on a failure the hooks made so far are removed and the error is passed on. */
    void commit() throws Throwable {
        collector = null;
        List<HookHandle> done = new ArrayList<>(held.size());
        try {
            for (Held h : held) done.add(install(h.target, h.hooker));
        } catch (Throwable t) {
            for (HookHandle d : done) {
                try {
                    d.unhook();
                } catch (Throwable ignored) {
                    // nothing more can be done for this one
                }
            }
            throw t;
        } finally {
            held.clear();
        }
        for (int i = 0; i < done.size(); i++) GestureReport.hooked(group);
    }

    /** Drops what was held: the group did not set up. */
    void abandon() {
        collector = null;
        held.clear();
    }

    private HookHandle install(Executable target, XposedInterface.Hooker hooker) {
        return xposed.hook(target).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(hooker);
    }
}
