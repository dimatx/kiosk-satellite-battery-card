// SPDX-License-Identifier: MIT
package dimatx.ksbattery;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Plain-JVM checks of the rollup and template event parsing; run by tests/test_rollup.py. */
public final class RollupTest {
    private static int failures;

    public static void main(String[] args) throws Exception {
        rowsFollowTheBandsACardCanSet();
        aMissingReadingWaitsForRediscovery();
        aBatteryIsSilentOnlyWhenUnavailableForADay();
        homeBatteriesComeFromTheEnergySettings();
        binarySensorsOnlyCountWhenOn();
        aHigherDeviceThresholdKeepsTheRow();
        rowsAreOrderedAndCapped();
        signatureIsStableForTheSameRollup();
        emptyDiscoveryIsNotAllClear();
        publishedDataStaysWithinTheKeyLimit();
        templateEventsAreRead();
        watchNamesEveryEntity();
        discoverySkipsMirrorsPhonesAndRechargeables();
        watchIsChunkedAndMerged();
        rowsStopShortOfTheCardDataLimit();
        theCardsSettingsNarrowWhatIsPublished();
        if (failures > 0) {
            System.err.println(failures + " check(s) failed");
            System.exit(1);
        }
        System.out.println("RollupTest passed");
    }

    private static String discovered(String... rows) {
        return "{\"rows\":[" + String.join(",", rows) + "]}";
    }

    private static String battery(String id, String name, String kind) {
        return "[\"" + id + "\",\"" + name + "\",\"" + kind + "\"]";
    }

    private static String watched(String... rows) {
        return "{\"rows\":[" + String.join(",", rows) + "]}";
    }

    private static String reading(String id, String level, String state, String low, long since) {
        return "[\"" + id + "\"," + level + ",\"" + state + "\"," + low + "," + since + "]";
    }

    @SuppressWarnings("unchecked")
    private static void rowsFollowTheBandsACardCanSet() throws Exception {
        String discovery = discovered(
            battery("sensor.a", "A", "n"), battery("sensor.b", "B", "n"),
            battery("sensor.c", "C", "n"), battery("sensor.d", "D", "n"),
            battery("binary_sensor.e", "E", "b"), battery("binary_sensor.f", "F", "b"));
        String watch = watched(
            reading("sensor.a", "45.0", "45", "null", 1),
            reading("sensor.b", "15.0", "15", "null", 2),
            reading("sensor.c", "5.0", "5", "null", 3),
            reading("binary_sensor.e", "null", "off", "null", 4),
            reading("binary_sensor.f", "null", "on", "null", 5));
        Map<String, Object> data = Rollup.build(discovery, watch);
        check("state", "ready", data.get("state"));
        check("total", 6, data.get("total"));
        check("nothing silent", 0, data.get("unknown"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        check("rows", 4, rows.size());
        check("lowest first", "C", rows.get(0).get("name"));
        check("then the next", "B", rows.get(1).get("name"));
        check("then the highest kept", "A", rows.get(2).get("name"));
        check("a low binary is a row", "F", rows.get(3).get("name"));
        check("a healthy binary is not", 0, count(rows, "E"));
        check("a battery missing from the render is not", 0, count(rows, "D"));
    }

    @SuppressWarnings("unchecked")
    private static void aMissingReadingWaitsForRediscovery() throws Exception {
        String discovery = discovered(battery("sensor.a", "A", "n"), battery("sensor.b", "B", "n"));
        Map<String, Object> data = Rollup.build(discovery, watched(reading("sensor.a", "80.0", "80", "null", 1)));
        check("nothing published", 0, ((List<?>) data.get("rows")).size());
        check("nothing silent", 0, data.get("unknown"));
        check("still ready", "ready", data.get("state"));
    }

    private static String device(String id, String name, String kind, String device) {
        return "[\"" + id + "\",\"" + name + "\",\"" + kind + "\",\"" + device + "\"]";
    }

    @SuppressWarnings("unchecked")
    private static void aBatteryIsSilentOnlyWhenUnavailableForADay() throws Exception {
        long now = 10L * Rollup.SILENT_AFTER_MS;
        long dayAgo = now - Rollup.SILENT_AFTER_MS - 60_000;
        long hourAgo = now - 3_600_000;
        String discovery = discovered(
            device("sensor.gone", "Gone", "n", "d1"), device("sensor.restart", "Restart", "n", "d2"),
            device("sensor.sleepy", "Sleepy", "n", "d3"), device("sensor.restored", "Restored", "n", "d4"),
            device("sensor.ws_backup", "Backup", "n", "d5"), device("sensor.ws_cap", "Capacitor", "n", "d5"),
            device("binary_sensor.door", "Door", "b", "d6"));
        String watch = "{\"rows\":["
            + "[\"sensor.gone\",null,\"unavailable\",null," + dayAgo + ",null,false],"
            + "[\"sensor.restart\",null,\"unavailable\",null," + hourAgo + ",null,false],"
            + "[\"sensor.sleepy\",null,\"unknown\",null," + dayAgo + ",null,false],"
            + "[\"sensor.restored\",null,\"unavailable\",null," + dayAgo + ",null,true],"
            + "[\"sensor.ws_backup\",null,\"unavailable\",null," + dayAgo + ",null,false],"
            + "[\"sensor.ws_cap\",80,\"80\",null,1,null,false],"
            + "[\"binary_sensor.door\",null,\"unavailable\",null," + dayAgo + ",null,false]]}";
        Map<String, Object> data = Rollup.build(discovery, watch, now);
        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        check("a day unavailable is silent", true, rows.get(0).get("silent"));
        check("a binary can be silent", 1, count(rows, "Door"));
        check("an hour unavailable is published, for the card to count later", 1, count(rows, "Restart"));
        check("only a day or more counts now", 2, data.get("unknown"));
        check("unknown is a sleepy device, not silent", 0, count(rows, "Sleepy"));
        check("restored is the integration, not the battery", 0, count(rows, "Restored"));
        check("a device that still reports is fine", 0, count(rows, "Backup"));
        check("silent rows last", "Restart", rows.get(rows.size() - 1).get("name"));
    }

    private static void homeBatteriesComeFromTheEnergySettings() {
        Map<String, Object> battery = new HashMap<>();
        battery.put("type", "battery");
        battery.put("stat_energy_from", "sensor.powerwall_out");
        battery.put("stat_energy_to", "sensor.powerwall_in");
        battery.put("power_config", java.util.Collections.singletonMap("stat_rate", "sensor.powerwall_power"));
        Map<String, Object> grid = new HashMap<>();
        grid.put("type", "grid");
        grid.put("stat_energy_from", "sensor.grid");
        Map<String, Object> prefs = new HashMap<>();
        prefs.put("energy_sources", Arrays.asList(grid, battery));
        List<String> names = Providers.homeBatteryNames(prefs);
        check("battery sources only", 3, names.size());
        if (!names.contains("sensor.powerwall_power")) fail("nested names are missed");
        if (names.contains("sensor.grid")) fail("a grid source is a home battery");
        check("no energy settings", 0, Providers.homeBatteryNames(null).size());
        String template = Providers.discovery(true, "", true, Arrays.asList("sensor.powerwall_out", "x') or ('x", "tesla:import"));
        if (!template.contains("['sensor.powerwall_out'] | map('device_id')")) fail("home batteries: " + template);
        if (!template.contains("or did in home")) fail("home battery devices are not left out");
    }

    @SuppressWarnings("unchecked")
    private static void binarySensorsOnlyCountWhenOn() throws Exception {
        String discovery = discovered(
            battery("binary_sensor.a", "A", "b"),
            battery("binary_sensor.b", "B", "b"),
            battery("binary_sensor.c", "C", "b"));
        Map<String, Object> data = Rollup.build(discovery, watched(
            reading("binary_sensor.a", "null", "on", "null", 1),
            reading("binary_sensor.b", "null", "off", "null", 2),
            reading("binary_sensor.c", "null", "unavailable", "null", 3)));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        check("on is a row", 1, count(rows, "A"));
        check("off is not", 0, count(rows, "B"));
        check("unavailable is a row", 1, count(rows, "C"));
        check("unknown counts only the unreadable one", 1, data.get("unknown"));
        check("no binary carries a level", null, rows.get(0).get("level"));
    }

    @SuppressWarnings("unchecked")
    private static void aHigherDeviceThresholdKeepsTheRow() throws Exception {
        String discovery = discovered(battery("sensor.a", "A", "n"), battery("sensor.b", "B", "n"));
        Map<String, Object> data = Rollup.build(discovery, watched(
            reading("sensor.a", "52.0", "52", "60.0", 1),
            reading("sensor.b", "52.0", "52", "null", 2)));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        check("the device threshold keeps it", 1, count(rows, "A"));
        check("the card range drops the other", 0, count(rows, "B"));
        check("the threshold is published", 60.0, rows.get(0).get("low_threshold"));
    }

    @SuppressWarnings("unchecked")
    private static void rowsAreOrderedAndCapped() throws Exception {
        List<String> names = new ArrayList<>();
        List<String> watch = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            names.add(battery("sensor.m" + i, "M" + i, "n"));
            watch.add(reading("sensor.m" + i, String.valueOf(i % 40), "x", "null", i));
        }
        Map<String, Object> data = Rollup.build(discovered(names.toArray(new String[0])),
            watched(watch.toArray(new String[0])));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        // Every battery at or below 50% is published; cards count from these rows.
        check("all published", 60, rows.size());
        check("no overflow", 0, data.get("rows_overflow"));
        check("lowest first", 0.0, rows.get(0).get("level"));
        double previous = -1;
        for (Map<String, Object> row : rows) {
            Object level = row.get("level");
            if (!(level instanceof Number)) fail("a row has no level: " + row);
            if (((Number) level).doubleValue() < previous) fail("rows are not sorted: " + row);
            previous = ((Number) level).doubleValue();
        }
    }

    private static void signatureIsStableForTheSameRollup() throws Exception {
        String discovery = discovered(battery("sensor.a", "A", "n"));
        String watch = watched(reading("sensor.a", "12.0", "12", "null", 7));
        check("stable signature", Rollup.signature(Rollup.build(discovery, watch)),
            Rollup.signature(Rollup.build(discovery, watch)));
        Map<String, Object> stale = new HashMap<>(Rollup.build(discovery, watch));
        stale.put("stale", true);
        if (Rollup.signature(stale).equals(Rollup.signature(Rollup.build(discovery, watch)))) {
            fail("stale changes the signature");
        }
        String other = watched(reading("sensor.a", "13.0", "13", "null", 7));
        if (Rollup.signature(Rollup.build(discovery, other)).equals(Rollup.signature(Rollup.build(discovery, watch)))) {
            fail("a changed level changes the signature");
        }
    }

    private static void emptyDiscoveryIsNotAllClear() throws Exception {
        check("empty", "empty", Rollup.build(discovered(), null).get("state"));
        check("no rows", 0, ((List<?>) Rollup.build(discovered(), null).get("rows")).size());
        check("connecting", "connecting", Rollup.emptyData("connecting", false).get("state"));
        check("stale", true, Rollup.emptyData("connecting", true).get("stale"));
    }

    private static void publishedDataStaysWithinTheKeyLimit() throws Exception {
        if (Rollup.build(discovered(battery("sensor.a", "A", "n")), null).size() > 16) {
            fail("card data has more than 16 keys");
        }
        if (Rollup.emptyData("connecting", true).size() > 16) fail("empty data has more than 16 keys");
    }

    private static void templateEventsAreRead() {
        String json = "{\"rows\":[]}";
        Map<String, Object> asText = new HashMap<>();
        asText.put("result", json);
        asText.put("listeners", new HashMap<>());
        check("text result", json, TemplateEvents.result(asText));

        Map<String, Object> parsed = new HashMap<>();
        parsed.put("rows", Arrays.asList());
        Map<String, Object> asObject = new HashMap<>();
        asObject.put("result", parsed);
        check("object result", 0,
            new org.json.JSONObject(TemplateEvents.result(asObject)).getJSONArray("rows").length());

        Map<String, Object> error = new HashMap<>();
        error.put("error", "UndefinedError: x");
        error.put("level", "ERROR");
        check("error", "UndefinedError: x", TemplateEvents.error(error));
        check("no result in error", null, TemplateEvents.result(error));
        error.put("level", "WARNING");
        check("warning is not an error", null, TemplateEvents.error(error));
        check("result is not an error", null, TemplateEvents.error(asText));
    }

    private static void watchNamesEveryEntity() {
        String template = Providers.watch(Arrays.asList("sensor.a", "binary_sensor.b"), true);
        if (!template.contains("['sensor.a','binary_sensor.b']")) fail("watch ids: " + template);
        if (!template.contains("{% set st = states[id] %}")) fail("watch lost the existence guard");
        if (template.contains("in states")) fail("`in states` is false for every entity");
        if (!template.contains("battery_low_threshold")) fail("watch drops the device threshold");
        if (!template.contains("last_changed")) fail("watch drops the last change");
        if (!template.contains("st.attributes.restored")) fail("watch drops the restored flag");
        if (!template.contains("to_json")) fail("watch does not emit JSON");
    }

    private static void discoverySkipsMirrorsPhonesAndRechargeables() {
        String strict = Providers.discovery(true, "battery_ignore", true, new ArrayList<>());
        for (String needed : Arrays.asList("device_class == 'battery'", "integration_entities('battery_notes')",
                "integration_entities('mobile_app')", "entry_type') == 'service'", "is_hidden_entity",
                "label_entities('battery_ignore')", "label_devices('battery_ignore')",
                "'battery_charging'", "did in ns.recharge", "rejectattr('1', 'in', ns.numeric)", "did[:8]", "to_json")) {
            if (!strict.contains(needed)) fail("discovery is missing " + needed);
        }
        String relaxed = Providers.discovery(false, "battery_ignore", true, new ArrayList<>());
        if (relaxed.contains("did in ns.recharge")) fail("discovery still filters rechargeables when the setting is off");
        if (!relaxed.contains("integration_entities('mobile_app')")) fail("phones are not left out");
        if (Providers.discovery(true, "", true, new ArrayList<>()).contains("label_entities(")) fail("an empty ignore label still filters");
        // Battery Notes off: its entities are left out entirely and its thresholds are not read.
        String noNotes = Providers.discovery(true, "battery_ignore", false, new ArrayList<>());
        if (!noNotes.contains(" or note ")) fail("Battery Notes entities are not left out when the switch is off");
        if (!noNotes.contains("{% elif false and")) fail("Battery Notes mirrors are still used when the switch is off");
        if (!strict.contains("notes=(notes | count > 0)")) fail("discovery does not report whether Battery Notes is installed");
        if (Providers.watch(Arrays.asList("sensor.a"), false).contains("battery_low_threshold")) {
            fail("thresholds are read with Battery Notes off");
        }
        check("label id", "battery_ignore", Providers.labelId(" Battery_Ignore! "));
        check("label id injection", "xorx", Providers.labelId("x') or ('x"));
    }

    private static void watchIsChunkedAndMerged() throws Exception {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 2000; i++) ids.add("sensor.b" + i);
        List<List<String>> chunks = Providers.chunks(ids.subList(0, 103));
        check("two chunks", 2, chunks.size());
        check("first chunk", Providers.WATCH_CHUNK, chunks.get(0).size());
        check("last chunk", 3, chunks.get(1).size());
        check("chunk cap", Providers.MAX_WATCH_CHUNKS, Providers.chunks(ids).size());
        check("no chunks", 0, Providers.chunks(new ArrayList<>()).size());
        String merged = Providers.merge(Arrays.asList(
            watched(reading("sensor.b0", "5", "5", "null", 1)),
            watched(reading("sensor.b100", "15", "15", "null", 2))));
        Map<String, Object> data = Rollup.build(
            discovered(battery("sensor.b0", "A", "n"), battery("sensor.b100", "B", "n")), merged);
        check("merged rows", 2, ((List<?>) data.get("rows")).size());
        check("merged unknown", 0, data.get("unknown"));
        // The Battery Notes type rides along as a sixth watch field and is published per row.
        String typed = "{\"rows\":[[\"sensor.b0\",5,\"5\",null,1,\"2\u00d7 CR2032\"]]}";
        Map<String, Object> withType = Rollup.build(discovered(battery("sensor.b0", "A", "n")), typed);
        @SuppressWarnings("unchecked")
        Map<String, Object> first = ((List<Map<String, Object>>) withType.get("rows")).get(0);
        check("type", "2\u00d7 CR2032", first.get("type"));
        if (!Providers.watch(Arrays.asList("sensor.a"), true).contains("battery_type_and_quantity")) fail("type is not read");
        if (Providers.watch(Arrays.asList("sensor.a"), false).contains("battery_type_and_quantity")) fail("type is read with Battery Notes off");
        // Last replaced: an eighth field, read only with Battery Notes and the setting both on.
        if (!Providers.watch(Arrays.asList("sensor.a"), true, true).contains("battery_last_replaced")) fail("last replaced is not read");
        if (Providers.watch(Arrays.asList("sensor.a"), true, false).contains("battery_last_replaced")) fail("last replaced is read with the setting off");
        if (Providers.watch(Arrays.asList("sensor.a"), false, true).contains("battery_last_replaced")) fail("last replaced is read with Battery Notes off");
        String replaced = "{\"rows\":[[\"sensor.b0\",5,\"5\",null,1,null,false,1766776140175],[\"sensor.b1\",6,\"6\",null,1,null,false,0]]}";
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> replacedRows = (List<Map<String, Object>>) Rollup.build(
            discovered(battery("sensor.b0", "A", "n"), battery("sensor.b1", "B", "n")), replaced).get("rows");
        check("replaced published", 1766776140175L, replacedRows.get(0).get("replaced_ms"));
        check("unknown replaced is left out", null, replacedRows.get(1).get("replaced_ms"));
    }

    @SuppressWarnings("unchecked")
    private static void rowsStopShortOfTheCardDataLimit() throws Exception {
        List<String> names = new ArrayList<>();
        List<String> watch = new ArrayList<>();
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 120; i++) longName.append('x');
        for (int i = 0; i < 400; i++) {
            names.add(battery("sensor.battery_with_a_long_entity_id_" + i, longName + "" + i, "n"));
            watch.add(reading("sensor.battery_with_a_long_entity_id_" + i, "5", "5", "null", i));
        }
        Map<String, Object> data = Rollup.build(discovered(names.toArray(new String[0])),
            watched(watch.toArray(new String[0])));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        int bytes = new org.json.JSONObject(data).toString().getBytes("UTF-8").length;
        if (bytes > 60 * 1024) fail("card data is " + bytes + " bytes, over the 64 KB limit");
        if (rows.size() >= 400) fail("rows were not capped by size");
        check("the rest is counted", 400 - rows.size(), data.get("rows_overflow"));
    }

    @SuppressWarnings("unchecked")
    private static void theCardsSettingsNarrowWhatIsPublished() throws Exception {
        String discovery = discovered(battery("sensor.a", "A", "n"), battery("sensor.b", "B", "n"),
            battery("sensor.c", "C", "n"));
        String watch = watched(reading("sensor.a", "15", "15", "null", 1),
            reading("sensor.b", "40", "40", "null", 2), reading("sensor.c", "40", "40", "45.0", 3));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) Rollup.build(discovery, watch, 0, 20).get("rows");
        check("above every card's Low is left out", 0, count(rows, "B"));
        check("a higher Battery Notes threshold still keeps it", 1, count(rows, "C"));
        check("low is kept", 1, count(rows, "A"));

        Map<String, Object> low30 = new HashMap<>();
        low30.put("low", 30);
        low30.put("critical", 10);
        Map<String, Object> critical35 = new HashMap<>();
        critical35.put("low", 20);
        critical35.put("critical", 35.0);
        Map<String, Object> cards = new HashMap<>();
        cards.put("battery", Arrays.asList(low30, critical35));
        check("highest Low or Critical", 35.0, CardSettings.maxLow(java.util.Collections.singletonMap("cards", cards), "battery"));
        cards.put("battery", Arrays.asList());
        check("no card keeps the maximum", Rollup.MAX_SELECTABLE_LOW,
            CardSettings.maxLow(java.util.Collections.singletonMap("cards", cards), "battery"));
        check("unreadable keeps the maximum", Rollup.MAX_SELECTABLE_LOW, CardSettings.maxLow(null, "battery"));
        cards.put("battery", Arrays.asList(new HashMap<>()));
        check("defaults count", 20.0, CardSettings.maxLow(java.util.Collections.singletonMap("cards", cards), "battery"));
    }

    private static int count(List<Map<String, Object>> rows, String name) {
        int found = 0;
        for (Map<String, Object> row : rows) if (name.equals(row.get("name"))) found++;
        return found;
    }

    private static void check(String name, Object expected, Object actual) {
        boolean same = expected == null ? actual == null
            : expected instanceof Number && actual instanceof Number
                ? ((Number) expected).doubleValue() == ((Number) actual).doubleValue()
                : expected.equals(actual);
        if (!same) fail(name + ": expected <" + expected + "> but was <" + actual + ">");
    }

    private static void fail(String message) {
        failures++;
        System.err.println("FAIL " + message);
    }
}
