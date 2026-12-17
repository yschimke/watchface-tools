#!/usr/bin/env python3
"""Generates the `rc-watchface` UI Builder catalog: the `wff-watchface` catalog's builtins verbatim,
plus the components only Remote Compose can draw (`rc/...`), whose composables are in
`:watchface-remote`.

The WFF half is copied, never edited here, so the superset cannot drift from the catalog it extends:
`python3 generate.py --check` fails when the committed files are not what this writes.

    python3 ui-builder-catalog-remote/generate.py          # rewrite
    python3 ui-builder-catalog-remote/generate.py --check  # CI
"""
import copy, json, pathlib, sys

here = pathlib.Path(__file__).parent
wff_dir = here.parent / "ui-builder-catalog"
SYSTEM = "rc-watchface"


def prop(name, json_type, notes, allowed=None):
  p = {"name": name, "jsonType": json_type, "required": False, "notes": notes}
  if allowed:
    p["allowedValues"] = allowed
  return p


CENTER = [
  prop("centerX", "number", "Centre x in px of the face. Default 225."),
  prop("centerY", "number", "Centre y in px of the face. Default 225."),
]
BOX = [
  prop("x", "number", "Left edge in px of the face."),
  prop("y", "number", "Top edge in px of the face."),
  prop("width", "number", "Width in px."),
  prop("height", "number", "Height in px."),
]
COLOR = "Colour, `#aarrggbb` or `[CONFIGURATION.<id>.<n>]`."


def element(display, composable, properties, description):
  return {
    "role": "element",
    "displayName": display,
    "group": "Remote Compose",
    "canvas": "placeholder",
    "traits": ["WffDrawable", "RemoteComposeOnly"],
    "slots": {},
    "properties": properties,
    "remoteCompose": {"composable": f"ee.schimke.watchface.remote.{composable}", "description": description},
  }


REMOTE_ONLY = {
  "rc/progress-ring": element(
    "Progress ring",
    "RemoteProgressRing",
    [
      prop(
        "progress",
        "string",
        "What fills the ring, 0..1: `day`, `minute`, a constant, or the name of a value the host sets.",
      ),
      *CENTER,
      prop("radius", "number", "Radius in px. Default 200."),
      prop("strokeWidth", "number", "Ring width in px. Default 12."),
      prop("color", "string", COLOR),
      prop("trackColor", "string", "The unfilled track; none when absent."),
      prop("startAngle", "number", "Where the fill starts, degrees from twelve o'clock."),
    ],
    "A ring filled by any expression, with a round moving cap.",
  ),
  "rc/day-progress-ring": element(
    "Day progress",
    "RemoteDayProgressRing",
    [*CENTER, prop("radius", "number", "Radius in px."), prop("strokeWidth", "number", "Width in px."),
     prop("color", "string", COLOR), prop("trackColor", "string", "The unfilled track.")],
    "How much of the day has passed.",
  ),
  "rc/seconds-trail": element(
    "Seconds trail",
    "RemoteSecondsTrail",
    [*CENTER, prop("radius", "number", "Radius in px."), prop("strokeWidth", "number", "Width in px."),
     prop("color", "string", COLOR)],
    "An arc that sweeps through the minute at frame rate; hidden in ambient.",
  ),
  "rc/tick-ring": element(
    "Tick ring",
    "RemoteTickRing",
    [
      prop("count", "integer", "Number of ticks. Default 60."),
      *CENTER,
      prop("radius", "number", "Outer radius in px. Default 215."),
      prop("length", "number", "Minor tick length in px."),
      prop("tickWidth", "number", "Minor tick width in px."),
      prop("color", "string", COLOR),
      prop("majorEvery", "integer", "Every n-th tick is major. Default 5; 0 for none."),
      prop("majorLength", "number", "Major tick length in px."),
      prop("majorWidth", "number", "Major tick width in px."),
      prop("majorColor", "string", COLOR),
    ],
    "Any number of ticks from one loop.",
  ),
  "rc/curved-text": element(
    "Curved text",
    "RemoteCurvedText",
    [
      prop("text", "string", "The text."),
      *CENTER,
      prop("radius", "number", "Radius in px. Default 190."),
      prop("angle", "number", "Where the text is centred, degrees from twelve o'clock."),
      prop("fontSize", "number", "Font size in px."),
      prop("color", "string", COLOR),
      prop("placement", "string", "Read from inside or outside the ring.", ["inside", "outside"]),
    ],
    "Text bent round a circle.",
  ),
  "rc/world-clock": element(
    "World clock",
    "RemoteWorldClock",
    [
      prop("label", "string", "Shown before the time. Default UTC."),
      prop("offsetHours", "number", "Hours from the device's zone."),
      *BOX,
      prop("fontSize", "number", "Font size in px."),
      prop("color", "string", COLOR),
    ],
    "The time in another zone.",
  ),
}


def features():
  """The surveyed feature components, from :watchface-remote's registry (features.json)."""
  manifest = json.loads((here / "features.json").read_text())
  out = {}
  for f in manifest["features"]:
    props = []
    for p in f["properties"]:
      notes = p["notes"]
      if "default" in p and p["default"] != "":
        notes += f" Default `{p['default']}`."
      props.append(prop(p["name"], p["jsonType"], notes, p.get("allowedValues")))
    spec = element(f["displayName"], f["composable"].rsplit(".", 1)[1], props, f["description"])
    spec["group"] = f["group"]
    spec["remoteCompose"]["seenOn"] = f["seenOn"]
    out[f["id"]] = spec
  return manifest["groups"], out


def build():
  wff = json.loads((wff_dir / "ui-builder.json").read_text())
  out = copy.deepcopy(wff)
  out["$comment"] = (
    "GENERATED by ui-builder-catalog-remote/generate.py; do not edit. The rc-watchface catalog: a "
    "superset of wff-watchface. Its wff/* builtins are that catalog's verbatim, so any WFF design "
    "is also an rc-watchface design; the rc/* builtins draw only in Remote Compose (the composables "
    "of ee.schimke.watchface:watchface-remote), and a design that uses one no longer exports to WFF."
  )
  out["catalog"]["id"] = SYSTEM
  out["catalog"]["title"] = "Wear OS watch face (Remote Compose)"
  sem = out["statusSemantics"]
  sem["composeSourceExport"] = {"adapter": SYSTEM, "version": 1}
  sem["previewSurfaces"] = {
    "wasm": {
      "fidelity": "authoritative",
      "backend": "remote-compose",
      "reason": "The face is a Remote Compose document: the browser plays the same .rc the watch does.",
    }
  }
  sem["templates"] = [f"ui-builder/designs/{name}.json" for name in TEMPLATES]
  builtins = sem["builtins"]
  groups, feature_specs = features()
  for component_id, spec in {**REMOTE_ONLY, **feature_specs}.items():
    assert component_id not in builtins
    builtins[component_id] = spec
  # rc/* components sit wherever a WFF drawable may.
  menu = sem["componentMenu"]
  order = menu["groupOrder"]
  for group in ["Remote Compose", *groups]:
    if group not in order:
      order.insert(order.index("Raw XML"), group)
  for component_id in REMOTE_ONLY:
    menu["components"][component_id] = {"group": "Remote Compose"}
  for component_id, spec in feature_specs.items():
    menu["components"][component_id] = {"group": spec["group"]}
  return out


def repin(design, design_id, title):
  design = copy.deepcopy(design)
  design["id"] = design_id
  design["title"] = title
  design["catalogPin"]["systemId"] = SYSTEM
  design["catalogPin"]["catalogRevision"] = "rc-watchface-v1"
  return design


def node(node_id, component, slots=None, **properties):
  def typed(v):
    if isinstance(v, bool):
      return {"type": "boolean", "value": v}
    if isinstance(v, int):
      return {"type": "int", "value": v}
    if isinstance(v, float):
      return {"type": "float", "value": v}
    if isinstance(v, str) and v.startswith("#"):
      return {"type": "color", "value": v}
    return {"type": "string", "value": v}

  return node_id, {
    "id": node_id,
    "componentId": component,
    "properties": {k: typed(v) for k, v in properties.items()},
    "modifiers": [],
    "slots": slots or {},
    "eventBindings": {},
  }


def remote_template(analog):
  """A face that starts from the analog template's dial and adds what only Remote Compose draws."""
  design = repin(analog, "remote-watch-face", "Remote Compose watch face")
  nodes = design["nodes"]
  scene = nodes["scene"]
  extras = [
    node("ticks", "rc/tick-ring", radius=200, majorColor="[CONFIGURATION.theme.0]"),
    node("day", "rc/day-progress-ring", radius=168, strokeWidth=8, color="[CONFIGURATION.theme.1]", trackColor="#22ffffff"),
    node("steps", "rc/progress-ring", progress="steps.fraction", radius=150, strokeWidth=10, color="[CONFIGURATION.theme.0]", trackColor="#22ffffff"),
    node("brand", "rc/curved-text", text="REMOTE COMPOSE", radius=120, fontSize=18, color="#ffb0bec5"),
    node("utc", "rc/world-clock", label="UTC", offsetHours=0, x=125, y=146, width=200, height=40, fontSize=24, color="#ff80deea"),
    node("trail", "rc/seconds-trail", radius=214, color="[CONFIGURATION.theme.1]"),
  ]
  for node_id, spec in extras:
    nodes[node_id] = spec
  content = scene["slots"]["content"]
  # Replace the twelve WFF tick groups with one tick ring, keep the rest.
  for tick in [c for c in content if c.startswith("tick-")]:
    content.remove(tick)
    for node_id in [n for n in nodes if n == tick or n.startswith(tick + "-")]:
      del nodes[node_id]
  at = content.index("complication")
  content[at:at] = ["ticks", "day", "steps", "brand", "utc"]
  content.append("trail")
  return design


def archetype(analog, design_id, title, background, parts):
  """A face of the surveyed archetype [title], made only of scene + feature components."""
  design = repin(analog, design_id, title)
  scene = copy.deepcopy(analog["nodes"]["scene"])
  scene["properties"]["backgroundColor"] = {"type": "color", "value": background}
  scene["slots"] = {"content": [node_id for node_id, _ in parts]}
  design["nodes"] = {"scene": scene, **dict(parts)}
  return design


def archetypes(analog):
  return {
    "dive-watch-face": archetype(analog, "dive-watch-face", "Dive watch face", "#ff15191e", [
      node("dial", "rc/sunburst-dial", radius=191, color="#ff0f2a44", highlight="#ff2f6597"),
      node("bezel", "rc/dive-bezel"),
      node("lume", "rc/lume-plots", radius=168, size=11),
      node("date", "rc/date-window", x=318, y=205, width=44, height=38, magnified=True, fontSize=22),
      node("hands", "rc/styled-hands", style="sword", hourLength=110, minuteLength=160),
      node("seconds", "rc/styled-seconds-hand", style="lollipop", length=170),
      node("cap", "rc/hand-cap", jewel="none"),
      node("glare", "rc/crystal-glare", radius=191, intensity=0.25),
    ]),
    "dress-watch-face": archetype(analog, "dress-watch-face", "Dress watch face", "#ff15191e", [
      node("dial", "rc/guilloche-dial", pattern="wave", color="#ffede7da"),
      node("track", "rc/railroad-track", color="#ff3a3a3a", radius=212, trackWidth=10),
      node("indices", "rc/hour-indices", color="#ffc9a44c", radius=190, length=30, indexWidth=9, skip="6"),
      node("numerals", "rc/numeral-ring", numerals="roman", set="cardinal", radius=140, fontSize=30, color="#ff2b2b2b", skip="6"),
      node("moon", "rc/moon-phase", centerY=318, radius=26),
      node("hands", "rc/styled-hands", style="dauphine", color="#ffd8b25a"),
      node("cap", "rc/hand-cap", color="#ffd8b25a"),
      node("glare", "rc/crystal-glare"),
    ]),
    "lcd-watch-face": archetype(analog, "lcd-watch-face", "LCD watch face", "#ff5d6b52", [
      node("time", "rc/segment-time"),
      node("date", "rc/date-window", x=163, y=310, width=62, height=40, showDay=True, fontSize=22, windowColor="#ff9bae8a", frameColor="#ff121a12", textColor="#ff121a12"),
    ]),
  }


TEMPLATES = ["remote-watch-face", "dive-watch-face", "dress-watch-face", "lcd-watch-face",
             "analog-watch-face", "digital-watch-face"]


def outputs():
  analog = json.loads((wff_dir / "ui-builder/designs/analog-watch-face.json").read_text())
  digital = json.loads((wff_dir / "ui-builder/designs/digital-watch-face.json").read_text())
  files = {
    "catalog.json": {
      "schema": "design-parity-catalog/v1",
      "system": SYSTEM,
      "title": "Wear OS watch faces (Remote Compose)",
      "components": [],
      "uiBuilderFile": "ui-builder.json",
      "supersetOf": "../ui-builder-catalog",
    },
    "ui-builder.json": build(),
    "ui-builder/designs/analog-watch-face.json": repin(analog, analog["id"], analog["title"]),
    "ui-builder/designs/digital-watch-face.json": repin(digital, digital["id"], digital["title"]),
    "ui-builder/designs/remote-watch-face.json": remote_template(analog),
    **{f"ui-builder/designs/{name}.json": design for name, design in archetypes(analog).items()},
  }
  return {path: json.dumps(value, indent=2) + "\n" for path, value in files.items()}


def main():
  check = "--check" in sys.argv[1:]
  stale = []
  for path, text in outputs().items():
    target = here / path
    if check:
      if not target.is_file() or target.read_text() != text:
        stale.append(path)
    else:
      target.parent.mkdir(parents=True, exist_ok=True)
      target.write_text(text)
  if stale:
    print("stale, run ui-builder-catalog-remote/generate.py: " + ", ".join(stale), file=sys.stderr)
    sys.exit(1)


if __name__ == "__main__":
  main()
