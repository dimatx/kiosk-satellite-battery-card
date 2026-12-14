// SPDX-License-Identifier: MIT
package dimatx.ksbattery;

import java.util.List;

/**
 * Home Assistant template (Jinja) builders.
 *
 * <p>Discovery is one short-lived template that finds every battery reading in Home Assistant by
 * its {@code battery} device class and renders a compact list of
 * {@code [entity_id, name, kind, device]}: {@code n} for a numeric level sensor, {@code b} for a
 * binary low sensor, and the first characters of the device ID, enough to tell a home's devices
 * apart while keeping a large home's render small. Battery Notes adds a
 * {@code battery_low_threshold} attribute to its own mirror sensor ({@code <device>_battery_plus})
 * on the same device as the original reading; the mirror carries the threshold for the card, so
 * the original reading on that device is skipped instead of appearing twice. See
 * {@link #discovery} for what else is left out.
 *
 * <p>The watch template names the discovered entities explicitly and renders one row per entity
 * that still exists: {@code [entity_id, level_or_null, state, low_threshold_or_null, since_ms,
 * type_or_null, restored, replaced_ms]}: {@code replaced_ms} is when Battery Notes says the battery
 * was last replaced, 0 when unknown or not asked for.
 * Naming them keeps the listener list exact, so Home Assistant renders again only when one of
 * these readings changes. An entity removed between discovery and a render simply drops out; the
 * plugin treats a discovered entity that is missing from a render as unknown.
 *
 * <p>Thresholds are left to the card templates: the same data is shown by cards with different
 * Low and Critical settings.
 */
final class Providers {
    private Providers() {}

    /** Friendly-name suffixes integrations and Battery Notes append, matched case-insensitively. */
    private static final String[] NAME_SUFFIXES = {
        " battery+", " battery level", " battery status", " battery state", " battery charge", " battery low", " battery"
    };

    /** The suffix strip, one sequential assignment per suffix (Jinja scopes a loop's variables). */
    private static String stripName() {
        StringBuilder out = new StringBuilder();
        for (String suffix : NAME_SUFFIXES) {
            out.append("{% if name | lower is match('.*").append(suffix.replace("+", "\\+"))
                .append("$') %}{% set name = name[:(name | length) - ").append(suffix.length())
                .append("] %}{% endif %}");
        }
        return out.toString();
    }

    /** Keeps only the label characters Home Assistant allows in a label ID. */
    static String labelId(String label) {
        if (label == null) return "";
        return label.trim().toLowerCase(java.util.Locale.US).replaceAll("[^a-z0-9_]", "");
    }

    /**
     * Discovery: every battery that belongs to a physical device, in one render.
     *
     * <p>Left out: entities without a device and entities of service devices (template sensors,
     * composite trackers and summaries such as Entity Availability's "any low battery"), hidden
     * entities, phones (the companion app), Battery Notes' own low binaries (or, with {@code useNotes}
 * off, every Battery Notes entity, so nothing is counted twice), and anything carrying
     * the ignore label on the entity or its device, and every battery of a device the Energy
     * dashboard stores energy in ({@code homeBatteries}: what its battery sources name; such a
     * battery runs down on purpose). With {@code skipRechargeable}, a device Battery
     * Notes marks as rechargeable, or one with a charging entity (tablets, cars, vacuums), is left
     * out too.
     */
    static String discovery(boolean skipRechargeable, String ignoreLabel, boolean useNotes,
            List<String> homeBatteries) {
        String label = labelId(ignoreLabel);
        StringBuilder home = new StringBuilder("[");
        for (String name : homeBatteries) {
            if (!name.matches("[a-z0-9_]+\\.[a-z0-9_]+")) continue;
            if (home.length() > 1) home.append(',');
            home.append('\'').append(name).append('\'');
        }
        home.append(']');
        return "{% set ns = namespace(rows=[], mirrors=[], recharge=[], found=[], numeric=[]) %}"
            + "{% set all = (states.sensor | list) + (states.binary_sensor | list) %}"
            + "{% set mobiles = integration_entities('mobile_app') %}"
            + "{% set notes = integration_entities('battery_notes') %}"
            + "{% set ignored = " + (label.isEmpty() ? "[]" : "label_entities('" + label + "')") + " %}"
            + "{% set home = " + home + " | map('device_id') | select | list %}"
            + "{% set ignored_devices = " + (label.isEmpty() ? "[]" : "label_devices('" + label + "')") + " %}"
            // First pass: devices whose Battery Notes mirror carries the reading, and rechargeables.
            + "{% for s in all if s.attributes.device_class in ['battery', 'battery_charging'] %}"
            + "{% set did = device_id(s.entity_id) %}"
            + "{% if did %}"
            + "{% if s.attributes.device_class == 'battery_charging' %}{% set ns.recharge = ns.recharge + [did] %}"
            + "{% elif " + useNotes + " and s.entity_id in notes and s.entity_id.startswith('sensor.') %}"
            + "{% set ns.mirrors = ns.mirrors + [did] %}"
            + "{% if (s.attributes.battery_type or '') | lower == 'rechargeable' %}{% set ns.recharge = ns.recharge + [did] %}{% endif %}"
            + "{% endif %}"
            + "{% endif %}"
            + "{% endfor %}"
            // Second pass: the real batteries, and the devices that report a percentage.
            + "{% for s in all if s.attributes.device_class == 'battery' %}"
            + "{% set id = s.entity_id %}"
            + "{% set did = device_id(id) %}"
            + "{% set note = id in notes %}"
            + "{% set skip = not did or device_attr(did, 'entry_type') == 'service'"
            + " or is_hidden_entity(id) or id in mobiles or id in ignored or did in ignored_devices or did in home"
            + (useNotes ? " or (note and id.startswith('binary_sensor.'))" : " or note")
            + " or (did in ns.mirrors and not note)"
            + (skipRechargeable
                ? " or did in ns.recharge or device_entities(did) | select('match', '.*_(charging|charger)$') | list | count > 0"
                : "")
            + " %}"
            + "{% if not skip %}"
            + "{% set ns.found = ns.found + [[id, did, s.name or '']] %}"
            + "{% if id.startswith('sensor.') %}{% set ns.numeric = ns.numeric + [did] %}{% endif %}"
            + "{% endif %}"
            + "{% endfor %}"
            // Third pass: a binary low sensor only where the device has no percentage; named after
            // the device when it is the device's only battery.
            + "{% set kept = ns.found | rejectattr('0', 'match', 'binary_sensor[.]') | list"
            + " + (ns.found | selectattr('0', 'match', 'binary_sensor[.]') | rejectattr('1', 'in', ns.numeric) | list) %}"
            + "{% for f in kept %}"
            + "{% set id = f[0] %}{% set did = f[1] %}"
            + "{% set device = device_attr(did, 'name_by_user') or device_attr(did, 'name') or '' %}"
            + "{% if device != '' and kept | selectattr('1', 'eq', did) | list | count == 1 %}"
            + "{% set name = device %}"
            + "{% else %}"
            + "{% set name = f[2] %}"
            + stripName()
            + "{% if device != '' and (name | lower).startswith(device | lower ~ ' ') and name | length > device | length + 1 %}"
            + "{% set name = device ~ ' \\u00b7 ' ~ name[(device | length) + 1:] %}{% endif %}"
            + "{% if name == '' %}{% set name = device or id %}{% endif %}"
            + "{% endif %}"
            + "{% set ns.rows = ns.rows + [[id, name, 'b' if id.startswith('binary_sensor.') else 'n', did[:8]]] %}"
            + "{% endfor %}"
            + "{{ dict(rows=ns.rows, notes=(notes | count > 0)) | to_json }}";
    }

    /**
     * Watch: the discovered entities, each with its level, raw state, Battery Notes low threshold
     * and the epoch milliseconds of its last change.
     */
    /** Batteries per watch subscription: keeps each event well under the host's 30 KB limit. */
    static final int WATCH_CHUNK = 100;

    /**
     * Watch subscriptions a plugin may hold: KS allows 16, discovery and the two registry
     * watches take three.
     */
    static final int MAX_WATCH_CHUNKS = 13;

    /** The discovered IDs split into watch chunks, at most {@link #MAX_WATCH_CHUNKS}. */
    static java.util.List<java.util.List<String>> chunks(List<String> ids) {
        java.util.List<java.util.List<String>> out = new java.util.ArrayList<>();
        for (int i = 0; i < ids.size() && out.size() < MAX_WATCH_CHUNKS; i += WATCH_CHUNK) {
            out.add(new java.util.ArrayList<>(ids.subList(i, Math.min(ids.size(), i + WATCH_CHUNK))));
        }
        return out;
    }

    /** One watch result made of every chunk's rows. */
    static String merge(java.util.Collection<String> results) {
        org.json.JSONArray rows = new org.json.JSONArray();
        for (String result : results) {
            try {
                org.json.JSONArray part = new org.json.JSONObject(result).optJSONArray("rows");
                if (part == null) continue;
                for (int i = 0; i < part.length(); i++) rows.put(part.get(i));
            } catch (org.json.JSONException ignored) {
                // A malformed chunk leaves its batteries unknown instead of failing the whole card.
            }
        }
        return "{\"rows\":" + rows + "}";
    }

    static String watch(List<String> ids, boolean useNotes) {
        return watch(ids, useNotes, false);
    }

    static String watch(List<String> ids, boolean useNotes, boolean replaced) {
        StringBuilder list = new StringBuilder("[");
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) list.append(',');
            list.append('\'').append(ids.get(i).replace("'", "")).append('\'');
        }
        list.append(']');
        return "{% set ns = namespace(rows=[]) %}"
            + "{% for id in " + list + " %}"
            + "{% set st = states[id] %}"
            + "{% if st %}"
            + "{% set level = st.state | float(none) %}"
            + (useNotes ? "{% set low = state_attr(id,'battery_low_threshold') %}"
                + "{% set kind = state_attr(id,'battery_type_and_quantity') %}"
                : "{% set low = none %}{% set kind = none %}")
            + "{% set ns.rows = ns.rows + [[id, level, st.state, (low | float(none)),"
            + " ((as_timestamp(st.last_changed, 0) * 1000) | int), kind,"
            + " (st.attributes.restored | default(false)) == true,"
            + (useNotes && replaced
                ? " ((as_timestamp(state_attr(id,'battery_last_replaced'), 0) * 1000) | int)]] %}"
                : " 0]] %}")
            + "{% endif %}"
            + "{% endfor %}"
            + "{{ dict(rows=ns.rows) | to_json }}";
    }

    /**
     * What the Energy dashboard's battery sources name (an {@code energy/get_prefs} result): every
     * {@code stat_*} and {@code entity_*} value, at any depth, the way Spook finds home batteries.
     */
    static List<String> homeBatteryNames(Object prefs) {
        List<String> names = new java.util.ArrayList<>();
        if (!(prefs instanceof java.util.Map)) return names;
        Object sources = ((java.util.Map<?, ?>) prefs).get("energy_sources");
        if (!(sources instanceof List)) return names;
        for (Object source : (List<?>) sources) {
            if (source instanceof java.util.Map && "battery".equals(((java.util.Map<?, ?>) source).get("type"))) {
                collectNames(source, names);
            }
        }
        return names;
    }

    private static void collectNames(Object value, List<String> names) {
        if (value instanceof List) {
            for (Object item : (List<?>) value) collectNames(item, names);
        } else if (value instanceof java.util.Map) {
            for (java.util.Map.Entry<?, ?> entry : ((java.util.Map<?, ?>) value).entrySet()) {
                String key = String.valueOf(entry.getKey());
                if ((key.startsWith("stat_") || key.startsWith("entity_")) && entry.getValue() instanceof String) {
                    if (!names.contains(entry.getValue())) names.add((String) entry.getValue());
                } else {
                    collectNames(entry.getValue(), names);
                }
            }
        }
    }
}
