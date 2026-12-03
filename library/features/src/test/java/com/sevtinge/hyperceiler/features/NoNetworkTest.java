package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.Test;

/**
 * Pins the "no network call of our own" rule so a later upstream merge cannot bring one back
 * unnoticed. Only the app-side modules are scanned; hook code (libhook) runs in other processes.
 */
public class NoNetworkTest {
    private static final String[] APP_SIDE = {
        "app/src", "library/core/src", "library/common/src", "library/provision/src"
    };

    /** The one allowed user-tapped fetch (terms text shown from the developer-only guide preview). */
    private static final String MARKDOWN_VIEW = "provision/widget/MarkdownView.java";

    private static List<Path> sources(String... roots) throws IOException {
        List<Path> out = new ArrayList<>();
        for (String root : roots) {
            Path dir = Upstream.repo(root);
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(dir)) {
                walk.filter(Files::isRegularFile)
                    .filter(p -> {
                        String n = p.getFileName().toString();
                        return n.endsWith(".java") || n.endsWith(".kt");
                    })
                    .forEach(out::add);
            }
        }
        return out;
    }

    private static List<String> filesContaining(List<Path> files, String needle) throws IOException {
        List<String> hits = new ArrayList<>();
        for (Path p : files) {
            if (Files.readString(p, StandardCharsets.UTF_8).contains(needle)) {
                hits.add(p.toString().replace('\\', '/'));
            }
        }
        return hits;
    }

    @Test
    public void onlyTheMarkdownViewOpensAnHttpConnection() throws IOException {
        List<Path> files = sources(APP_SIDE);
        assertTrue("scan found no sources", files.size() > 100);
        for (String needle : new String[] {
            "HttpURLConnection", "HttpsURLConnection", "openConnection(", "openStream(", "InetAddress",
            "java.net.Socket", "okhttp"
        }) {
            for (String hit : filesContaining(files, needle)) {
                assertTrue(needle + " found in " + hit, hit.endsWith(MARKDOWN_VIEW));
            }
        }
    }

    @Test
    public void removedServicesStayRemoved() throws IOException {
        List<Path> files = sources(APP_SIDE);
        for (String needle : new String[] {
            "api-hyperceiler.sevtinge.com", "NoticeProcessor", "GithubUserContentGetter",
            "avatars.githubusercontent", "api.github.com", "isInternetAvailable", "hyperceiler.expansion"
        }) {
            assertEquals(needle, List.of(), filesContaining(files, needle));
        }
    }

    @Test
    public void expansionLibraryIsGone() throws IOException {
        for (String file : new String[] {
            "gradle/libs.versions.toml", "app/build.gradle.kts", "library/libhook/build.gradle.kts",
            "library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/utils/api/DeviceHelper.kt"
        }) {
            String text = Files.readString(Upstream.repo(file), StandardCharsets.UTF_8);
            for (String line : text.split("\n")) {
                boolean comment = line.trim().startsWith("//") || line.trim().startsWith("#");
                assertTrue(file + ": " + line, comment || !line.contains("expansion"));
            }
        }
    }

    @Test
    public void noDeviceTokenOrSerialIsCollected() throws IOException {
        List<Path> files = sources("app/src", "library/core/src", "library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/utils");
        for (String needle : new String[] {"getDeviceToken", "ro.serialno", "ro.boot.cpuid", "Secure.ANDROID_ID"}) {
            assertEquals(needle, List.of(), filesContaining(files, needle));
        }
    }

    @Test
    public void appManifestRemovesInternetPermission() throws IOException {
        String manifest = Files.readString(Upstream.repo("app/src/main/AndroidManifest.xml"), StandardCharsets.UTF_8);
        assertTrue(manifest.contains("android.permission.INTERNET\" tools:node=\"remove\""));
        assertTrue(!manifest.contains("INTERNET\" />"));
    }

    @Test
    public void unsupportedOsNoLongerKillsTheApp() throws IOException {
        String home = Files.readString(Upstream.repo("app/src/main/java/com/sevtinge/hyperceiler/ui/HomePageActivity.java"),
            StandardCharsets.UTF_8);
        for (String needle : new String[] {"killProcess", "finishAffinity", "CountDownTimer", "isVersionListed"}) {
            assertTrue(needle + " is back in HomePageActivity", !home.contains(needle));
        }
    }

    @Test
    public void debugPropertiesUseTheHyperTweaksPrefix() throws IOException {
        List<Path> files = sources("app/src", "library/core/src", "library/common/src", "library/provision/src",
            "library/libhook/src");
        assertEquals(List.of(), filesContaining(files, "debug.hyperceiler."));
        try (Stream<Path> walk = Files.walk(Upstream.repo("app/src/main/cpp"))) {
            for (Path p : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                assertTrue(p.toString(), !Files.readString(p, StandardCharsets.UTF_8).contains("debug.hyperceiler."));
            }
        }
    }
}
