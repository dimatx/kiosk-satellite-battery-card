// SPDX-License-Identifier: MIT
package dimatx.ksbattery;

import java.util.List;

/**
 * Home Assistant template (Jinja) builders.
 *
 * <p>Discovery is one short-lived template that finds every battery reading in Home Assistant by
 * its {@code battery} device class and renders a compact list of {@code [entity_id, name, kind]}:
 * {@code n} for a numeric level sensor, {@code b} for a binary low sensor. Battery Notes adds a
 * {@code battery_low_threshold} attribute to its own mirror sensor ({@code <device>_battery_plus})
 * on the same device as the original reading; the mirror carries the threshold for the card, so
 * the original reading on that device is skipped instead of appearing twice. The mirror's low
 * binary is skipped too, and rechargeables and phones can be left out.
 *
 * <p>The watch template names the discovered entities explicitly and renders one row per entity
 * that still exists: {@code [entity_id, level_or_null, state, low_threshold_or_null, since_ms]}.
 * Naming them keeps the listener list exact, so Home Assistant renders again only when one of
 * these readings changes. An entity removed between discovery and a render simply drops out; the
 * plugin treats a discovered entity that is missing from a render as unknown.
 *
 * <p>Thresholds are left to the card templates: the same data is shown by cards with different
 * Low and Critical settings.
 */
final class Providers {
    private Providers() {}

    /** Friendly-name suffixes Battery Notes and integrations append; longest first. */
    private static final String[] NAME_SUFFIXES = {
        " Battery+", " Battery level", " Battery status", " Battery type", " Battery low", " Battery"
    };

    /** The suffix strip, one sequential assignment per suffix (Jinja scopes a loop's variables). */
    private static String stripName() {
        StringBuilder out = new StringBuilder();
        for (String suffix : NAME_SUFFIXES) {
            out.append("{% if name.endswith('").append(suffix).append("') %}")
                .append("{% set name = name.removesuffix('").append(suffix).append("') %}")
                .append("{% endif %}");
        }
        return out.toString();
    }

    /**
     * Discovery: every numeric battery sensor and binary battery sensor, in one render.
     *
     * @param skipRechargeable whether readings Battery Notes marks as rechargeable are left out
     */
    static String discovery(boolean skipRechargeable) {
        String skip = skipRechargeable
            ? "(state_attr(id,'battery_type') or '') | lower == 'rechargeable'"
            : "false";
        return "{% set ns = namespace(rows=[], mirrors=[]) %}"
            + "{% set all = (states.sensor | list) + (states.binary_sensor | list) %}"
            + "{% set mobiles = integration_entities('mobile_app') %}"
            // First pass: the devices whose Battery Notes mirror already carries the reading.
            + "{% for s in all if s.attributes.device_class == 'battery' %}"
            + "{% set did = device_id(s.entity_id) %}"
            + "{% if did and state_attr(s.entity_id,'battery_low_threshold') is not none %}"
            + "{% set ns.mirrors = ns.mirrors + [did] %}"
            + "{% endif %}"
            + "{% endfor %}"
            // Second pass: one row per reading that is not a duplicate, phone or rechargeable.
            + "{% for s in all %}"
            + "{% set id = s.entity_id %}"
            + "{% if s.attributes.device_class == 'battery' %}"
            + "{% set did = device_id(id) %}"
            + "{% set mirror = state_attr(id,'battery_low_threshold') is not none %}"
            + "{% set skip = (did and did in ns.mirrors and not mirror)"
            + " or id in mobiles or id.endswith('_battery_plus_low') or " + skip + " %}"
            + "{% if not skip %}"
            + "{% set name = state_attr(id,'friendly_name') or '' %}"
            + stripName()
            + "{% if name == '' %}{% set name = (device_attr(did,'name') if did else '') or id %}{% endif %}"
            + "{% set ns.rows = ns.rows + [[id, name, 'b' if id.startswith('binary_sensor.') else 'n']] %}"
            + "{% endif %}"
            + "{% endif %}"
            + "{% endfor %}"
            + "{{ dict(rows=ns.rows) | to_json }}";
    }

    /**
     * Watch: the discovered entities, each with its level, raw state, Battery Notes low threshold
     * and the epoch milliseconds of its last change.
     */
    static String watch(List<String> ids) {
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
            + "{% set low = state_attr(id,'battery_low_threshold') %}"
            + "{% set ns.rows = ns.rows + [[id, level, st.state, (low | float(none)),"
            + " ((as_timestamp(st.last_changed, 0) * 1000) | int)]] %}"
            + "{% endif %}"
            + "{% endfor %}"
            + "{{ dict(rows=ns.rows) | to_json }}";
    }
}
