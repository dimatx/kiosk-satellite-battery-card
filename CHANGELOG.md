# Changelog

## 0.1.0

- First release. A read-only card that finds every battery Home Assistant knows about and shows the ones that are low, critical or no longer reporting, with a grouped popup.
- Batteries are discovered from Home Assistant on their own, refreshed every 15 minutes and after a device or entity is added; there is no entity list to maintain.
- Battery Notes thresholds are respected per battery, and rechargeable devices and phones are left out by default.
