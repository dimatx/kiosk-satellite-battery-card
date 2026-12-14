import json
from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[1]


class TemplatesTest(unittest.TestCase):
    def load(self, name):
        return json.loads((ROOT / "assets" / "cards" / name).read_text(encoding="utf-8"))

    def test_templates_read_the_published_rollup(self):
        summary = self.load("battery.json")
        popup = self.load("battery-details.json")
        for template in (summary, popup):
            text = json.dumps(template)
            self.assertIn("data.battery", text)
            # The expression language has no map literals; a `?? {}` default fails to parse.
            self.assertNotIn("?? {}", text)
            self.assertNotIn("anim.", text)
            self.assertNotIn("ShyMoose", text)
            self.assertNotIn("shymoose", text)

        lets = summary["let"]
        for key in ("d", "state", "stale", "total", "rows", "low", "critical", "use_device",
                    "show_unknown", "crit", "lows", "unknown_rows", "n_crit", "n_low",
                    "n_unknown", "healthy", "affected", "color", "on_fill", "on_green",
                    "fill_color", "icon_color", "disc_fill", "primary_color", "secondary_color",
                    "title_text", "verdict", "status_text", "status_lines", "vertical", "wide",
                    "tiny", "one_row"):
            self.assertIn(key, lets)

        # The card never invents a threshold: it reads the published level and the card's settings.
        self.assertIn("num(r.level)", json.dumps(lets))
        self.assertIn("battery-alert-variant-outline", json.dumps(summary))

    def test_an_empty_discovery_is_never_all_clear(self):
        summary = json.dumps(self.load("battery.json"))
        popup = json.dumps(self.load("battery-details.json"))
        self.assertIn("No batteries found", summary)
        self.assertIn("No batteries found", popup)
        self.assertIn("'empty'", summary)

    def test_popup_groups_low_critical_and_unknown(self):
        popup = self.load("battery-details.json")
        # The file keeps its Java-side sources ASCII, so JSON escapes the middot; compare decoded text.
        text = json.dumps(popup, ensure_ascii=False)
        self.assertIn('"items": "=slice(crit, 0, 50)"', text)
        self.assertIn('"items": "=slice(lows, 0, 50)"', text)
        self.assertIn('"items": "=slice(unknown_rows, 0, 50)"', text)
        self.assertIn("more-info", text)
        self.assertIn("All batteries OK", text)
        for header in ("'Critical · '", "'Low · '", "'Unknown · '"):
            self.assertIn(header, text)

    def test_status_line_fits_the_tile(self):
        summary = self.load("battery.json")
        # Every size the card can take is served by one template.
        self.assertIn("grid_options", json.dumps(summary["let"]))
        self.assertIn("clamp(", json.dumps(summary["let"]["status_lines"]))


if __name__ == "__main__":
    unittest.main()
