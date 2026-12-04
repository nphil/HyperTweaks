package com.sevtinge.hyperceiler.features.look;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** The committed style tables, read from the app's assets (tests run with the module as working directory). */
final class TestTables {
    static final Path LOOK = Paths.get("").toAbsolutePath().resolve("../../app/src/main/assets/hypertweaks/look").normalize();

    private TestTables() {
    }

    static StyleTable settings() throws IOException {
        try (Reader r = Files.newBufferedReader(LOOK.resolve("OS3.0.304.0.WPYMIXM-settings.json"))) {
            return StyleTable.parse(r);
        }
    }

    static StyleTable systemui() throws IOException {
        try (Reader r = Files.newBufferedReader(LOOK.resolve("OS3.0.304.0.WPYMIXM-systemui.json"))) {
            return StyleTable.parse(r);
        }
    }
}
