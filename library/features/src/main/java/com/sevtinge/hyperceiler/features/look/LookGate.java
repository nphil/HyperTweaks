package com.sevtinge.hyperceiler.features.look;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Exact-build gate S1. Half (a) runs in the HyperTweaks app: {@link #verify} hashes every APK of a table and,
 * when all digests match, returns the "verified" record (path, size, modification time). Half (b) runs inside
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

    /** Record JSON as stored in the preferences, or null when any digest or size differs. */
    public static String verify(StyleTable table, Function<String, Path> files) throws IOException {
        JsonObject root = new JsonObject();
        root.addProperty("table", table.table_id);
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
        return root.toString();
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
     * Decision inside the hooked process, in this order: OS build, record present and for this table, every APK of
     * the table unchanged since it was verified. The canary read-back is a separate step (needs a Resources object):
     * pass its result to {@link #withCanaries}.
     *
     * @param stat the current size and time of a path, or null when the file is not there
     */
    public static Decision decide(String osBuild, StyleTable table, String recordJson, Function<String, Stat> stat) {
        if (osBuild == null || !osBuild.equals(table.os_build)) {
            return new Decision(false, REASON_OS);
        }
        if (recordJson == null || recordJson.isEmpty()) {
            return new Decision(false, REASON_NO_RECORD);
        }
        List<Stat> recorded = new ArrayList<>();
        try {
            JsonObject root = JsonParser.parseString(recordJson).getAsJsonObject();
            if (!table.table_id.equals(root.get("table").getAsString())) {
                return new Decision(false, REASON_NO_RECORD);
            }
            for (JsonElement e : root.getAsJsonArray("apks")) {
                JsonObject o = e.getAsJsonObject();
                recorded.add(new Stat(o.get("path").getAsString(), o.get("size").getAsLong(), o.get("mtime").getAsLong()));
            }
        } catch (RuntimeException damaged) {
            return new Decision(false, REASON_NO_RECORD);
        }
        for (StyleTable.Apk apk : table.apks) {
            Stat now = stat.apply(apk.path);
            Stat then = null;
            for (Stat r : recorded) {
                if (r.path().equals(apk.path)) {
                    then = r;
                }
            }
            if (now == null || then == null || now.size() != apk.size || !now.equals(then)) {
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
