// SPDX-License-Identifier: MIT
package dimatx.ksbattery;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;
import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * Finds every battery in Home Assistant and publishes their rollup as {@code data.battery} for the
 * Battery card.
 *
 * <p>Discovery is two steps. A short-lived {@code render_template} subscription lists every battery
 * reading by device class; its first render names the entities, then the subscription ends. A
 * second, long-lived subscription names those entities explicitly and re-renders when one of them
 * changes. Discovery runs at start, every 15 minutes, and ten seconds after Home Assistant reports
 * an entity or device registry change, so a new battery appears without a restart.
 *
 * <p>All state is confined to one worker thread: host callbacks, subscription events and timers
 * only enqueue work on it. Each subscription attempt carries a generation number, so a late answer
 * for a subscription that was already replaced is ignored. A failed subscription is retried with
 * backoff for as long as the plugin runs.
 *
 * <p>Renders are coalesced: a registry reload makes several batteries report at once, so only the
 * latest render after a one-second quiet period is published. When Kiosk Satellite drops events
 * because of such a burst, discovery runs again so Home Assistant sends a fresh, complete render.
 *
 * <p>The subscriptions only run while one of this kiosk's dashboards holds a Battery card: a
 * minute after the last one is removed they end, and they start again when one is added. A kiosk
 * with the plugin on but no card (a fleet-wide plugin) costs Home Assistant nothing. It is not
 * paused merely while the card is out of sight: an idle subscription costs almost nothing, while
 * renewing it on every wake from the screensaver would show stale data just when people look.
 */
public final class BatteryPlugin implements KioskPlugin {
    private static final String DATA_KEY = "battery";
    private static final String DISCOVERY_KEY = "battery-discovery";
    private static final String WATCH_PREFIX = "battery-watch-";
    private static final String ENTITIES_EVENT_KEY = "battery-entities";
    private static final String DEVICES_EVENT_KEY = "battery-devices";
    private static final long REDISCOVERY_MINUTES = 15;
    private static final long REGISTRY_DEBOUNCE_SECONDS = 10;
    private static final long[] RETRY_SECONDS = {5, 15, 30, 60, 120, 300};
    private static final long PAUSE_AFTER_SECONDS = 60;
    /** Renders arriving within this quiet period are coalesced; only the latest is published. */
    private static final long SETTLE_MILLIS = 1000;
    private static final String CARDS_EVENT = "dashboard.cards";
    private static final String SETTINGS_EVENT = "cards.settings";

    private PluginHost host;
    private ScheduledExecutorService worker;
    private volatile boolean stopped;

    private boolean skipRechargeable = true;
    private String ignoreLabel = "battery_ignore";
    private boolean useNotes = true;
    private boolean showReplaced = true;
    private boolean notesFound;
    /** What the Energy dashboard's battery sources name, read before each discovery. */
    private List<String> homeBatteries = new ArrayList<>();
    private String discoveryJson;
    private List<String> ids = new ArrayList<>();
    private boolean discovering;
    private int generation;
    private int failures;
    private boolean retryPending;
    private Map<String, Object> lastData;
    /** The highest Low or Critical of the placed cards; the selectable maximum until they are read. */
    private double cardsMaxLow = Rollup.MAX_SELECTABLE_LOW;
    private String lastSignature;
    /** Whether a card is (or was a moment ago) placed on this kiosk, so the subscriptions run. */
    private boolean wanted = true;
    private boolean registryWatched;
    private int pauseToken;
    /** The latest unprocessed event of each watch chunk, and each chunk's last good result. */
    private final Map<Integer, Object> chunkEvents = new HashMap<>();
    private final Map<Integer, String> chunkResults = new java.util.TreeMap<>();
    private int watchChunks;
    private boolean settleScheduled;
    private boolean resyncScheduled;
    private boolean rediscoverScheduled;

    @Override public void start(PluginHost host, Map<String, Object> settings) {
        this.host = host;
        this.stopped = false;
        worker = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "ks-battery-card");
            thread.setDaemon(true);
            return thread;
        });
        run(() -> {
            applySettings(settings);
            publish(Rollup.emptyData("connecting", false), true);
            followRegistry();
            discover();
            followCards();
        });
        worker.scheduleWithFixedDelay(() -> guarded(this::rediscover),
            REDISCOVERY_MINUTES, REDISCOVERY_MINUTES, TimeUnit.MINUTES);
    }

    @Override public void configure(Map<String, Object> settings) {
        run(() -> {
            if (applySettings(settings)) {
                lastData = null;
                publish(Rollup.emptyData("connecting", false), true);
                failures = 0;
                if (wanted) discover();
            }
        });
    }

    @Override public void execute(String command, Map<String, Object> arguments) {}

    @Override public void onEvent(String event, Map<String, Object> payload) {
        if (payload == null) return;
        if (("ks." + CARDS_EVENT).equals(event)) {
            run(() -> follow(payload.get("placed")));
        } else if (("ks." + SETTINGS_EVENT).equals(event)) {
            readCardSettings();
        } else if (event != null && event.startsWith("ks.ha.subscription.")) {
            String key = event.substring("ks.ha.subscription.".length());
            run(() -> handle(key, payload));
        }
    }

    @Override public void stop() {
        stopped = true;
        if (worker != null) worker.shutdownNow();
    }

    private void handle(String key, Map<String, Object> payload) throws Exception {
        String type = String.valueOf(payload.get("type"));
        if ("event".equals(type)) {
            if (DISCOVERY_KEY.equals(key)) {
                handleDiscovery(payload.get("event"));
            } else if (chunkIndex(key) >= 0) {
                chunkEvents.put(chunkIndex(key), payload.get("event"));
                if (!settleScheduled) {
                    settleScheduled = true;
                    worker.schedule(() -> guarded(() -> {
                        settleScheduled = false;
                        renderChunks();
                    }), SETTLE_MILLIS, TimeUnit.MILLISECONDS);
                }
            } else {
                scheduleRediscover();
            }
            return;
        }
        switch (type) {
            case "disconnected":
                if (lastData != null) {
                    Map<String, Object> stale = new HashMap<>(lastData);
                    stale.put("stale", true);
                    publish(stale, false);
                } else {
                    publish(Rollup.emptyData("connecting", true), false);
                }
                host.status("Battery: Home Assistant disconnected; showing the last received levels", false);
                break;
            case "resubscribed":
                host.log("Battery: resubscribed after a reconnect");
                break;
            case "ended":
                if (chunkIndex(key) >= 0 || (DISCOVERY_KEY.equals(key) && discovering)) {
                    host.log("Battery: Home Assistant ended the subscription; retrying");
                    scheduleRetry();
                }
                break;
            case "overflow":
                host.log("Battery: template events dropped; discovering again for a fresh render");
                resync();
                break;
            case "too_large":
                host.status("Battery: the template result is larger than the host allows; "
                    + "showing the last received levels", true);
                break;
            default:
                break;
        }
    }

    private void handleDiscovery(Object event) throws Exception {
        // A domain-wide template can render again before the unsubscribe lands; only the first
        // render of the current discovery counts.
        if (!discovering) return;
        String error = TemplateEvents.error(event);
        if (error != null) {
            host.status("Battery: discovery template error: " + error, true);
            return;
        }
        String result = TemplateEvents.result(event);
        if (result == null) {
            host.log("Battery: discovery event without a result");
            return;
        }
        List<String> found = new ArrayList<>();
        JSONObject discovered = new JSONObject(result);
        notesFound = discovered.optBoolean("notes", false);
        JSONArray rows = discovered.optJSONArray("rows");
        if (rows != null) {
            for (int i = 0; i < rows.length(); i++) {
                JSONArray row = rows.optJSONArray(i);
                if (row == null || row.length() < 1) continue;
                String id = row.optString(0, "");
                if (!id.isEmpty() && !found.contains(id)) found.add(id);
            }
        }
        discoveryJson = result;
        ids = found;
        discovering = false;
        host.haUnsubscribe(DISCOVERY_KEY);
        if (ids.isEmpty()) {
            unsubscribeWatch();
            publish(Rollup.emptyData("empty", false), true);
            host.status("Battery: no batteries found in Home Assistant", false);
        } else {
            host.log("Battery: " + ids.size() + " batteries found");
            subscribeWatch();
        }
    }

    /** The watch chunk a subscription key names, or -1. */
    private int chunkIndex(String key) {
        if (key == null || !key.startsWith(WATCH_PREFIX)) return -1;
        try {
            int index = Integer.parseInt(key.substring(WATCH_PREFIX.length()));
            return index < watchChunks ? index : -1;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    /**
     * Folds the settled chunk events into the chunks' results, and publishes once every chunk has
     * reported, so a partly subscribed watch never shows the rest of the batteries as unknown.
     */
    private void renderChunks() throws Exception {
        for (Map.Entry<Integer, Object> entry : chunkEvents.entrySet()) {
            String error = TemplateEvents.error(entry.getValue());
            if (error != null) {
                host.status("Battery: template error: " + error, true);
                continue;
            }
            String result = TemplateEvents.result(entry.getValue());
            if (result == null) {
                host.log("Battery: template event without a result");
                continue;
            }
            chunkResults.put(entry.getKey(), result);
        }
        chunkEvents.clear();
        if (watchChunks == 0 || chunkResults.size() < watchChunks) return;
        Map<String, Object> data = Rollup.build(discoveryJson, Providers.merge(chunkResults.values()),
            System.currentTimeMillis(), cardsMaxLow);
        lastData = data;
        publish(data, false);
        host.status(statusLine(data) + notesStatus() + overflowStatus(), false);
    }

    private String overflowStatus() {
        int watched = Math.min(ids.size(), Providers.WATCH_CHUNK * Providers.MAX_WATCH_CHUNKS);
        return watched < ids.size() ? " \u00b7 only the first " + watched + " are followed" : "";
    }

    /** Ends every watch chunk and forgets their results. */
    private void unsubscribeWatch() {
        for (int i = 0; i < Math.max(watchChunks, 1); i++) host.haUnsubscribe(WATCH_PREFIX + i);
        watchChunks = 0;
        chunkEvents.clear();
        chunkResults.clear();
    }

    /** Renews discovery once the burst that overflowed the event queue has passed. */
    private void resync() {
        if (resyncScheduled || !wanted) return;
        resyncScheduled = true;
        worker.schedule(() -> guarded(() -> {
            resyncScheduled = false;
            if (wanted && !retryPending) restart();
        }), 2, TimeUnit.SECONDS);
    }

    private boolean applySettings(Map<String, Object> settings) {
        if (settings == null) return false;
        boolean before = skipRechargeable;
        boolean beforeNotes = useNotes;
        boolean beforeReplaced = showReplaced;
        Object replaced = settings.get("last_replaced");
        if (replaced instanceof Boolean) showReplaced = (Boolean) replaced;
        else if (replaced != null) showReplaced = Boolean.parseBoolean(String.valueOf(replaced));
        String beforeLabel = ignoreLabel;
        Object notes = settings.get("battery_notes");
        if (notes instanceof Boolean) useNotes = (Boolean) notes;
        else if (notes != null) useNotes = Boolean.parseBoolean(String.valueOf(notes));
        Object label = settings.get("ignore_label");
        if (label != null) ignoreLabel = Providers.labelId(String.valueOf(label));
        Object value = settings.get("rechargeables");
        if (value instanceof Boolean) {
            skipRechargeable = (Boolean) value;
        } else if (value != null) {
            skipRechargeable = Boolean.parseBoolean(String.valueOf(value));
        }
        return skipRechargeable != before || useNotes != beforeNotes || showReplaced != beforeReplaced
            || !ignoreLabel.equals(beforeLabel);
    }

    /**
     * Follows how many Battery cards this kiosk's dashboards hold. Hosts that cannot say keep the
     * subscriptions running.
     */
    private void followCards() {
        try {
            host.subscribe(CARDS_EVENT);
            host.executeCommand("getCardState", new HashMap<>(), (ok, data, error) -> {
                if (ok && data instanceof Map) run(() -> follow(((Map<?, ?>) data).get("placed")));
            });
        } catch (Throwable unsupported) {
            host.log("Battery: card visibility is unavailable; staying subscribed");
        }
        // Kiosk Satellite releases after 2026.12.17 say what the cards are set to, so only the
        // batteries some card can show are published. Older ones keep the selectable maximum.
        try {
            host.subscribe(SETTINGS_EVENT);
        } catch (Throwable unsupported) {
            // Older host: no settings event.
        }
        readCardSettings();
    }

    private void readCardSettings() {
        try {
            host.executeCommand("getCardSettings", new HashMap<>(), (ok, data, error) -> run(() -> {
                double maxLow = ok ? CardSettings.maxLow(data, DATA_KEY) : Rollup.MAX_SELECTABLE_LOW;
                if (maxLow == cardsMaxLow) return;
                cardsMaxLow = maxLow;
                host.log("Battery: publishing batteries at or below " + Math.round(maxLow) + "%");
                if (watchChunks > 0 && chunkResults.size() >= watchChunks) renderChunks();
            }));
        } catch (Throwable unsupported) {
            cardsMaxLow = Rollup.MAX_SELECTABLE_LOW;
        }
    }

    private void follow(Object placedValue) {
        if (!(placedValue instanceof Number)) return;
        if (((Number) placedValue).intValue() > 0) {
            pauseToken++;
            if (!wanted) {
                wanted = true;
                failures = 0;
                host.log("Battery: a Battery card was added; resuming");
                followRegistry();
                restart();
            }
        } else if (wanted) {
            final int token = ++pauseToken;
            worker.schedule(() -> guarded(() -> {
                if (token != pauseToken || !wanted) return;
                wanted = false;
                generation++;
                discovering = false;
                registryWatched = false;
                host.haUnsubscribe(DISCOVERY_KEY);
                unsubscribeWatch();
                host.haUnsubscribe(ENTITIES_EVENT_KEY);
                host.haUnsubscribe(DEVICES_EVENT_KEY);
                host.status("Battery: paused while no dashboard on this kiosk has a Battery card", false);
            }), PAUSE_AFTER_SECONDS, TimeUnit.SECONDS);
        }
    }

    private void followRegistry() {
        if (registryWatched || stopped) return;
        registryWatched = true;
        subscribeEvents(ENTITIES_EVENT_KEY, "entity_registry_updated");
        subscribeEvents(DEVICES_EVENT_KEY, "device_registry_updated");
    }

    private void subscribeEvents(String key, String eventType) {
        Map<String, Object> message = new HashMap<>();
        message.put("type", "subscribe_events");
        message.put("event_type", eventType);
        try {
            host.haSubscribe(key, message, (ok, data, error) -> run(() -> {
                if (!ok) host.log("Battery: could not watch " + eventType + ": " + error);
            }));
        } catch (Throwable unsupported) {
            host.log("Battery: " + eventType + " is unavailable; discovery runs every 15 minutes");
        }
    }

    private void discover() {
        if (stopped || !wanted) return;
        discovering = true;
        unsubscribeWatch();
        final int attempt = ++generation;
        // Home batteries (the Energy dashboard's battery sources) run down on purpose. Without the
        // energy integration, or if the read fails, discovery goes on with the last list known.
        Map<String, Object> prefs = new HashMap<>();
        prefs.put("type", "energy/get_prefs");
        try {
            host.haCall(prefs, (ok, data, error) -> run(() -> {
                if (attempt != generation) return;
                if (ok) homeBatteries = Providers.homeBatteryNames(data);
                subscribeDiscovery(attempt);
            }));
        } catch (Throwable unsupported) {
            subscribeDiscovery(attempt);
        }
    }

    private void subscribeDiscovery(int attempt) {
        if (stopped || !wanted || attempt != generation) return;
        String template = Providers.discovery(skipRechargeable, ignoreLabel, useNotes, homeBatteries);
        host.haSubscribe(DISCOVERY_KEY, renderTemplate(template), (ok, data, error) -> run(() -> {
            if (attempt != generation) return;
            if (ok) {
                failures = 0;
                host.log("Battery: discovery subscription accepted");
            } else {
                discovering = false;
                host.status("Battery: could not subscribe to Home Assistant: " + error, true);
                scheduleRetry();
            }
        }));
    }

    private void subscribeWatch() {
        if (stopped || !wanted || ids.isEmpty()) return;
        unsubscribeWatch();
        final int attempt = ++generation;
        java.util.List<java.util.List<String>> chunks = Providers.chunks(ids);
        watchChunks = chunks.size();
        for (int i = 0; i < chunks.size(); i++) {
            String template = Providers.watch(chunks.get(i), useNotes, showReplaced);
            host.haSubscribe(WATCH_PREFIX + i, renderTemplate(template), (ok, data, error) -> run(() -> {
                if (attempt != generation) return;
                if (ok) {
                    failures = 0;
                } else {
                    host.status("Battery: could not follow the battery readings: " + error, true);
                    scheduleRetry();
                }
            }));
        }
        host.log("Battery: following " + ids.size() + " batteries in " + watchChunks + " subscriptions");
    }

    /** Ends the current subscriptions, if any, and starts discovery again with the current settings. */
    private void restart() {
        generation++;
        discovering = false;
        unsubscribeWatch();
        host.haUnsubscribe(DISCOVERY_KEY);
        discover();
    }

    private void rediscover() {
        if (retryPending || !wanted) return;
        restart();
    }

    private void scheduleRediscover() {
        if (stopped || rediscoverScheduled || !wanted) return;
        rediscoverScheduled = true;
        worker.schedule(() -> guarded(() -> {
            rediscoverScheduled = false;
            if (wanted && !retryPending) restart();
        }), REGISTRY_DEBOUNCE_SECONDS, TimeUnit.SECONDS);
    }

    private void scheduleRetry() {
        if (stopped || retryPending) return;
        long delay = RETRY_SECONDS[Math.min(failures, RETRY_SECONDS.length - 1)];
        failures++;
        retryPending = true;
        worker.schedule(() -> guarded(() -> {
            retryPending = false;
            if (wanted) restart();
        }), delay, TimeUnit.SECONDS);
    }

    private static Map<String, Object> renderTemplate(String template) {
        Map<String, Object> message = new HashMap<>();
        message.put("type", "render_template");
        message.put("template", template);
        message.put("report_errors", true);
        return message;
    }

    private void publish(Map<String, Object> data, boolean force) {
        String signature = Rollup.signature(data);
        if (!force && signature.equals(lastSignature)) return;
        try {
            host.publishCardData(DATA_KEY, data);
            lastSignature = signature;
        } catch (IllegalArgumentException | IllegalStateException refused) {
            // Over a card data limit, or too many changes in a second: the cards keep the last data.
            lastSignature = null;
            host.status("Battery: Kiosk Satellite refused the card data (" + refused.getMessage()
                + "); showing the last published batteries", true);
        }
    }

    private String notesStatus() {
        if (!useNotes) return "";
        return notesFound ? " \u00b7 using Battery Notes" : " \u00b7 Battery Notes not found";
    }

    private static String statusLine(Map<String, Object> data) {
        Object total = data.get("total");
        int count = total instanceof Number ? ((Number) total).intValue() : 0;
        if (count == 0) return "Battery: no batteries found in Home Assistant";
        Object unknown = data.get("unknown");
        int unknownCount = unknown instanceof Number ? ((Number) unknown).intValue() : 0;
        return "Battery: " + count + (count == 1 ? " battery" : " batteries")
            + (unknownCount > 0 ? ", " + unknownCount + " silent" : "");
    }

    private interface Work {
        void run() throws Exception;
    }

    private void run(Work work) {
        if (stopped || worker == null) return;
        try {
            worker.execute(() -> guarded(work));
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            // Stopped while the work was being queued.
        }
    }

    private void guarded(Work work) {
        if (stopped || host == null) return;
        try {
            work.run();
        } catch (Throwable error) {
            try {
                host.status("Battery: " + error, true);
            } catch (Throwable ignored) {
                // The host is already gone; nothing left to report to.
            }
        }
    }
}
