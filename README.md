<div align="center">

<img src="assets/icon.png" width="96" alt="Battery card">

# Battery card for Kiosk Satellite

### Know which batteries need you, at a glance.

<p>
<a href="https://github.com/jxlarrea/kiosk-satellite"><img src="https://img.shields.io/badge/Kiosk%20Satellite-2026.12.10%2B-41BDF5.svg" alt="Kiosk Satellite 2026.12.10 or newer"></a>
<a href="https://github.com/dimatx/kiosk-satellite-battery-card/releases/latest"><img src="https://img.shields.io/github/v/release/dimatx/kiosk-satellite-battery-card?label=Release&color=e2702f" alt="The latest release"></a>
<a href="https://github.com/dimatx/kiosk-satellite-battery-card/blob/main/LICENSE"><img src="https://img.shields.io/badge/License-MIT-green.svg" alt="MIT license"></a>
</p>

A [Kiosk Satellite](https://github.com/jxlarrea/kiosk-satellite) plugin that lists the batteries that are low, critical or gone silent on your dashboard.

<p>
<a href="https://kiosksatellite.com/redirect/plugin/?repository=dimatx/kiosk-satellite-battery-card"><img src="https://kiosksatellite.com/img/badges/plugin-add.svg" alt="Install in Kiosk Satellite"></a>
</p>

<p>
<a href="https://github.com/dimatx/kiosk-satellite-battery-card#get-started">Get started</a> &middot;
<a href="https://github.com/dimatx/kiosk-satellite-battery-card#what-it-shows">What it shows</a> &middot;
<a href="https://github.com/dimatx/kiosk-satellite-battery-card#layout">Layout</a> &middot;
<a href="https://github.com/dimatx/kiosk-satellite-battery-card/blob/main/CHANGELOG.md">Changelog</a> &middot;
<a href="https://github.com/dimatx/kiosk-satellite-battery-card#contributing">Contributing</a>
</p>

<p>
<img src="docs/battery-readme-hero.png" width="800" alt="Battery cards in several sizes beside the details popup">
</p>

</div>

## Features

- **Nothing to configure.** The card finds every battery Home Assistant knows about, with no entity list to maintain.
- **Never a false all-clear.** No batteries found shows amber, not green.
- **Silent batteries caught.** A sensor unavailable for a full day counts as silent.
- **Details in one tap.** Tap the card for each battery's level and time at that level; tap a row to open it in Home Assistant.

Also built in:

- 🔋 **Battery Notes.** Shows each battery's type and replacement date.
- 🚫 **Smart exclusions.** Skips rechargeable devices, home batteries and anything you label.
- 📐 **Fits any size.** An icon alone, or names of the affected batteries on wide cards.
- ⚡ **Light on Home Assistant.** It subscribes only to your batteries, and only while a card is placed.

<details>
<summary><b>Every feature in detail</b></summary>

- **Automatic discovery.** Every battery-class, percentage or on/off low-battery entity on a physical device is included. Template sensors, groups, hidden entities, phones and home batteries are left out.
- **Two thresholds.** Set **Low at or below (%)** (default 20) and **Critical at or below (%)** (default 10) per card, each 5–50%.
- **Honest status.** No batteries found shows amber. Home Assistant unreachable shows gray.
- **Silent detection.** A battery unavailable for a full day shows **No reading for 2d** in the popup. A restart, a reload or a sleepy device does not trigger it.
- **Popup with details.** Each battery's level and time at that level. A row opens it in Home Assistant.
- **Battery Notes.** Shows battery types such as **2× CR2032** and when each was replaced, and honors a battery's own higher low threshold.
- **Ignore rules.** **Ignore rechargeable batteries** is on by default, and the **Ignore label** (`battery_ignore`) skips any device or battery entity with that label.
- **Colors your way.** The icon alone, or the entire card, turns green, amber or red.
- **Efficient.** Home Assistant sends an update only when one of your batteries changes, and bursts settle before the card redraws.

The full rules are in [How it works](docs/how-it-works.md).

</details>

## Get started

You need Kiosk Satellite **2026.12.10** or newer and Home Assistant connected to the kiosk.

1. **Install it** with the badge above, or paste `https://github.com/dimatx/kiosk-satellite-battery-card` into **Settings → Plugin Manager → Add plugin**.
2. **Enable Battery card** on each kiosk that shows it.
3. **Add the card.** In the native dashboard editor, choose **Add card → Battery**.
4. **Set your thresholds.** Set **Low at or below (%)** (default 20) and **Critical at or below (%)** (default 10).
5. **Optional:** install [Battery Notes](https://github.com/andrew-codechimp/HA-Battery-Notes) to see battery types and replacement dates.

Every setting is in [How it works](docs/how-it-works.md#settings).

## What it shows

| State | Card |
| --- | --- |
| Every battery is fine | `All batteries OK`: green icon |
| A battery is at or below **Critical** | Names on wide cards, otherwise `1 critical`: red |
| A battery is at or below **Low** | Names on wide cards, otherwise `3 low`: amber |
| A battery is silent for a day | `1 silent`: amber (optional) |
| No batteries found | `No batteries found`: amber |
| Home Assistant unreachable | `Home Assistant unreachable`: gray |

## Layout

| Size | Shows |
| --- | --- |
| 1–2 columns | The icon only |
| Up to 6 columns | Icon, name and a short status |
| 7–12 columns | Icon, name and the affected batteries' names |

## Where data goes

The card uses the kiosk's existing Home Assistant connection, read-only. It sends nothing to third parties.

## Contributing

- **Test:** `python tests/test_package.py`, `python tests/test_templates.py`, `python tests/test_rollup.py` (needs a JDK) and `node --test tests/test_appearance.js`.
- **Build:** `python tools/build.py <path-to-this-repository>` from the [plugin SDK](https://github.com/jxlarrea/kiosk-satellite-plugins) makes a local ZIP.
- **Release:** publish a GitHub release tagged `vX.Y.Z`; the **Release** workflow attaches the assets. Never upload them by hand.
- **More:** see the [changelog](CHANGELOG.md), the [design notes](docs/how-it-works.md) and report bugs in [Issues](https://github.com/dimatx/kiosk-satellite-battery-card/issues).

## More Kiosk Satellite plugins

- [Navigation bar](https://github.com/dimatx/kiosk-satellite-navbar) — navigation for pages, menus and camera views
- [Action bar](https://github.com/dimatx/kiosk-satellite-action-bar) — controls for lights, shades, locks and more
- [Live notifications](https://github.com/dimatx/kiosk-satellite-live-notifications) — rotating entity updates on dashboards and screensavers
- [Uptime card](https://github.com/dimatx/kiosk-satellite-uptime-card) — monitor status at a glance
- [Door card](https://github.com/dimatx/kiosk-satellite-door-card) — door and lock status at a glance
- [Vehicle card](https://github.com/dimatx/kiosk-satellite-vehicle-card) — battery, charging and controls for your car
- [Leak card](https://github.com/dimatx/ks-leak-card) — leak and battery status at a glance
- [Days until card](https://github.com/dimatx/ks-days-until-card) — countdown to your next event

## License

MIT. See [LICENSE](LICENSE).
