# SDK gaps

Gaps in the Kiosk Satellite plugin SDK found while building this plugin. The [Uptime card's
gaps](https://github.com/dimatx/kiosk-satellite-uptime-card/blob/main/docs/sdk-gaps.md) are
numbered 1–10 there and are not repeated here; this card was built on the same architecture, so it
hits 1 (no entity discovery in template cards), 4 (the `render_template` event shape is
undocumented), 5 (card-data limits are unclear), 7 (overflow drops the newest render), 8 (pausing
on `shown` shows stale data on wake), 9 (the build ignores source encoding) and 10 (more-info has
no history). Numbers here continue that list.

Last checked on 2026-12-13 against SDK `1985825` and Kiosk Satellite 2026.12.15: all gaps below
are open.

Most impact first: 11 decided the plugin's whole subscription design, and 12 cost the most
debugging time.

## 11. Per-entity subscriptions stop at 16 entities (2026-12-13)

**Documentation gap; shapes the design.** `getHostApi` describes `ha.entity.*` subscriptions as
`maxEntities: 16`. A card whose membership is a whole device class is well past that: this Home
Assistant has 148 batteries after the card's own filtering. The plugin therefore cannot use the
cheapest-looking API the docs point at ("to follow entity states, `host.read` and `ha.entity.*`
already do that with less traffic") and instead watches one `render_template` over a list it
discovered first. Say in the guide which size of entity set each option is for, and what
`maxEntities` does when it is exceeded.

## 12. A template re-renders for every entity it read, not every entity it shows (2026-12-13)

**Behavior gap.** `event.listeners` names every entity a template touched, and any of them
re-renders it. Enumerating a device class means touching every battery in the house, so an
enumerating template cannot also be the long-lived watch: it would re-render on unrelated entities
and send a full row list each time. This plugin runs discovery as a short-lived subscription,
ends it as soon as the entity IDs are known, and watches a template that reads only those
entities. A way to subscribe to a subset of what a template read, or a documented two-step
pattern, would keep one subscription doing both.

Related: the listener set is what counts toward the 30 KB event limit (Uptime gap 4), so a
template over a large integration can fail to subscribe at all.

## 13. `entity_id in states` is false for every entity (2026-12-13)

**Behavior gap; silent.** The documented way to ask whether an entity exists is not documented,
and the obvious one is wrong: `States.__contains__` iterates `State` objects, so `'sensor.x' in
states` is false even when the sensor exists. `states['sensor.x']` correctly returns `None` for a
missing entity, but reading any attribute off that `None` raises, and the error text does not
mention containment. A template that guards with `in states` silently drops every row. Either
support string containment or document `states[id] is not none` as the existence check.

## 14. Registry changes arrive one event at a time, with no end of burst (2026-12-13)

**Feature request.** Adding a device in Home Assistant emits an `entity_registry_updated` event per
entity and a `device_registry_updated` per device, with nothing marking the batch finished. A
plugin that rediscovers on registry changes has to guess, and this one waits ten seconds after the
first event of a burst. A debounced subscription, a batch-complete event, or a documented
"relist after this" signal would let plugins react promptly without guessing. Battery Notes
installing a device, or a Zigbee interview finishing, is exactly this case.
