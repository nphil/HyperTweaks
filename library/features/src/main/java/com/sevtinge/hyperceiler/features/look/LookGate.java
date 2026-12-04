package com.sevtinge.hyperceiler.features.look;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;
import java.util.List;
import java.util.function.Function;

/**
 * Exact-build gate S1. Half (a) runs in the HyperTweaks app: {@link #prepare} hashes every APK of a table and,
 * when all digests match, returns the verified bundle (fingerprint, ready table). Half (b) runs inside
 * the hooked process: {@link #decide} compares that record with what the file looks like now, without reading
 * the file, and checks the OS build and the canary read-back. Anything that does not match means nothing is
 * applied in that process, with a reason.
 */
public final class LookGate {
    public static final String OK = "ok";
    public static final String REASON_OS = "skipped:os-build";
    public static final String REASON_NO_RECORD = "skipped:no-record";
    public static final String REASON_FINGERPRINT = "skipped:fingerprint";
    public static final String REASON_CANARY = "skipped:canary";

    /** What a file looked like when its digest was checked. */
    public record Stat(String path, long size, long mtime) {
    }

    public record Decision(boolean apply, String reason) {
    }

    private LookGate() {
    }

    /** One value to read back after attaching (S7): a colour that must equal a framework colour, or a dimension word. */
    public record Check(String name, String id, String kind, String ref, String refNight, int data) {
    }

    public record Canary(String name, String id, String value) {
    }

    /** The prepared bundle the app stores for a surface: the verified fingerprint, the ready resource table and what to read back. */
    public static final class Prepared {
        public String table;
        public String os;
        public List<String> layers = new ArrayList<>();
        /** The surfaces this table was built for (empty list: all of the table's surfaces, older records). */
        public List<String> surfaces = new ArrayList<>();
        public List<Stat> apks = new ArrayList<>();
        public List<String> installed = new ArrayList<>();
        public long updated;
        public List<Canary> canaries = new ArrayList<>();
        public List<Check> checks = new ArrayList<>();
        public byte[] arsc;
        public String arscId;
    }

    /**
     * Half (a), in the app on a background thread: hashes every APK of the table; when all digests match and the installed set of
     * files is exactly the table's, returns the bundle as JSON (fingerprint, ready table, read-back list). Null when anything
     * differs or the layers give an empty table.
     *
     * @param installed  every file of the installed package (base and splits)
     * @param updateTime the package manager's last update time of the package
     */
    public static String prepare(StyleTable table, Set<String> layers, Function<String, Path> files, Collection<String> installed,
                                 long updateTime) throws IOException {
        return prepare(table, layers, null, files, installed, updateTime);
    }

    /**
     * As above for the given surfaces only ({@code null}: all). A table with no entry for them still gives a verified bundle, with an
     * empty resource table: the process then has nothing to attach for that APK, but its files are still checked.
     */
    public static String prepare(StyleTable table, Set<String> layers, Set<String> surfaces, Function<String, Path> files,
                                 Collection<String> installed, long updateTime) throws IOException {
        Set<String> want = new TreeSet<>();
        for (StyleTable.Apk apk : table.apks) {
            want.add(apk.path);
        }
        if (!want.equals(new TreeSet<>(installed))) {
            return null;
        }
        byte[] arsc = ArscWriter.build(table, layers, surfaces);
        if (arsc == null) {
            arsc = new byte[0];
        }
        JsonObject root = new JsonObject();
        root.addProperty("table", table.table_id);
        root.addProperty("os", table.os_build);
        JsonArray lay = new JsonArray();
        new TreeSet<>(layers).forEach(lay::add);
        root.add("layers", lay);
        JsonArray surf = new JsonArray();
        if (surfaces != null) {
            new TreeSet<>(surfaces).forEach(surf::add);
        }
        root.add("surfaces", surf);
        JsonArray list = new JsonArray();
        for (StyleTable.Apk apk : table.apks) {
            Path file = files.apply(apk.path);
            if (file == null || !Files.isRegularFile(file) || Files.size(file) != apk.size) {
                return null;
            }
            if (!apk.sha256.equalsIgnoreCase(sha256(file))) {
                return null;
            }
            JsonObject o = new JsonObject();
            o.addProperty("path", apk.path);
            o.addProperty("size", Files.size(file));
            o.addProperty("mtime", Files.getLastModifiedTime(file).toMillis());
            list.add(o);
        }
        root.add("apks", list);
        JsonArray inst = new JsonArray();
        want.forEach(inst::add);
        root.add("installed", inst);
        root.addProperty("updated", updateTime);
        JsonArray can = new JsonArray();
        for (StyleTable.Canary c : table.canaries) {
            JsonObject o = new JsonObject();
            o.addProperty("n", c.name);
            o.addProperty("i", c.id);
            o.addProperty("v", c.value);
            can.add(o);
        }
        root.add("canaries", can);
        JsonArray chk = new JsonArray();
        for (StyleTable.Entry e : ArscWriter.chosen(table, layers, surfaces)) {
            JsonObject o = new JsonObject();
            o.addProperty("n", e.name);
            o.addProperty("i", e.id);
            if ("color".equals(e.type)) {
                o.addProperty("k", "c");
                o.addProperty("a", e.ref_id);
                if (e.ref_night_id != null) {
                    o.addProperty("b", e.ref_night_id);
                }
            } else if ("integer".equals(e.type)) {
                o.addProperty("k", "i");
                o.addProperty("d", Integer.parseInt(e.ours));
            } else {
                o.addProperty("k", "d");
                o.addProperty("d", ArscWriter.dimension(e.ours));
            }
            chk.add(o);
        }
        root.add("checks", chk);
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(arsc);
        root.addProperty("arscId", Long.toHexString(crc.getValue()) + "-" + arsc.length);
        root.addProperty("arsc", Base64.getEncoder().encodeToString(arsc));
        return root.toString();
    }

    /** The bundle, or null when it is missing or damaged. */
    public static Prepared parse(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            org.json.JSONObject root = new org.json.JSONObject(json);
            Prepared p = new Prepared();
            p.table = root.getString("table");
            p.os = root.getString("os");
            org.json.JSONArray a = root.getJSONArray("layers");
            for (int i = 0; i < a.length(); i++) {
                p.layers.add(a.getString(i));
            }
            a = root.optJSONArray("surfaces");
            for (int i = 0; a != null && i < a.length(); i++) {
                p.surfaces.add(a.getString(i));
            }
            a = root.getJSONArray("apks");
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.getJSONObject(i);
                p.apks.add(new Stat(o.getString("path"), o.getLong("size"), o.getLong("mtime")));
            }
            a = root.getJSONArray("installed");
            for (int i = 0; i < a.length(); i++) {
                p.installed.add(a.getString(i));
            }
            p.updated = root.getLong("updated");
            a = root.getJSONArray("canaries");
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.getJSONObject(i);
                p.canaries.add(new Canary(o.getString("n"), o.getString("i"), o.getString("v")));
            }
            a = root.getJSONArray("checks");
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.getJSONObject(i);
                String kind = o.getString("k");
                boolean color = "c".equals(kind);
                p.checks.add(new Check(o.getString("n"), o.getString("i"), kind,
                    color ? o.getString("a") : null, color && o.has("b") ? o.getString("b") : null,
                    color ? 0 : o.getInt("d")));
            }
            p.arscId = root.getString("arscId");
            p.arsc = Base64.getDecoder().decode(root.getString("arsc"));
            return p;
        } catch (org.json.JSONException | IllegalArgumentException damaged) {
            return null;
        }
    }

    public static String sha256(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[1 << 20];
            for (int n; (n = in.read(buf)) > 0; ) {
                md.update(buf, 0, n);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Half (b), inside the hooked process, without reading any file: OS build, bundle present and for the layers now switched on,
     * the installed set of files exactly the verified one, each file unchanged since it was hashed. The canary read-back is a
     * separate step (it needs a Resources object): pass its result to {@link #withCanaries}.
     *
     * @param prepared the stored bundle, or null
     * @param stat     the current size and time of a path, or null when the file is not there
     */
    public static Decision decide(String osBuild, Prepared prepared, Set<String> layers, Collection<String> installed,
                                  long updateTime, Function<String, Stat> stat) {
        return decide(osBuild, prepared, layers, null, installed, updateTime, stat);
    }

    /** As above; with {@code surfaces} the record must also have been built for exactly the switched-on surfaces. */
    public static Decision decide(String osBuild, Prepared prepared, Set<String> layers, Set<String> surfaces, Collection<String> installed,
                                  long updateTime, Function<String, Stat> stat) {
        if (prepared == null) {
            return new Decision(false, REASON_NO_RECORD);
        }
        if (osBuild == null || !osBuild.equals(prepared.os)) {
            return new Decision(false, REASON_OS);
        }
        if (!new TreeSet<>(layers).equals(new TreeSet<>(prepared.layers))) {
            return new Decision(false, REASON_NO_RECORD);
        }
        if (surfaces != null && !new TreeSet<>(surfaces).equals(new TreeSet<>(prepared.surfaces))) {
            return new Decision(false, REASON_NO_RECORD);
        }
        if (!new TreeSet<>(installed).equals(new TreeSet<>(prepared.installed))) {
            return new Decision(false, REASON_FINGERPRINT);
        }
        if (updateTime != prepared.updated) {
            return new Decision(false, REASON_FINGERPRINT);
        }
        for (Stat then : prepared.apks) {
            Stat now = stat.apply(then.path());
            if (now == null || !now.equals(then)) {
                return new Decision(false, REASON_FINGERPRINT);
            }
        }
        return new Decision(true, OK);
    }

    /** Folds the canary read-back (names whose stock value differed) into a decision. */
    public static Decision withCanaries(Decision d, List<String> mismatches) {
        if (!d.apply() || mismatches.isEmpty()) {
            return d;
        }
        return new Decision(false, REASON_CANARY + ":" + String.join(",", mismatches));
    }
}
