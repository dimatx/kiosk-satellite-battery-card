// SPDX-License-Identifier: MIT
package dimatx.ksbattery;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Turns the discovery and watch payloads into the card data the Battery card reads as
 * {@code data.battery}.
 *
 * <p>Discovery names every battery; the watch render carries the current level of each. The
 * published rows are the ones a card can act on: binary low readings, numeric levels at or below
 * the highest Low a card can be set to (or the reading's own Battery Notes threshold, if that is
 * higher), and silent batteries. Which of them are low or critical is decided by each card's
 * settings, so two cards can share one rollup.
 *
 * <p>A battery is silent when its sensor is {@code unavailable}: an empty battery often stops the
 * device talking. Not silent: {@code unknown} (a sleepy device after a restart), a state Home
 * Assistant restored because its integration is not loaded, a battery whose device still reports
 * through another battery sensor, and a discovered battery missing from the render (rediscovery
 * settles that). The cards count a silent battery only after {@link #SILENT_AFTER_MS}, so a restart
 * or a reload never shows up; the row carries {@code since_ms} for that.
 */
final class Rollup {
    private Rollup() {}

    /**
     * The most rows published. Cards count low, critical and silent batteries from these rows, so
     * the cap is far above what a home has at or below 50%; the popup itself draws 50.
     */
    static final int MAX_ROWS = 400;

    /**
     * The most bytes of rows published. Kiosk Satellite holds at most 64 KB of a plugin's card data
     * and keeps the old data when a publish is larger, so the rows stop well short of it.
     */
    static final int MAX_ROW_BYTES = 48 * 1024;

    /** How long a battery must stay unavailable before it counts as silent: a day. */
    static final long SILENT_AFTER_MS = 24L * 60 * 60 * 1000;

    /** The highest Low a card setting can select, used while the cards' own settings are unknown. */
    static final double MAX_SELECTABLE_LOW = 50;

    private static final class Battery {
        String id = "";
        String name = "";
        String kind = "n";
        String device = "";
    }

    private static final class Reading {
        double level;
        boolean hasLevel;
        String state = "";
        double low;
        boolean hasLow;
        long sinceMs;
        String type = "";
        boolean restored;
        long replacedMs;
    }

    private static final class Row {
        Battery battery;
        Reading reading;
        boolean silent;
    }

    /** The data published before the first render arrives. */
    static Map<String, Object> emptyData(String state, boolean stale) {
        Map<String, Object> data = new HashMap<>();
        data.put("state", state);
        data.put("stale", stale);
        data.put("total", 0);
        data.put("unknown", 0);
        data.put("rows", new ArrayList<>());
        data.put("rows_overflow", 0);
        return data;
    }

    static Map<String, Object> build(String discoveryJson, String watchJson) throws Exception {
        return build(discoveryJson, watchJson, System.currentTimeMillis());
    }

    static Map<String, Object> build(String discoveryJson, String watchJson, long nowMs) throws Exception {
        return build(discoveryJson, watchJson, nowMs, MAX_SELECTABLE_LOW);
    }

    /**
     * @param maxLow the highest Low (or Critical) any placed card uses: levels above it are not
     *     published, unless the battery's own Battery Notes threshold is higher.
     */
    static Map<String, Object> build(String discoveryJson, String watchJson, long nowMs, double maxLow)
            throws Exception {
        List<Battery> batteries = new ArrayList<>();
        JSONArray discovered = new JSONObject(discoveryJson).optJSONArray("rows");
        if (discovered != null) {
            for (int i = 0; i < discovered.length(); i++) {
                JSONArray row = discovered.optJSONArray(i);
                if (row == null || row.length() < 1) continue;
                Battery battery = new Battery();
                battery.id = row.optString(0, "");
                if (battery.id.isEmpty()) continue;
                battery.name = row.optString(1, "");
                if (battery.name.isEmpty()) battery.name = battery.id;
                battery.kind = row.optString(2, "n");
                battery.device = row.optString(3, "");
                batteries.add(battery);
            }
        }

        Map<String, Reading> readings = new HashMap<>();
        if (watchJson != null && !watchJson.isEmpty()) {
            JSONArray watched = new JSONObject(watchJson).optJSONArray("rows");
            if (watched != null) {
                for (int i = 0; i < watched.length(); i++) {
                    JSONArray row = watched.optJSONArray(i);
                    if (row == null || row.length() < 3) continue;
                    String id = row.optString(0, "");
                    if (id.isEmpty()) continue;
                    Reading reading = new Reading();
                    if (!row.isNull(1)) {
                        Object level = row.opt(1);
                        if (level instanceof Number) {
                            reading.level = ((Number) level).doubleValue();
                            reading.hasLevel = true;
                        }
                    }
                    reading.state = row.optString(2, "");
                    if (row.length() > 3 && !row.isNull(3)) {
                        Object low = row.opt(3);
                        if (low instanceof Number) {
                            reading.low = ((Number) low).doubleValue();
                            reading.hasLow = true;
                        }
                    }
                    if (row.length() > 4) reading.sinceMs = row.optLong(4, 0L);
                    if (row.length() > 5 && !row.isNull(5)) reading.type = row.optString(5, "").trim();
                    if (row.length() > 6) reading.restored = row.optBoolean(6, false);
                    if (row.length() > 7) reading.replacedMs = Math.max(0L, row.optLong(7, 0L));
                    readings.put(id, reading);
                }
            }
        }

        // Devices that still report through one of their batteries: a silent sibling is not empty.
        java.util.Set<String> talking = new java.util.HashSet<>();
        for (Battery battery : batteries) {
            Reading reading = readings.get(battery.id);
            if (reading == null || battery.device.isEmpty() || reading.restored) continue;
            String state = reading.state.toLowerCase(Locale.US);
            if (!"unavailable".equals(state) && !"unknown".equals(state)) talking.add(battery.device);
        }

        List<Row> published = new ArrayList<>();
        int silent = 0;
        for (Battery battery : batteries) {
            Row row = new Row();
            row.battery = battery;
            row.reading = readings.get(battery.id);
            if (row.reading == null) continue;
            String state = row.reading.state.toLowerCase(Locale.US);
            if ("b".equals(battery.kind) ? "on".equals(state) : row.reading.hasLevel) {
                if (row.reading.hasLevel) {
                    double limit = Math.max(maxLow,
                        row.reading.hasLow ? row.reading.low : 0);
                    if (row.reading.level > limit) continue;
                }
            } else if ("unavailable".equals(state) && !row.reading.restored
                    && !talking.contains(battery.device)) {
                row.silent = true;
                if (row.reading.sinceMs > 0 && nowMs - row.reading.sinceMs >= SILENT_AFTER_MS) silent++;
            } else {
                continue;
            }
            published.add(row);
        }

        published.sort(Comparator
            .comparingInt((Row row) -> row.silent ? 2 : row.reading.hasLevel ? 0 : 1)
            .thenComparingDouble(row -> row.reading.hasLevel ? row.reading.level : 0)
            .thenComparing(row -> row.battery.name, String.CASE_INSENSITIVE_ORDER));

        List<Object> rows = new ArrayList<>();
        int bytes = 0;
        for (int i = 0; i < Math.min(MAX_ROWS, published.size()); i++) {
            Map<String, Object> out = row(published.get(i));
            bytes += new JSONObject(out).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length + 1;
            if (bytes > MAX_ROW_BYTES) break;
            rows.add(out);
        }

        Map<String, Object> data = new HashMap<>();
        data.put("state", batteries.isEmpty() ? "empty" : "ready");
        data.put("stale", false);
        data.put("total", batteries.size());
        data.put("unknown", silent);
        data.put("rows", rows);
        data.put("rows_overflow", Math.max(0, published.size() - rows.size()));
        return data;
    }

    /**
     * A comparable signature of everything the card shows, for publish-only-on-change. Rows carry
     * only stable values (the templates work out nothing from the clock), so an unchanged rollup has
     * an unchanged signature.
     */
    static String signature(Map<String, Object> data) {
        return new JSONObject(new TreeMap<>(data)).toString();
    }

    private static Map<String, Object> row(Row row) {
        Map<String, Object> out = new HashMap<>();
        out.put("id", row.battery.id);
        out.put("name", row.battery.name);
        out.put("kind", row.battery.kind);
        if (row.silent) out.put("silent", true);
        if (row.reading.hasLevel) out.put("level", row.reading.level);
        if (row.reading.hasLow) out.put("low_threshold", row.reading.low);
        out.put("state", row.reading.state);
        out.put("since_ms", row.reading.sinceMs);
        if (!row.reading.type.isEmpty()) out.put("type", row.reading.type);
        if (row.reading.replacedMs > 0) out.put("replaced_ms", row.reading.replacedMs);
        return out;
    }
}
