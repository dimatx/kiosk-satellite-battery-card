# How it works

## Settings

Each card has its own settings in the dashboard editor:

| Setting | Default | Notes |
| --- | --- | --- |
| **Card title** | Battery | |
| **Low at or below (%)** | 20 | 5–50% |
| **Critical at or below (%)** | 10 | 5–50%. A battery that only reports low or OK is never critical. |
| **All batteries OK** | Green icon only | Or **Entire card green** |
| **Low / critical / silent** | Colored icon only | Or **Entire card colored** |
| **Count silent batteries** | On | Unavailable for a day; see [Silent batteries](#silent-batteries). |

Plugin settings in Plugin Manager apply to every Battery card on the kiosk:

| Section | Setting | Default | Notes |
| --- | --- | --- | --- |
| Batteries | **Ignore rechargeable batteries** | On | Skips devices with a charging sensor, such as tablets, cars and robot vacuums. |
| Batteries | **Ignore label** | `battery_ignore` | Skips any device or battery entity with this Home Assistant label, such as a UPS or a sensor stored for the winter. |
| Battery Notes | **Use Battery Notes integration** | On | No effect unless Battery Notes is installed. |
| Battery Notes | **Show when batteries were last replaced** | On | Shown while **Use Battery Notes integration** is on. |

## Which batteries are found

Every entity with the battery device class, a percentage or an on/off low-battery sensor, that belongs to a physical device. The card leaves out on its own:

- entities without a device or on a service device: template sensors, groups and summaries such as "any low battery";
- home batteries: every battery of a device the Energy dashboard stores energy in, such as a Powerwall, which runs down on purpose;
- hidden entities and phones (the Home Assistant companion app);
- an on/off low sensor when the same device reports a percentage.

A battery is named after its device; a device with several names each one, such as **Weather station · backup**. New batteries appear within 15 minutes, or ten seconds after a device or entity is added.

## Silent batteries

An empty battery often says nothing at all: its sensor turns `unavailable`. The card counts such a battery as **silent** once it has been unavailable for a full day, and shows **No reading for 2d** in the popup. A restart of Home Assistant or a reload of an integration makes sensors unavailable for a moment, and a sleepy device can be out of reach for hours, so none of that shows up. Not silent either: `unknown` (a sleepy device after a restart), a battery whose integration is not loaded, and a battery whose device still reports through another of its battery sensors. This follows [Spook](https://spook.boo/batteries-card)'s rules.

## Battery Notes

If you use the [Battery Notes](https://github.com/andrew-codechimp/HA-Battery-Notes) integration, the card also:

- shows each battery's type in the popup, such as **2× CR2032**, and when it was last replaced, such as **Replaced 10 months ago** (plugin setting **Show when batteries were last replaced**, on by default);
- uses a battery's own Battery Notes low threshold when it is higher than the card's **Low**, so it can count as low sooner, never later (**Critical** stays the card's);
- reads Battery Notes' battery entity instead of the device's own, so nothing is counted twice;
- ignores batteries Battery Notes marks as rechargeable, while **Ignore rechargeable batteries** is on.

The plugin's status line in Plugin Manager says whether Battery Notes was found.

## Lightweight by design

- **Home Assistant does the work.** One short `render_template` finds the batteries; a second watches only those, so Home Assistant sends an update only when one of them changes. Large homes are split into groups of 100 batteries, one subscription each.
- **Only while a card is placed.** With no Battery card on any of the kiosk's dashboards, the plugin holds no subscriptions. Under the screensaver they stay on, so the card is current the moment the screen wakes.
- **Bursts settle first.** When many batteries change at once, the card waits for one quiet second and draws only the result.
- **No polling, no history.** Only batteries that need attention are sent to the card. On Kiosk Satellite releases after 2026.12.17 the plugin reads its cards' settings and sends only the batteries at or below the highest **Low** among them, and it always stays within Kiosk Satellite's 64 KB card data limit.

## SDK gaps

Gaps found in the plugin SDK are in [sdk-gaps.md](sdk-gaps.md).
