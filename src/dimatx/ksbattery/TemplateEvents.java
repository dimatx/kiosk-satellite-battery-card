// SPDX-License-Identifier: MIT
package dimatx.ksbattery;

import java.util.Map;
import org.json.JSONObject;

/** Reads Home Assistant {@code render_template} subscription events as Kiosk Satellite forwards them. */
final class TemplateEvents {
    private TemplateEvents() {}

    /**
     * The rendered template, {@code event.result}, as JSON text. Home Assistant sends it as text,
     * or as an object when its own result parsing succeeds; both are accepted.
     */
    static String result(Object event) {
        if (!(event instanceof Map)) return null;
        Object result = ((Map<?, ?>) event).get("result");
        if (result instanceof Map) return new JSONObject((Map<?, ?>) result).toString();
        if (result instanceof String) {
            String text = ((String) result).trim();
            return text.startsWith("{") ? text : null;
        }
        return null;
    }

    /**
     * The template's error, or null. With {@code report_errors}, Home Assistant sends a failing
     * template as {@code {error, level}}; warnings are not errors.
     */
    static String error(Object event) {
        if (!(event instanceof Map)) return null;
        Map<?, ?> map = (Map<?, ?>) event;
        if (map.containsKey("result") || !map.containsKey("error")) return null;
        Object level = map.get("level");
        if (level != null && !"ERROR".equalsIgnoreCase(String.valueOf(level))) return null;
        return String.valueOf(map.get("error"));
    }
}
