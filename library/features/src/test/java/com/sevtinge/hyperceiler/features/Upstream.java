package com.sevtinge.hyperceiler.features;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;

/** Reads the real upstream files the registry points at (the tests run with the module as working directory). */
final class Upstream {
    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";
    private static final Path MODULE = Paths.get("").toAbsolutePath();
    private static final Path REPO = MODULE.resolve("../..").normalize();

    private Upstream() {
    }

    static Path repo(String relative) {
        return REPO.resolve(relative);
    }

    static Reader reader(String repoRelative) throws IOException {
        return Files.newBufferedReader(repo(repoRelative), StandardCharsets.UTF_8);
    }

    static FeatureRegistry registry() throws IOException {
        try (Reader r = reader("app/src/main/assets/hypertweaks/features.json")) {
            return FeatureRegistry.parse(r);
        }
    }

    static HookKeyIndex hookKeys() throws IOException {
        try (Reader r = reader("app/src/main/assets/hypertweaks/hook_keys.json")) {
            return HookKeyIndex.parse(r);
        }
    }

    /** The preference screen XML, from the core library or the app. */
    static Path screenFile(String xmlName) {
        Path core = repo("library/core/src/main/res/xml/" + xmlName + ".xml");
        return Files.exists(core) ? core : repo("app/src/main/res/xml/" + xmlName + ".xml");
    }

    static ScreenIndex screen(String xmlName) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        Document doc = f.newDocumentBuilder().parse(screenFile(xmlName).toFile());
        List<PrefNode> nodes = new ArrayList<>();
        walk(doc.getDocumentElement(), new ArrayList<>(), nodes);
        return new ScreenIndex(nodes);
    }

    private static void walk(Element e, List<String> inherited, List<PrefNode> out) {
        String key = attr(e, "key");
        String dependency = attr(e, "dependency");
        String tag = e.getTagName().substring(e.getTagName().lastIndexOf('.') + 1);
        // A row is disabled by its own dependency and by the dependencies of the groups around it.
        List<String> next = new ArrayList<>(inherited);
        if (dependency != null) {
            next.add(FeatureRegistry.stripPrefix(dependency));
        }
        out.add(new PrefNode(
            key == null ? null : FeatureRegistry.stripPrefix(key), tag, new ArrayList<>(next), attr(e, "defaultValue")));
        for (Node c = e.getFirstChild(); c != null; c = c.getNextSibling()) {
            if (c instanceof Element) {
                walk((Element) c, next, out);
            }
        }
    }

    private static String attr(Element e, String name) {
        return e.hasAttributeNS(ANDROID_NS, name) ? e.getAttributeNS(ANDROID_NS, name) : null;
    }

    /** True when libhook has a class or Kotlin object with this fully qualified name. */
    static boolean hookClassExists(String fqn) throws IOException {
        int dot = fqn.lastIndexOf('.');
        String pkg = fqn.substring(0, dot);
        String simple = fqn.substring(dot + 1);
        Path dir = repo("library/libhook/src/main/java/" + pkg.replace('.', '/'));
        if (!Files.isDirectory(dir)) {
            return false;
        }
        Pattern declaration = Pattern.compile("\\b(class|object)\\s+" + Pattern.quote(simple) + "\\b");
        try (java.util.stream.Stream<Path> files = Files.list(dir)) {
            for (Path p : (Iterable<Path>) files::iterator) {
                String name = p.getFileName().toString();
                if ((name.endsWith(".java") || name.endsWith(".kt"))
                    && declaration.matcher(new String(Files.readAllBytes(p), StandardCharsets.UTF_8)).find()) {
                    return true;
                }
            }
        }
        return false;
    }
}
