// SPDX-License-Identifier: MIT
package dimatx.ksbattery;

import java.util.List;
import java.util.Map;

/** Reads a {@code getCardSettings} result. */
final class CardSettings {
    private CardSettings() {}

    /**
     * The highest Low or Critical of the placed cards with {@code cardKey}, as a template reads
     * them (a setting a card has not stored reads as its default). With no such card the selectable
     * maximum, so a card added later finds its batteries already published.
     */
    static double maxLow(Object data, String cardKey) {
        if (!(data instanceof Map)) return Rollup.MAX_SELECTABLE_LOW;
        Object cards = ((Map<?, ?>) data).get("cards");
        if (!(cards instanceof Map)) return Rollup.MAX_SELECTABLE_LOW;
        Object list = ((Map<?, ?>) cards).get(cardKey);
        if (!(list instanceof List) || ((List<?>) list).isEmpty()) return Rollup.MAX_SELECTABLE_LOW;
        double max = 0;
        for (Object card : (List<?>) list) {
            if (!(card instanceof Map)) return Rollup.MAX_SELECTABLE_LOW;
            max = Math.max(max, number(((Map<?, ?>) card).get("low"), 20));
            max = Math.max(max, number(((Map<?, ?>) card).get("critical"), 10));
        }
        return Math.min(Rollup.MAX_SELECTABLE_LOW, max);
    }

    private static double number(Object value, double fallback) {
        if (value instanceof Number) return ((Number) value).doubleValue();
        try {
            return value == null ? fallback : Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
