import hashlib
import json
import os
from pathlib import Path
import sys
import unittest
import zipfile


ROOT = Path(__file__).resolve().parents[1]
sdk = os.environ.get("KS_PLUGIN_SDK")
if not sdk:
    raise SystemExit("Set KS_PLUGIN_SDK to the Kiosk Satellite plugin SDK checkout")
sys.path.insert(0, str(Path(sdk) / "tools"))
from community_plugins import validate_manifest, validate_package


class PackageTest(unittest.TestCase):
    def test_built_package_matches_valid_manifest(self):
        manifest = json.loads((ROOT / "kiosk-satellite-plugin.json").read_text(encoding="utf-8"))
        path = ROOT / "dist" / f"{manifest['id']}-{manifest['version']}.zip"
        data = path.read_bytes()
        validate_manifest(manifest)
        validate_package(data, manifest)
        with zipfile.ZipFile(path) as archive:
            self.assertIsNone(archive.testzip())
            self.assertIn("plugin.jar", archive.namelist())
        expected = path.with_suffix(".zip.sha256").read_text(encoding="utf-8").split()[0]
        self.assertEqual(hashlib.sha256(data).hexdigest(), expected)

    def test_manifest_identity(self):
        manifest = json.loads((ROOT / "kiosk-satellite-plugin.json").read_text(encoding="utf-8"))
        self.assertEqual(manifest["id"], "ks-battery-card")
        self.assertEqual(manifest["name"], "Battery card")
        self.assertEqual(manifest["entryClass"], "dimatx.ksbattery.BatteryPlugin")
        self.assertEqual(manifest["capabilities"], ["dashboard.card", "ha", "host.read"])
        self.assertEqual(manifest["license"], "MIT")
        self.assertEqual(manifest["author"], "dimatx")
        self.assertEqual(manifest["minAppVersion"], "2026.12.10")
        self.assertTrue((ROOT / "assets" / "icon.png").exists())

    def test_plugin_settings_and_sections(self):
        manifest = json.loads((ROOT / "kiosk-satellite-plugin.json").read_text(encoding="utf-8"))
        settings = {s["key"]: s for s in manifest["settings"]}
        self.assertEqual(list(settings), ["rechargeables", "ignore_label", "battery_notes", "last_replaced"])
        self.assertEqual(settings["battery_notes"]["type"], "boolean")
        self.assertEqual(settings["battery_notes"]["default"], True)
        self.assertIn("no effect unless", settings["battery_notes"]["description"])
        self.assertEqual(settings["ignore_label"]["type"], "string")
        self.assertEqual(settings["ignore_label"]["default"], "battery_ignore")
        self.assertEqual(settings["rechargeables"]["type"], "boolean")
        self.assertEqual(settings["rechargeables"]["default"], True)
        # Battery Notes is optional: no setting title may imply it is required.
        self.assertNotIn("Battery Notes", settings["rechargeables"]["title"])
        # Battery Notes is its own section, apart from the settings every user has.
        self.assertEqual({k: s["group"] for k, s in settings.items()},
                         {"rechargeables": "Batteries", "ignore_label": "Batteries", "battery_notes": "Battery Notes", "last_replaced": "Battery Notes"})
        self.assertEqual(settings["last_replaced"]["default"], True)
        self.assertEqual(settings["last_replaced"]["visibleWhen"], {"key": "battery_notes", "equals": True})

    def test_battery_card_and_its_settings(self):
        manifest = json.loads((ROOT / "kiosk-satellite-plugin.json").read_text(encoding="utf-8"))
        cards = {card["key"]: card for card in manifest["dashboard"]["cards"]}
        self.assertEqual(list(cards), ["battery"])
        card = cards["battery"]
        self.assertEqual(card["name"], "Battery")
        self.assertEqual(card["icon"], "mdi:battery")
        self.assertEqual(card["popup"]["icon"], "mdi:battery")
        self.assertEqual(card["group"], "information")
        self.assertEqual(card["template"], "cards/battery.json")
        self.assertEqual(card["size"], {"columns": 12, "rows": 2})
        self.assertEqual(card["popup"]["template"], "cards/battery-details.json")
        self.assertEqual(card["popup"]["name"], "Battery")

        settings = {s["key"]: s for s in card["settings"]}
        self.assertEqual(list(settings), ["title", "low", "critical",
                                          "healthy_background", "alert_background", "show_unknown"])
        self.assertEqual(settings["title"]["default"], "")
        self.assertEqual((settings["low"]["min"], settings["low"]["max"],
                          settings["low"]["step"], settings["low"]["default"]), (5, 50, 5, 20))
        self.assertEqual((settings["critical"]["min"], settings["critical"]["max"],
                          settings["critical"]["step"], settings["critical"]["default"]),
                         (5, 50, 5, 10))
        self.assertEqual(settings["show_unknown"]["type"], "switch")
        self.assertEqual(settings["show_unknown"]["default"], True)
        for key in ("healthy_background", "alert_background"):
            self.assertEqual(settings[key]["type"], "select")
            self.assertEqual(settings[key]["default"], "icon")
            self.assertEqual([option["value"] for option in settings[key]["options"]],
                             ["icon", "full"])


if __name__ == "__main__":
    unittest.main()
