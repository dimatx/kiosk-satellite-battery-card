# Battery card for Kiosk Satellite

<p align="center">
  <img src="docs/battery-readme-hero.png" width="900" alt="Battery cards in several sizes beside the details popup.">
</p>

**Know which batteries need you, at a glance.**

Your dashboard lists the batteries that are low, critical or gone silent, with no entity list to maintain. The card finds every battery Home Assistant knows about. **Requires Kiosk Satellite 2026.12.10 or newer.**

## Highlights

- **Nothing to configure.** The card finds your batteries on its own.
- **Never a false all-clear.** No batteries found shows amber, not green.
- **Silent batteries caught.** A sensor unavailable for a full day counts as silent.
- **Details in one tap.** Tap the card for each battery's level and time at that level; tap a row to open it in Home Assistant.

## Install

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=dimatx/kiosk-satellite-battery-card)

Or paste `https://github.com/dimatx/kiosk-satellite-battery-card` into **Settings → Plugin Manager → Add plugin**. Enable **Battery card** on each kiosk that shows it.

## Set up

1. In the native dashboard editor, choose **Add card → Battery**.
2. Set **Low at or below (%)** (default 20) and **Critical at or below (%)** (default 10).
3. Optional: install [Battery Notes](https://github.com/andrew-codechimp/HA-Battery-Notes) to see battery types and replacement dates.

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

## Privacy

The card uses the kiosk's existing Home Assistant connection, read-only, and sends nothing to third parties.

## Development

- Build a local ZIP: `python tools/build.py <path-to-this-repository>` from the [plugin SDK](https://github.com/jxlarrea/kiosk-satellite-plugins).
- Test: `python tests/test_package.py`, `python tests/test_templates.py`, `python tests/test_rollup.py` (needs a JDK) and `node --test tests/test_appearance.js`.
- Release: publish a GitHub release tagged `vX.Y.Z`; the **Release** workflow attaches the assets. Never upload them by hand.
- See the [changelog](CHANGELOG.md). Report bugs in [Issues](https://github.com/dimatx/kiosk-satellite-battery-card/issues).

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
