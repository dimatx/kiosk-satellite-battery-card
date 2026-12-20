# Changelog

## 0.7.1

- Redrawn plugin icon. README rewritten and shortened; settings and background moved to `docs/how-it-works.md`. Tighter setting descriptions.

## 0.7.0

- On Kiosk Satellite releases after 2026.12.17, the plugin reads what its cards are set to (`getCardSettings`) and publishes only the batteries at or below the highest **Low** or **Critical** among them, instead of everything at or below 50%. Older releases keep the old behavior.
- The published batteries stop well short of Kiosk Satellite's 64 KB card data limit; the rest are counted as "Only the lowest N shown". If Kiosk Satellite still refuses an update, the status line says so and the cards keep the last data.
- Built against Kiosk Satellite plugin SDK `41ae572`, which compiles sources as UTF-8. `docs/sdk-gaps.md` marks the gaps the SDK has since resolved.

## 0.6.0

- With Battery Notes, popup rows say when the battery was last replaced, such as **Replaced 10 months ago**. The new plugin setting **Show when batteries were last replaced** (Battery Notes section, on by default) turns it off. It reads Battery Notes' `battery_last_replaced` from the sensor the card already watches, so it adds no subscription.

## 0.5.0

- **Silent batteries, as Spook judges them.** A battery counts as silent, not unknown, only after its sensor has been `unavailable` for a full day, so a Home Assistant restart or an integration reload no longer shows up on the card. `unknown`, restored states (integration not loaded) and a battery whose device still reports through another battery sensor never count. The card says `1 silent`; the popup group is **Silent** with **No reading for 2d**.
- **Home batteries are left out.** Every battery of a device the Energy dashboard stores energy in, such as a Powerwall, runs down on purpose and is no longer counted.
- Card settings renamed to match: **Low / critical / silent** and **Count silent batteries**; saved values carry over.

## 0.4.4

- README: the screenshot at the top shows the details popup beside the cards. No plugin changes.

## 0.4.3

- The card's icon follows its state, as on the Door card: a battery with a heart when all are OK, a low battery when any is low, a battery with an alert when any is critical, and a battery with a question mark for unknown. It no longer shows an alert on an all-clear card.
- The card picker and popup header use a plain battery icon, and low rows in the popup use the low-battery icon.
- README: new screenshots of the card and its popup, settings tables, shorter text.

## 0.4.2

- The setting is now **Use Battery Notes integration**, and its description names where the Battery Notes integration comes from. Saved settings carry over.

## 0.4.1

- Plugin settings are in two sections: **Batteries** (**Ignore rechargeable batteries**, renamed from **Leave out rechargeable devices**, and **Ignore label**) and **Battery Notes**. Saved settings carry over.

## 0.4.0

- With **Use Battery Notes** on, popup rows show the battery type, such as **1% for 2d · 2× CR2032**.
- Large homes: batteries are followed in groups of 100, one subscription each, so an update stays within Kiosk Satellite's 30 KB event limit (up to 1,300 batteries). The card publishes once every group has reported, so startup never shows the rest as unknown.

## 0.3.0

- New plugin setting **Use Battery Notes** (on by default) controls everything the card takes from Battery Notes: its battery entities, its per-battery low thresholds and its rechargeable flag. Turned off, Battery Notes is ignored entirely and each device's own battery sensor is read. It has no effect without Battery Notes; the plugin's status line says whether Battery Notes was found.
- The per-card **Battery Notes thresholds, if installed** switch is replaced by that plugin setting.
- Test downloads retry and fall back to a Maven Central mirror, so a rate-limited CI runner no longer fails a release.

## 0.2.1 (not released; included in 0.3.0)

- Battery Notes is optional, and the settings now say so: **Leave out rechargeable devices** (phones, tablets, cars and other devices with a charging sensor, plus devices Battery Notes marks as rechargeable) and **Battery Notes thresholds, if installed**. The README describes Battery Notes as an optional extra. No behavior changes.

## 0.2.0

- Counts only batteries of physical devices. Summary sensors (such as Entity Availability's "any low battery"), template sensors and composite trackers are left out, and so are rechargeable devices with a charging entity (tablets, cars, robot vacuums) while **Leave out rechargeables** is on.
- New plugin setting **Ignore label** (default `battery_ignore`): batteries whose device or entity has that Home Assistant label are left out.
- A Battery Notes threshold now only raises **Low** for its battery, as documented; before, a device threshold of 10% meant the battery was never low, only critical.
- Unknown batteries and "No batteries found" are amber, like the Uptime card, not gray.
- Cards at 1-2 columns show the icon only, and small cards name only the most serious group (`6 critical`); the popup header lists every count, most serious first.
- An on/off low sensor is used only when its device reports no percentage, batteries on a single-battery device are named after the device, and a second discovery render can no longer subscribe the watch twice.
- Counts include every published battery; the popup still lists 50 per group.
- Plugin icon in the family style.

## 0.1.0

- First release. A read-only card that finds every battery Home Assistant knows about and shows the ones that are low, critical or no longer reporting, with a grouped popup.
- Batteries are discovered from Home Assistant on their own, refreshed every 15 minutes and after a device or entity is added; there is no entity list to maintain.
- Battery Notes thresholds are respected per battery, and rechargeable devices and phones are left out by default.
