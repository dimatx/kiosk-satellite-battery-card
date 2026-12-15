# SDK gaps

Gaps in the Kiosk Satellite plugin SDK found while building this plugin. The [Uptime card's
gaps](https://github.com/dimatx/kiosk-satellite-uptime-card/blob/main/docs/sdk-gaps.md) are
numbered 1–10 there, with their status, and are not repeated here. Since SDK `41ae572` only 1
(no entity discovery in template cards), 7 (overflow drops the newest render) and 10 (more-info has
no history) still affect this card; it reads its cards' settings (2) to publish less. Numbers here continue that list.

Last checked on 2026-12-14 against SDK `41ae572` and Kiosk Satellite 2026.12.19: each gap says
whether it is still open.

Gap 11 decided the plugin's subscription design. The Home Assistant behaviors the card works
around are listed separately below: they are not Kiosk Satellite SDK gaps and should not be filed
there.

## 11. Per-entity subscriptions stop at 16 entities (2026-12-13)

**Status:** Open. The new Follow a template section documents the `render_template` alternative this plugin uses.

**Documentation gap; shapes the design.** `getHostApi` describes `ha.entity.*` subscriptions as
`maxEntities: 16`. A card whose membership is a whole device class is well past that: this Home
Assistant has 148 batteries after the card's own filtering. The plugin therefore cannot use the
cheapest-looking API the docs point at ("to follow entity states, `host.read` and `ha.entity.*`
already do that with less traffic") and instead watches one `render_template` over a list it
discovered first. Say in the guide which size of entity set each option is for, and what
`maxEntities` does when it is exceeded.

## 12. Plugin settings cannot depend on runtime state (2026-12-14)

**Status:** Open.

**Feature request.** `visibleWhen` reads only other settings. **Use Battery Notes integration**
should be disabled, or say "not installed", when Home Assistant has no Battery Notes, but a plugin
cannot mark a setting from what it finds at runtime. The plugin says it in its description ("Has no
effect unless Battery Notes is installed") and in its status line. A condition on a value the plugin
publishes, or a way to disable a setting with a reason, would fix it.

## 13. Unit tests can pass where the device build fails (2026-12-14)

**Status:** Open.

**Tooling gap.** Android's `org.json` throws the checked `JSONException`; the Maven `org.json` that
plain-JVM tests use does not. Code calling `new JSONObject().put(...)` without a `try` passed all of
this card's tests and failed only `tools/build.py`. A test classpath that matches the device (or
compiling tests against `android.jar` in `tools/test.py`) would catch it before a release.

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
