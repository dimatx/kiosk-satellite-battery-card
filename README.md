# Battery card for Kiosk Satellite

<p align="center">
  <img src="docs/battery-readme-hero.png" width="800" alt="Battery cards in horizontal and vertical sizes: all batteries OK in green, one critical battery in red, and three low batteries in amber.">
</p>

A read-only card for **Kiosk Satellite 2026.12.10 or newer**. See which batteries need attention without opening another dashboard. The card finds every battery Home Assistant knows about on its own: there is no entity list to maintain.

## Install and set up

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=dimatx/kiosk-satellite-battery-card)

1. Install using the button above, or paste `https://github.com/dimatx/kiosk-satellite-battery-card` into **Settings → Plugin Manager → Add plugin**, choose **Preview**, then **Trust and install**. Enable **Battery card** on each kiosk that will show the card.
2. In the native dashboard editor, choose **Add card → Battery**. Optionally set a title, and adjust the card under **Size**. The card finds your batteries on its own; there is nothing else to set up.

## What the card shows

The card looks like the native tiles beside it: a battery icon in a tinted disc, the card's name, and a short status underneath.

| Batteries | Icon | Status |
| --- | --- | --- |
| Every battery is fine | Green | `All batteries OK`, plus the number found on wide cards. |
| Any battery is at or below **Critical** | Red | The affected batteries' names on wide cards, otherwise `1 critical · 2 low`. Critical wins over every other state. |
| Any battery is at or below **Low** | Amber | Their names, or `2 low`. With the [Battery Notes](https://github.com/andrew-codechimp/HA-Battery-Notes) integration, a battery's own threshold can raise **Low** for it. |
| Any battery stopped reporting, or reports no level | Amber | `1 unknown`. Turn this count off in the card settings. |
| No batteries were found | Amber | `No batteries found`. Never shown as all-clear. |
| Home Assistant is unreachable | Gray | `Home Assistant unreachable`. |

The card colors only the icon by default, as the native tiles do. Two card settings choose how much of the card is colored, as on the Uptime and Door cards: **All batteries OK** (**Green icon only**, the default, or **Entire card green**) and **Low / critical / unknown** (**Colored icon only**, the default, or **Entire card colored**).

Tap the card for the details: a header such as `1 critical · 3 low · 2 unknown · 118 OK`, then batteries grouped as **Critical**, **Low** and **Unknown**, each with its level or state and how long it has been that way. Tap a row for the battery's Home Assistant details. The popup lists up to 50 batteries and counts the rest.

## Thresholds

**Low** defaults to 20% and **Critical** to 10%. Both are card settings, adjustable from 5% to 50% in 5% steps, so each card can use its own levels: open the card in the dashboard editor to change them. A battery that reports on its own (`on`/`off`) is only ever **Low**, never **Critical**.

### Battery Notes (optional)

The card needs no other integration. If you use the [Battery Notes](https://github.com/andrew-codechimp/HA-Battery-Notes) integration, the plugin setting **Use Battery Notes integration** (on by default) makes the card use it:

- each battery's own Battery Notes low threshold, when it is higher than the card's **Low** (a battery can count as low sooner, never later; **Critical** stays the card's);
- Battery Notes' battery entity in place of the device's original one, so a device is not counted twice;
- batteries Battery Notes marks as rechargeable are ignored with the other rechargeables;
- the battery type in the popup, such as **1% for 2d · 2× CR2032**.

Turned off, the card ignores Battery Notes entirely and reads each device's own battery sensor. Without Battery Notes installed the setting has no effect; the plugin's status line in Plugin Manager says whether Battery Notes was found.

## Which batteries are found

A battery is an entity with the battery device class, either a percentage sensor or an on/off low-battery sensor, that belongs to a physical device. Left out on their own:

- entities without a device, and entities of service devices: template sensors, composite trackers and summaries such as Entity Availability's "any low battery";
- hidden entities and phones (the Home Assistant companion app);
- duplicates: an on/off low sensor is used only when its device reports no percentage, and with **Use Battery Notes integration** on, Battery Notes' entity replaces the original;
- rechargeable batteries, while **Ignore rechargeable batteries** is on (the default): batteries of devices with a charging sensor, such as tablets, cars and robot vacuums, and batteries Battery Notes marks as rechargeable.

To hide anything else, such as a UPS or a sensor stored away for the winter, give its device or battery entity the Home Assistant label `battery_ignore`. The label name is the plugin's **Ignore label** setting.

A battery on a device with one battery is named after the device; a device with several (a weather station with a capacitor and a backup battery) names each one, such as **WS90 · backup**.

Plugin settings come in two sections, **Batteries** and **Battery Notes**, and apply to every Battery card on the kiosk; each card keeps its own title, thresholds and appearance. New batteries appear within 15 minutes, or ten seconds after a device or entity is added.

## Lightweight by design

- **Two subscriptions, only where they are needed.** One short-lived `render_template` finds the batteries; a second, over the entities it found, lets Home Assistant send a new rollup only when one of them changes. The plugin keeps them only while one of the kiosk's dashboards holds a Battery card, so a kiosk with the plugin on but no card costs Home Assistant nothing. They stay on while the card is out of sight, such as under the screensaver: idle, they cost almost nothing, and the card is current the moment the screen wakes.
- **Large homes are covered.** Batteries are followed in groups of 100, one subscription each, so each update stays well within Kiosk Satellite's event size limit, up to 1,300 batteries.
- **The rollup happens in Home Assistant.** The plugin asks for the batteries it needs, not their history, and never polls.
- **Bursts settle first.** When many batteries change at once, the card waits for a one-second quiet period and shows only the final result.
- **Small, unchanged data is not resent.** Only batteries that are not fine are sent, at most 50 rows, and the card redraws only when what it shows changes. Durations in the popup tick once a minute on the kiosk.

## Layout options

| Size | Shows |
| --- | --- |
| 1–2 columns | The icon only. |
| Up to 6 columns | Icon, name and a one-line status. With 3 or more rows, the tile stacks vertically, centered. |
| 7–12 columns | Icon, name and a status that lists affected batteries, two lines at 2 rows. |

## Privacy

The card uses the kiosk's existing Home Assistant connection, read-only: one `render_template` subscription lets Home Assistant find the batteries, and a second watches the ones it found. The plugin also reads whether the kiosk's dashboards hold a Battery card (the `host.read` permission). It handles no credentials, sends no data to third parties and never changes anything in Home Assistant.

## Building and releasing

For a local developer ZIP, run `python tools/build.py <path-to-this-repository>` from a checkout of the [Kiosk Satellite plugin SDK](https://github.com/jxlarrea/kiosk-satellite-plugins). With `KS_PLUGIN_SDK` set to that checkout, run the tests from this repository:

```sh
python tests/test_package.py
python tests/test_templates.py
python tests/test_rollup.py      # needs a JDK; downloads org.json once
node --test tests/test_appearance.js
```

For repository installs, publish a stable GitHub release tagged `vX.Y.Z`. The **Release** workflow builds the tagged source, runs the tests and attaches the manifest, ZIP and SHA-256 checksum. Do not upload the assets by hand. Gaps found in the plugin SDK while building this card are in [docs/sdk-gaps.md](https://github.com/dimatx/kiosk-satellite-battery-card/blob/main/docs/sdk-gaps.md).

See the [changelog](https://github.com/dimatx/kiosk-satellite-battery-card/blob/main/CHANGELOG.md) for release history. For help or bug reports, use [GitHub Issues](https://github.com/dimatx/kiosk-satellite-battery-card/issues).

## More Kiosk Satellite plugins

- [Uptime card](https://github.com/dimatx/kiosk-satellite-uptime-card): monitor and service status at a glance.
- [Navigation bar](https://github.com/dimatx/kiosk-satellite-navbar): navigation for pages, menus and camera views.
- [Action bar](https://github.com/dimatx/kiosk-satellite-action-bar): controls for lights, shades, locks and more.
- [Leak card](https://github.com/dimatx/ks-leak-card): leak and battery status at a glance.
- [Door card](https://github.com/dimatx/kiosk-satellite-door-card): door and lock status at a glance.

## License

MIT. See [LICENSE](https://github.com/dimatx/kiosk-satellite-battery-card/blob/main/LICENSE).
