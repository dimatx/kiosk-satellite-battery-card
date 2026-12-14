const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { join } = require("node:path");
const { test } = require("node:test");

const root = join(__dirname, "..");
const summary = JSON.parse(readFileSync(join(root, "assets", "cards", "battery.json")));
const popup = JSON.parse(readFileSync(join(root, "assets", "cards", "battery-details.json")));

const DAY_OLD = 111;
const HOUR_OLD = 222;

const helpers = {
  str: (v) => String(v),
  num: (v) => (v == null || Number.isNaN(Number(v)) ? null : Number(v)),
  len: (v) => (v == null ? 0 : v.length),
  join: (list, sep) => list.join(sep),
  clamp: (x, lo, hi) => Math.min(hi, Math.max(lo, x)),
  floor: Math.floor,
  round: Math.round,
  max: Math.max,
  alpha: (c, v) => `alpha(${c},${v})`,
  filter: (list, fn) => (list ?? []).filter(fn),
  map: (list, fn) => (list ?? []).map(fn),
  // Ages by since_ms: a silent battery a day old, one an hour old, anything else 2h05m.
  days_until: (t) => -t,
  minutes_until: (t) => (t === DAY_OLD ? -1500 : t === HOUR_OLD ? -60 : -125),
};

// The template expressions are a subset of JavaScript expressions, so evaluate them as such.
function evaluate(expression, scope) {
  if (typeof expression !== "string" || !expression.startsWith("=")) return expression;
  const names = Object.keys(scope);
  return Function(...names, `return (${expression.slice(1)});`)(...names.map((n) => scope[n]));
}

function lets(block, scope) {
  const out = { ...scope };
  for (const [name, expression] of Object.entries(block.let)) out[name] = evaluate(expression, out);
  return out;
}

const size = { row: 48, gap: 8, name: 16, state: 13, radius: 12 };
const skin = { text: "text", muted: "muted", box: "box" };

function card(battery, { columns = 12, rows = 2, alert_background, healthy_background, ...rest } = {}) {
  const config = { grid_options: { columns, rows }, alert_background, healthy_background, ...rest };
  return lets(summary, { ...helpers, data: { battery }, config, size, skin, now: { minute: 1 } });
}

const row = (name, level, extra = {}) => ({
  id: `sensor.${name.toLowerCase().replace(/[^a-z0-9]+/g, "_")}`,
  name,
  kind: "n",
  missing: false,
  level,
  state: String(level),
  since_ms: 1,
  ...extra,
});

const ok = { state: "ready", stale: false, total: 120, rows: [], rows_overflow: 0, unknown: 0 };
const critical = { ...ok, rows: [row("Kitchen", 5)] };
const low = { ...ok, rows: [row("Kitchen", 15)] };
const silentRow = (name, since_ms = DAY_OLD) => ({ ...row(name, 0), silent: true, level: undefined, state: "unavailable", since_ms });
const unknown = { ...ok, rows: [silentRow("Kitchen")] };

test("reads like a native tile: title first, short status second, battery icon by state", () => {
  const c = card(ok);
  assert.equal(c.title_text, "Battery");
  assert.equal(c.status_text, "All batteries OK");
  const rowBlock = summary.child.children[0].children;
  assert.equal(evaluate(rowBlock[1].children[0].text, c), "Battery");
  assert.equal(rowBlock[1].children[0].weight, "semibold");
  assert.equal(rowBlock[0].child.icon, "=icon_name");
  assert.equal(summary.child.children[1].children[0].child.icon, "=icon_name");
  // Like the Door card, the icon says the state: no alert glyph on an all-clear card.
  assert.equal(c.icon_name, "mdi:battery-heart-variant");
  assert.equal(card(critical).icon_name, "mdi:battery-alert-variant-outline");
  assert.equal(card(low).icon_name, "mdi:battery-low");
  assert.equal(card(unknown).icon_name, "mdi:battery-unknown");
  assert.equal(card({ ...ok, state: "empty", total: 0 }).icon_name, "mdi:battery-unknown");
  assert.equal(card({ ...ok, stale: true }).icon_name, "mdi:battery-outline");
  assert.equal(card(ok, { title: "Batteries" }).title_text, "Batteries");
});

test("one battery left says one, not all", () => {
  assert.equal(card({ ...ok, total: 1 }).status_text, "1 battery OK");
});

test("healthy is the native green in a tinted disc, no card fill", () => {
  const c = card(ok);
  assert.equal(c.healthy, true);
  assert.equal(c.color, "#4caf50");
  assert.equal(c.icon_color, "#4caf50");
  assert.equal(c.disc_fill, "alpha(#4caf50,0.18)");
  assert.equal(evaluate(summary.fill, c), null);
});

test("critical is red; low and unknown are amber", () => {
  const c = card(critical);
  assert.equal(c.color, "#ef5350");
  assert.equal(c.n_crit, 1);
  assert.equal(c.verdict, "1 critical");
  assert.equal(c.status_text, "Kitchen");
  const l = card(low);
  assert.equal(l.color, "#ffb300");
  assert.equal(l.n_low, 1);
  assert.equal(l.status_text, "Kitchen");
  // A battery that stopped reporting needs a look, like the Uptime card's unknown: amber.
  assert.equal(card(unknown).color, "#ffb300");
  assert.equal(card(unknown).n_unknown, 1);
  assert.equal(card(unknown).verdict, "1 silent");
  // Small cards name only the most serious group; the popup header has the full counts.
  assert.equal(card({ ...ok, rows: [row("Kitchen", 15), row("Hall", 5)] }).verdict, "1 critical");
});

test("critical outranks low and a binary is never critical", () => {
  const both = card({ ...ok, rows: [row("Hall", 5), row("Kitchen", 15)] });
  assert.equal(both.color, "#ef5350");
  const binary = card({ ...ok, rows: [{ ...row("Freezer", 0), kind: "b", level: undefined, state: "on" }] });
  assert.equal(binary.n_crit, 0);
  assert.equal(binary.n_low, 1);
  assert.equal(binary.color, "#ffb300");
});

test("a live binary that reads off is healthy", () => {
  const c = card({ ...ok, rows: [{ ...row("Freezer", 0), kind: "b", level: undefined, state: "off" }] });
  assert.equal(c.healthy, true);
  assert.equal(c.color, "#4caf50");
});

test("the card's own Low applies unless the battery has a higher threshold", () => {
  const device = { ...ok, rows: [row("Kitchen", 22, { low_threshold: 30 })] };
  assert.equal(card(device).n_low, 1);
  // Without a published threshold (Battery Notes off or absent), the card's Low applies.
  assert.equal(card({ ...ok, rows: [row("Kitchen", 22)] }).n_low, 0);
  // A device threshold never raises Critical.
  const deep = { ...ok, rows: [row("Kitchen", 8, { low_threshold: 30 })] };
  assert.equal(card(deep).n_crit, 1);
  assert.equal(card(deep).n_low, 0);
});

test("settings move the bands", () => {
  const c = card({ ...ok, rows: [row("Kitchen", 30)] }, { low: 40 });
  assert.equal(c.n_low, 1);
  assert.equal(card({ ...ok, rows: [row("Kitchen", 30)] }, { low: 20 }).n_low, 0);
  assert.equal(card({ ...ok, rows: [row("Kitchen", 15)] }, { critical: 20 }).n_crit, 1);
  assert.equal(card({ ...ok, rows: [row("Kitchen", 15)] }, { critical: 20 }).n_low, 0);
});

test("a battery counts as silent only after a day unavailable, like Spook", () => {
  // A restart or an integration reload makes sensors unavailable for a moment: not an empty battery.
  const fresh = { ...ok, rows: [silentRow("Kitchen", HOUR_OLD)] };
  assert.equal(card(fresh).n_unknown, 0);
  assert.equal(card(fresh).healthy, true);
  assert.equal(popupScope(fresh).n_unknown, 0);
  assert.equal(card(unknown).n_unknown, 1);
  // No known age is never counted.
  assert.equal(card({ ...ok, rows: [silentRow("Kitchen", 0)] }).n_unknown, 0);
  // Only rows the rollup marks silent count, not every row without a level.
  assert.equal(card({ ...ok, rows: [{ ...row("Kitchen", 0), level: undefined, state: "unknown", since_ms: DAY_OLD }] }).n_unknown, 0);
});

test("unknown can be left out of the count", () => {
  assert.equal(card(unknown, { show_unknown: false }).n_unknown, 0);
  assert.equal(card(unknown, { show_unknown: false }).healthy, true);
});

test("no batteries is amber, never all-clear", () => {
  const c = card({ state: "empty", stale: false, total: 0, rows: [] });
  assert.equal(c.healthy, false);
  assert.equal(c.color, "#ffb300");
  assert.equal(c.status_text, "No batteries found");
});

test("loading says so and stays gray", () => {
  const c = card({ state: "connecting", stale: false, total: 0, rows: [] });
  assert.equal(c.color, "#9e9e9e");
  assert.equal(c.status_text, "Loading…");
});

test("unreachable is gray, says so, and lists no names", () => {
  const c = card({ ...critical, stale: true });
  assert.equal(c.color, "#9e9e9e");
  assert.deepEqual(c.names, []);
  assert.equal(c.status_text, "Home Assistant unreachable");
  assert.equal(card({ ...critical, stale: true }, { columns: 4, rows: 3 }).status_text, "Unreachable");
});

test("the full-card option fills the card and whitens the content", () => {
  const c = card(critical, { alert_background: "full" });
  assert.equal(evaluate(summary.fill, c), "#842029");
  assert.equal(c.icon_color, "#FFFFFF");
  assert.equal(c.disc_fill, "alpha(#FFFFFF,0.18)");
  assert.equal(c.primary_color, "#FFFFFF");
  assert.equal(evaluate(summary.fill, card(low, { alert_background: "full" })), "#624410");
});

test("the all-ok option turns the entire card green, like the Door card", () => {
  const c = card(ok, { healthy_background: "full" });
  assert.equal(evaluate(summary.fill, c), "#174C35");
  assert.equal(c.disc_fill, "#256843");
  assert.equal(c.icon_color, "#A5E9C2");
  assert.equal(c.primary_color, "#FFFFFF");
  assert.equal(evaluate(summary.fill, card({ ...ok, stale: true }, { healthy_background: "full" })), null);
  assert.equal(evaluate(summary.fill, card(critical, { healthy_background: "full" })), null);
});

test("status lines: one on narrow tiles, up to two on wide ones that fit", () => {
  assert.equal(card(low, { columns: 6, rows: 2 }).status_lines, 1);
  assert.equal(card(low, { columns: 12, rows: 1 }).status_lines, 1);
  const c = card(low, { columns: 12, rows: 2 });
  assert.equal(c.status_lines, 2);
  const used = 20 + size.name * 1.15 + 2 + c.status_lines * size.state * 1.2;
  assert.ok(used <= 2 * size.row + size.gap, `${used} fits ${2 * size.row + size.gap}`);
});

test("layouts by size", () => {
  // One column is an icon-only tile, centred like the tall layout.
  assert.equal(card(ok, { columns: 1, rows: 2 }).tiny, true);
  assert.equal(card(ok, { columns: 1, rows: 2 }).vertical, true);
  // Two columns is icon-only too, as on the Uptime card: there is no room for text.
  assert.equal(card(ok, { columns: 2, rows: 2 }).tiny, true);
  assert.equal(card(ok, { columns: 3, rows: 2 }).tiny, false);
  assert.equal(card(ok, { columns: 3, rows: 3 }).vertical, true);
  assert.equal(card(ok, { columns: 4, rows: 3 }).vertical, true);
  assert.equal(card(ok, { columns: 12, rows: 2 }).wide, true);
  assert.equal(card(ok, { columns: 4, rows: 3 }).wide, false);
});

test("names are listed on wide cards only, capped by the line count", () => {
  const many = { ...ok, rows: [row("Garage", 9), row("Hallway", 12), row("Kitchen", 15), row("Cellar", 18)] };
  const c = card(many);
  assert.deepEqual(c.names, ["Garage", "Hallway", "Kitchen", "Cellar"]);
  assert.equal(c.status_text, "Garage, Hallway, Kitchen, Cellar");
  assert.deepEqual(card(many, { columns: 4, rows: 3 }).names, []);
  assert.equal(card(many, { columns: 4, rows: 3 }).status_text, "1 critical");
});

// The popup shares the same data and thresholds.

function popupScope(battery, config = {}) {
  return lets(popup, { ...helpers, data: { battery }, config, size, skin, now: { minute: 5 } });
}

test("popup header counts every battery, most serious first", () => {
  const rows = [
    row("Garage", 5),
    row("Hallway", 15), row("Kitchen", 18), row("Cellar", 19),
    silentRow("Attic"),
    silentRow("Shed"),
  ];
  const scope = popupScope({ ...ok, total: 124, rows });
  assert.equal(scope.counts, "1 critical · 3 low · 2 silent · 118 OK");
  const header = popup.child.children.find((child) => child.let && child.let.header);
  assert.equal(evaluate(header.text, lets(header, scope)), "1 critical · 3 low · 2 silent · 118 OK");
});

test("popup groups critical, low and unknown, with the right counts", () => {
  const rows = [row("Garage", 5), row("Hallway", 15), silentRow("Attic")];
  const scope = popupScope({ ...ok, total: 40, rows });
  assert.equal(scope.n_crit, 1);
  assert.equal(scope.n_low, 1);
  assert.equal(scope.n_unknown, 1);
  assert.equal(scope.n_ok, 37);
  const headers = popup.child.children
    .filter((child) => child.type === "column")
    .flatMap((child) => child.children)
    .filter((child) => child.type === "text" && (child.visible === undefined || evaluate(child.visible, scope)))
    .map((child) => evaluate(child.text, scope));
  assert.deepEqual(headers, ["Critical · 1", "Low · 1", "Silent · 1"]);
});

test("popup row shows the level, the age and opens the entity", () => {
  const rows = [row("Garage", 5)];
  const scope = popupScope({ ...ok, total: 10, rows });
  const block = popup.child.children
    .filter((child) => child.type === "column")
    .flatMap((child) => child.children)
    .find((child) => child.type === "repeat" && child.items === "=slice(crit, 0, 50)");
  const template = block.template;
  const first = lets(template, { ...scope, battery: rows[0], minutes_until: () => -125 });
  assert.equal(evaluate(template.child.children[1].children[1].text, first), "5% for 2h");
  assert.equal(evaluate(template.tap.action, first), "more-info");
  assert.equal(evaluate(template.tap.entity, first), "sensor.garage");
});

test("popup row for a binary and for a silent battery explain themselves", () => {
  const binaryRow = { ...row("Freezer", 0), kind: "b", level: undefined, state: "on" };
  const scope = popupScope({ ...ok, total: 4, rows: [binaryRow] });
  const lowBlock = popup.child.children
    .filter((child) => child.type === "column")
    .flatMap((child) => child.children)
    .find((child) => child.type === "repeat" && child.items === "=slice(lows, 0, 50)");
  const lowRow = lets(lowBlock.template, { ...scope, battery: binaryRow, minutes_until: () => -30 });
  assert.equal(evaluate(lowBlock.template.child.children[1].children[1].text, lowRow), "Reports low for 30m");

  const missingRow = silentRow("Attic");
  const missingScope = popupScope({ ...ok, total: 4, rows: [missingRow] });
  const unknownBlock = popup.child.children
    .filter((child) => child.type === "column")
    .flatMap((child) => child.children)
    .find((child) => child.type === "repeat" && child.items === "=slice(unknown_rows, 0, 50)");
  const unknownRow = lets(unknownBlock.template, { ...missingScope, battery: missingRow });
  assert.equal(evaluate(unknownBlock.template.child.children[1].children[1].text, unknownRow),
    "No reading for 25h");
});

test("popup says all batteries are OK when nothing is wrong", () => {
  const scope = popupScope({ ...ok, total: 30, rows: [] });
  assert.equal(scope.all_ok, true);
  assert.equal(scope.counts, "30 OK");
  assert.equal(scope.n_crit + scope.n_low + scope.n_unknown, 0);
});

test("popup never claims all-clear when nothing was found or Home Assistant is gone", () => {
  assert.equal(popupScope({ state: "empty", stale: false, total: 0, rows: [] }).all_ok, false);
  assert.equal(popupScope({ ...ok, stale: true }).all_ok, false);
  assert.equal(popupScope({ state: "connecting", stale: false, total: 0, rows: [] }).counts, "");
});

test("a Battery Notes threshold only raises Low", () => {
  const bn = (name, level, threshold) => ({ ...row(name, level), low_threshold: threshold });
  // Card Low 20, device threshold 10: a battery at 15% is still low.
  assert.equal(card({ ...ok, rows: [bn("Kitchen", 15, 10)] }).n_low, 1);
  // Device threshold 30 raises Low for that battery: 25% is low.
  assert.equal(card({ ...ok, rows: [bn("Hall", 25, 30)] }).n_low, 1);
});

test("the popup draws at most 50 rows per group", () => {
  for (const g of ["crit", "lows", "unknown_rows"]) {
    assert.ok(JSON.stringify(popup).includes(`=slice(${g}, 0, 50)`));
  }
});

test("popup rows show the Battery Notes battery type when there is one", () => {
  const rows = [{ ...row("Garage", 5), type: "2× CR2032" }, row("Hallway", 15)];
  const scope = popupScope({ ...ok, total: 10, rows });
  const groups = popup.child.children.filter((child) => child.type === "column").flatMap((child) => child.children);
  const crit = groups.find((child) => child.type === "repeat" && child.items === "=slice(crit, 0, 50)").template;
  const text = (template, battery) => {
    const s = lets(template, { ...scope, battery, minutes_until: () => 0 });
    const column = template.child.children[1];
    return evaluate(column.children[1].text, s);
  };
  assert.match(text(crit, rows[0]), / · 2× CR2032$/);
  const lowT = groups.find((child) => child.type === "repeat" && child.items === "=slice(lows, 0, 50)").template;
  assert.doesNotMatch(text(lowT, rows[1]), /·/);
});

test("popup rows say when Battery Notes last recorded a new battery", () => {
  // days_until is mocked as -replaced_ms, so replaced_ms is the age in days here.
  const groups = popup.child.children.filter((child) => child.type === "column").flatMap((child) => child.children);
  const crit = groups.find((child) => child.type === "repeat" && child.items === "=slice(crit, 0, 50)").template;
  const line = (days) => {
    const battery = { ...row("Garage", 5), replaced_ms: days };
    const s = lets(crit, { ...popupScope({ ...ok, total: 10, rows: [battery] }), battery });
    const third = crit.child.children[1].children[2];
    return evaluate(third.visible, s) ? evaluate(third.text, s) : null;
  };
  assert.equal(line(0.5), "Replaced today");
  assert.equal(line(1), "Replaced yesterday");
  assert.equal(line(45), "Replaced 45 days ago");
  assert.equal(line(61), "Replaced 2 months ago");
  assert.equal(line(305), "Replaced 10 months ago");
  assert.equal(line(800), "Replaced 2 years ago");
  assert.equal(line(undefined), null);
  for (const items of ["=slice(lows, 0, 50)", "=slice(unknown_rows, 0, 50)"]) {
    const t = groups.find((child) => child.type === "repeat" && child.items === items).template;
    assert.equal(t.child.children[1].children[2].text, "=replaced_text");
  }
});
