# Battery card for Kiosk Satellite

<p align="center">
  <img src="docs/battery-readme-hero.png" width="900" alt="Battery cards in several sizes, all batteries OK in green, low in amber and critical in red, beside the details popup: 1 critical, 2 low, 117 OK, each battery with its level, how long it has been there and its battery type, such as 8% for 2d, 4× AA.">
</p>

A card for **Kiosk Satellite 2026.12.10 or newer** that shows which batteries in your home are low, critical or no longer reporting. It finds every battery Home Assistant knows about on its own, so there is no entity list to keep up to date. It works with any Home Assistant; the [Battery Notes](https://github.com/andrew-codechimp/HA-Battery-Notes) integration is an optional extra.

## Install and set up

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=dimatx/kiosk-satellite-battery-card)

1. Install using the button above, or paste `https://github.com/dimatx/kiosk-satellite-battery-card` into **Settings → Plugin Manager → Add plugin**, choose **Preview**, then **Trust and install**. Enable **Battery card** on each kiosk that will show the card.
2. In the native dashboard editor, choose **Add card → Battery**. That's it: the card finds your batteries.

## What the card shows

The card looks like a native tile: a battery icon in a tinted disc, the card's name and a short status. The icon and its color follow the most serious state.

| State | Color | Status |
| --- | --- | --- |
| Every battery is fine | Green | `All batteries OK` |
| Any battery at or below **Critical** | Red | Their names on wide cards, otherwise `1 critical` |
| Any battery at or below **Low** | Amber | Their names on wide cards, otherwise `3 low` |
| A battery has been silent for a day | Amber | `1 silent` (can be turned off) |
| No batteries found | Amber | `No batteries found`, never shown as all-clear |
| Home Assistant unreachable | Gray | `Home Assistant unreachable` |

Tap the card for the details: the counts, then the batteries grouped as **Critical**, **Low** and **Silent**, each with its level and how long it has been that way. With Battery Notes, each row also shows the battery type. Tap a row to open the battery in Home Assistant.

## Settings

Each card has its own settings, in the dashboard editor:

| Setting | Default | |
| --- | --- | --- |
| **Card title** | Battery | |
| **Low at or below (%)** | 20 | 5–50% |
| **Critical at or below (%)** | 10 | 5–50%. A battery that only reports low or OK is never critical. |
| **All batteries OK** | Green icon only | Or **Entire card green** |
| **Low / critical / silent** | Colored icon only | Or **Entire card colored** |
| **Count silent batteries** | On | Unavailable for a day; see below. |

The plugin settings, in Plugin Manager, apply to every Battery card on the kiosk:

| Section | Setting | Default | |
| --- | --- | --- | --- |
| Batteries | **Ignore rechargeable batteries** | On | Leaves out devices with a charging sensor, such as tablets, cars and robot vacuums. |
| Batteries | **Ignore label** | `battery_ignore` | Leaves out any device or battery entity with this Home Assistant label, such as a UPS or a sensor stored for the winter. |
| Battery Notes | **Use Battery Notes integration** | On | See below. Has no effect unless Battery Notes is installed. |
| Battery Notes | **Show when batteries were last replaced** | On | Shown while **Use Battery Notes integration** is on. |

### Battery Notes (optional)

If you use the [Battery Notes](https://github.com/andrew-codechimp/HA-Battery-Notes) integration, the card also:

- shows each battery's type in the popup, such as **2× CR2032**, and when it was last replaced, such as **Replaced 10 months ago** (plugin setting **Show when batteries were last replaced**, on by default);
- uses a battery's own Battery Notes low threshold when it is higher than the card's **Low**, so it can count as low sooner, never later (**Critical** stays the card's);
- reads Battery Notes' battery entity instead of the device's own, so nothing is counted twice;
- ignores batteries Battery Notes marks as rechargeable, while **Ignore rechargeable batteries** is on.

The plugin's status line in Plugin Manager says whether Battery Notes was found.

## Which batteries are found

Every entity with the battery device class, a percentage or an on/off low-battery sensor, that belongs to a physical device. The card leaves out on its own:

- entities without a device or on a service device: template sensors, groups and summaries such as "any low battery";
- home batteries: every battery of a device the Energy dashboard stores energy in, such as a Powerwall, which runs down on purpose;
- hidden entities and phones (the Home Assistant companion app);
- an on/off low sensor when the same device reports a percentage.

### Silent batteries

An empty battery often says nothing at all: its sensor turns `unavailable`. The card counts such a battery as **silent** once it has been unavailable for a full day, and shows **No reading for 2d** in the popup. A restart of Home Assistant or a reload of an integration makes sensors unavailable for a moment, and a sleepy device can be out of reach for hours, so none of that shows up. Not silent either: `unknown` (a sleepy device after a restart), a battery whose integration is not loaded, and a battery whose device still reports through another of its battery sensors. This follows [Spook](https://spook.boo/batteries-card)'s rules.

A battery is named after its device; a device with several names each one, such as **Weather station · backup**. New batteries appear within 15 minutes, or ten seconds after a device or entity is added.

## Layout options

| Size | Shows |
| --- | --- |
| 1–2 columns | The icon only. |
| Up to 6 columns | Icon, name and a short status. With 3 or more rows, stacked and centered. |
| 7–12 columns | Icon, name and the affected batteries' names, on two lines at 2 rows. |

## Lightweight by design

- **Home Assistant does the work.** One short `render_template` finds the batteries; a second watches only those, so Home Assistant sends an update only when one of them changes. Large homes are split into groups of 100 batteries, one subscription each.
- **Only while a card is placed.** With no Battery card on any of the kiosk's dashboards, the plugin holds no subscriptions. Under the screensaver they stay on, so the card is current the moment the screen wakes.
- **Bursts settle first.** When many batteries change at once, the card waits for one quiet second and draws only the result.
- **No polling, no history.** Only batteries that need attention are sent to the card. On Kiosk Satellite releases after 2026.12.17 the plugin reads its cards' settings and sends only the batteries at or below the highest **Low** among them, and it always stays within Kiosk Satellite's 64 KB card data limit.

## Privacy

The card uses the kiosk's existing Home Assistant connection, read-only, through `render_template` subscriptions. It also reads whether the kiosk's dashboards hold a Battery card (the `host.read` permission). It handles no credentials, sends nothing to third parties and never changes anything in Home Assistant.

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
- [Live notifications](https://github.com/dimatx/kiosk-satellite-live-notifications): rotating entity updates on dashboards and screensavers.
- [Vehicle card](https://github.com/dimatx/kiosk-satellite-vehicle-card): battery, charging and controls for your car.
- [Days until card](https://github.com/dimatx/ks-days-until-card): countdown to your next event.

## License

MIT. See [LICENSE](https://github.com/dimatx/kiosk-satellite-battery-card/blob/main/LICENSE).
