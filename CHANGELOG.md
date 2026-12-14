# Changelog

## 0.2.1

- Battery Notes is optional, and the settings now say so: **Leave out rechargeable devices** (phones, tablets, cars and other devices with a charging sensor, plus devices Battery Notes marks as rechargeable) and **Use Battery Notes thresholds, if available**. The README describes Battery Notes as an optional extra. No behavior changes.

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
