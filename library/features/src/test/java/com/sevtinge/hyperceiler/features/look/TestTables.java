package com.sevtinge.hyperceiler.features.look;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

/** The committed name maps, framework colours and the material3e pack, read from the app's assets (tests run with the module as working directory). */
final class TestTables {
    static final Path LOOK = Paths.get("").toAbsolutePath().resolve("../../app/src/main/assets/hypertweaks/look").normalize();
    static final String OS = "OS3.0.304.0.WPYMIXM";

    private TestTables() {
    }

    static StyleTable nameMap(String surface) throws IOException {
        try (Reader r = Files.newBufferedReader(LOOK.resolve(OS + "-" + surface + ".json"))) {
            return StyleTable.parse(r);
        }
    }

    static Map<String, String> framework() throws IOException {
        try (Reader r = Files.newBufferedReader(LOOK.resolve(OS + "-framework.json"))) {
            return TableComposer.parseFramework(r);
        }
    }

    static DesignPack pack(String id) throws IOException {
        try (Reader r = Files.newBufferedReader(LOOK.resolve("packs/" + id + "/pack.json"))) {
            return DesignPack.parse(r);
        }
    }

    /** A name map with the values of a pack filled in. */
    static StyleTable compose(StyleTable nameMap, DesignPack pack) throws IOException {
        List<String> problems = TableComposer.compose(nameMap, pack, SlotList.ENGINE, framework());
        if (!problems.isEmpty()) {
            throw new AssertionError(problems.toString());
        }
        return nameMap;
    }

    static StyleTable settings() throws IOException {
        return compose(nameMap("settings"), pack("material3e"));
    }

    static StyleTable systemui() throws IOException {
        return compose(nameMap("systemui"), pack("material3e"));
    }

    static StyleTable plugin() throws IOException {
        return compose(nameMap("plugin"), pack("material3e"));
    }
}
