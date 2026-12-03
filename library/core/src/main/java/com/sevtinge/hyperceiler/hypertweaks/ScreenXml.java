package com.sevtinge.hyperceiler.hypertweaks;

import android.content.res.Resources;
import android.content.res.XmlResourceParser;

import com.sevtinge.hyperceiler.features.FeatureRegistry;
import com.sevtinge.hyperceiler.features.PrefNode;
import com.sevtinge.hyperceiler.features.ScreenIndex;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One upstream preference screen read from its compiled XML: the structure the feature rules need
 * ({@link ScreenIndex}) and the text of each keyed row, so a feature can be drawn as a single switch
 * with the wording upstream gave it.
 */
public final class ScreenXml {
    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";

    /** Text and default of one keyed row. Summary is null when the row has none. */
    public static final class Row {
        public final CharSequence title;
        public final CharSequence summary;
        public final boolean defaultValue;

        Row(CharSequence title, CharSequence summary, boolean defaultValue) {
            this.title = title;
            this.summary = summary;
            this.defaultValue = defaultValue;
        }
    }

    private final ScreenIndex index;
    private final Map<String, Row> rows;

    private ScreenXml(ScreenIndex index, Map<String, Row> rows) {
        this.index = index;
        this.rows = rows;
    }

    public ScreenIndex index() {
        return index;
    }

    /** The row for a key without prefix, or null when the screen has no such row. */
    public Row row(String key) {
        return rows.get(key);
    }

    static ScreenXml parse(Resources res, int xmlResId) {
        List<PrefNode> nodes = new ArrayList<>();
        Map<String, Row> rows = new HashMap<>();
        // Dependencies in force at each open element: a group's dependency disables its children too.
        Deque<List<String>> open = new ArrayDeque<>();
        try (XmlResourceParser p = res.getXml(xmlResId)) {
            for (int event = p.getEventType(); event != XmlPullParser.END_DOCUMENT; event = p.next()) {
                if (event == XmlPullParser.START_TAG) {
                    List<String> deps = open.isEmpty() ? List.of() : open.peek();
                    String dependency = p.getAttributeValue(ANDROID_NS, "dependency");
                    if (dependency != null) {
                        deps = new ArrayList<>(deps);
                        deps.add(FeatureRegistry.stripPrefix(dependency));
                    }
                    String rawKey = p.getAttributeValue(ANDROID_NS, "key");
                    String key = rawKey == null ? null : FeatureRegistry.stripPrefix(rawKey);
                    String name = p.getName();
                    String defaultValue = p.getAttributeValue(ANDROID_NS, "defaultValue");
                    nodes.add(new PrefNode(key, name.substring(name.lastIndexOf('.') + 1), deps, defaultValue));
                    if (key != null) {
                        rows.put(key, new Row(text(res, p, "title"), text(res, p, "summary"),
                            Boolean.parseBoolean(defaultValue)));
                    }
                    open.push(deps);
                } else if (event == XmlPullParser.END_TAG) {
                    open.pop();
                }
            }
        } catch (XmlPullParserException | IOException e) {
            throw new IllegalStateException("Cannot read preference screen " + xmlResId, e);
        }
        return new ScreenXml(new ScreenIndex(nodes), rows);
    }

    private static CharSequence text(Resources res, XmlResourceParser p, String attr) {
        int id = p.getAttributeResourceValue(ANDROID_NS, attr, 0);
        return id != 0 ? res.getText(id) : p.getAttributeValue(ANDROID_NS, attr);
    }
}
