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

Gap 11 decided the plugin's subscription design. The Home Assistant behaviors the card works
around are listed separately below: they are not Kiosk Satellite SDK gaps and should not be filed
there.

## 11. Per-entity subscriptions stop at 16 entities (2026-12-13)

**Documentation gap; shapes the design.** `getHostApi` describes `ha.entity.*` subscriptions as
`maxEntities: 16`. A card whose membership is a whole device class is well past that: this Home
Assistant has 148 batteries after the card's own filtering. The plugin therefore cannot use the
cheapest-looking API the docs point at ("to follow entity states, `host.read` and `ha.entity.*`
already do that with less traffic") and instead watches one `render_template` over a list it
discovered first. Say in the guide which size of entity set each option is for, and what
`maxEntities` does when it is exceeded.

## Home Assistant behaviors this card works around (not SDK gaps)

- **A template re-renders for every entity it read.** Enumerating a device class reads every
  battery (and Home Assistant listens to the whole domain), so the enumerating template cannot also
  be the long-lived watch. The plugin runs discovery as a short-lived subscription, takes its first
  render, ends it, and watches a second template that names only the discovered entities.
- **Checking that an entity exists.** `'sensor.x' in states` is not a supported test in Home
  Assistant templates; use `states['sensor.x']` (None when missing) or `has_value('sensor.x')`.
- **Registry changes arrive one event per entity or device**, with nothing marking the end of a
  batch, so the plugin waits ten seconds after the first `entity_registry_updated` or
  `device_registry_updated` of a burst before discovering again.
- **Not every `battery` entity is a battery to replace.** Summary sensors (for example Entity
  Availability's "any low battery"), template sensors and composite trackers also use the battery
  device class. The card only counts entities of a physical device: no device, or a service
  device, is left out. Rechargeable devices are recognized by Battery Notes' battery type or by a
  charging entity on the same device; anything else can be hidden with the ignore label.
