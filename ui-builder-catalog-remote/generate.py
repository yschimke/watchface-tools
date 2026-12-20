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


def prop(name, json_type, notes, allowed=None, editor=None):
  p = {"name": name, "jsonType": json_type, "required": False, "notes": notes}
  if allowed:
    p["allowedValues"] = allowed
  if editor:
    p["editor"] = editor
  return p


def number(minimum, maximum, step):
  """The editor bounds a builder needs to edit a number it has no name rule for: a pose's offsets,
  scale, opacity and staging window, which the timeline lane and inspector write."""
  return {"control": "number", "minimum": minimum, "maximum": maximum, "step": step}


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


def features():
  """Every rc/ component, from :watchface-remote's registry (features.json)."""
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
    # A component that paints colours takes AMBIENT `wff/variant`s of them, as a `wff/` part does:
    # `target` a colour property, `value` the colour it blends to on `watchface.ambient`.
    if any(a["value"] in ("color", "optionalColor") for a in f["call"]["arguments"]):
      spec["slots"] = {"variants": {"acceptedTraits": ["WffVariant"]}}
    out[f["id"]] = spec
  return manifest["groups"], out


def calls():
  """Each rc/ component's call, by id: what a source exporter writes for it. An enum argument
  carries its property's allowed values, so an exporter can tell a constant from a typo."""
  manifest = json.loads((here / "features.json").read_text())
  out = {}
  for f in manifest["features"]:
    allowed = {p["name"]: p.get("allowedValues") for p in f["properties"]}
    call = copy.deepcopy(f["call"])
    for a in call["arguments"]:
      if a["value"] == "enum" and allowed.get(a["property"]):
        a["allowedValues"] = allowed[a["property"]]
    out[f["id"]] = call
  return out


ADAPTIVE_GROUP = "Adaptive layout"


def adaptive():
  """The adaptive layout nodes (docs/design/adaptive-layout.md): Remote Compose plays them; the WFF
  lane drops them with a note and plays the face at rest, so they do not make a face Remote-only."""
  states = element(
    "Layout states",
    "WatchFaceStates",
    [
      prop("insetBottom", "number",
           "The height in px of the bottom strip the inset poses are authored for (a host's "
           "`watchface.inset.bottom`); a smaller inset moves content that share of the way. Default `150`."),
      prop("insetDurationMs", "integer",
           "How long the move into or out of the inset takes, in ms; it lands at once under reduced "
           "motion or in ambient. Default `250`."),
      prop("expandedDurationMs", "integer",
           "How long the move into or out of an expanded complication slot takes, in ms (a host's "
           "`watchface.complication.<slot>.expanded`). Default `450`."),
      prop("editingSettings", "string",
           "The user-style settings a watch face editor steps through, comma-separated, in the order "
           "of their indexes (`watchface.editing.setting`): `style, accent, complications`. Each "
           "gets an `editing.setting.<index>` state. Published in `adaptive.json`."),
      prop("editingDurationMs", "integer",
           "How long the move into or out of an editing pose takes, in ms. Default `300`."),
    ],
    "The layout states the face supports and how they move. One per face; it draws nothing.",
  )
  variant = element(
    "State variant",
    "WatchFacePose",
    [
      prop("state", "string",
           "The layout state this pose is for. While several are on, the higher one wins: editing "
           "(the session, then each setting by index), the inset, then expanded slots by slot id. "
           "An editing pose fades or scales; it should not move what is being edited.",
           ["editing"] + [f"editing.setting.{i}" for i in range(8)] + ["inset.bottom"]
           + [f"complication.{slot}.expanded" for slot in range(8)]),
      prop("x", "number", "The parent's x in this state, px, as its own `x`. Default: its own x.",
           editor=number(-450, 900, 1)),
      prop("y", "number", "The parent's y in this state, px, as its own `y`. Default: its own y.",
           editor=number(-450, 900, 1)),
      prop("scale", "number", "The parent's scale in this state, about its pivot. Default: its own scale.",
           editor=number(0, 4, 0.01)),
      prop("alpha", "number", "The parent's opacity in this state, 0..255 as its own `alpha`. Default: opaque.",
           editor=number(0, 255, 1)),
      prop("windowStart", "number",
           "Where in the state's progress (0..1) the group starts moving, so content that makes room "
           "can move first. Default `0`.", editor=number(0, 1, 0.01)),
      prop("windowEnd", "number", "Where in the state's progress (0..1) the group arrives. Default `1`.",
           editor=number(0, 1, 0.01)),
    ],
    "Where its parent group or complication slot is in one layout state. WFF draws it at rest.",
  )
  expandable = element(
    "Expandable slot",
    "WatchFaceExpandableSlot",
    [
      prop("cardX", "number", "The card's left edge once expanded, px. Default: the slot's x."),
      prop("cardY", "number", "The card's top edge once expanded, px. Default: the slot's y."),
      prop("cardWidth", "number", "The card's width once expanded, px. Default: the slot's width."),
      prop("cardHeight", "number", "The card's height once expanded, px. Default: the slot's height."),
      prop("cornerRadius", "number", "The card's corner radius once expanded, px. Default `24`."),
      prop("compactCornerRadius", "number",
           "The box's corner radius at rest, px. Default: half the slot's shorter side."),
      prop("cardColor", "string", "The card's panel colour. Default `#ff1e2a33`."),
      prop("cueX", "number",
           "Where the `cue` settles in the card, px from its left edge. Default `20`."),
      prop("cueY", "number",
           "Where the `cue` settles in the card, px from its top edge. Default `20`."),
      prop("cueSize", "number",
           "How wide the slot's rect is once the `cue` has shrunk into the card, px. Default `64`."),
    ],
    "A complication slot that grows into a card while the host expands it "
    "(`watchface.complication.<slot>.expanded`): its box morphs from the slot to the card, the "
    "compact layout fades out and the card's content, which reads the slot's data, fades in. The "
    "`cue` (the slot's shape, in its colour) does not fade: it shrinks with the box into a badge in "
    "the card's corner, so the card reads as the slot it grew from. WFF keeps the compact slot and "
    "the cue at rest.",
  )
  highlight = element(
    "Edit highlight",
    "WatchFaceStates.editingHighlight",
    [
      prop("shape", "string", "The ring's shape round the slot. Default `circle`.",
           ["circle", "roundRect"]),
      prop("color", "string", "The ring's colour. Default `#ffffffff`."),
      prop("stroke", "number", "The ring's width, px. Default `4`.",
           editor=number(1, 16, 0.5)),
      prop("padding", "number", "How far outside the grown slot the ring sits, px. Default `6`.",
           editor=number(0, 40, 1)),
    ],
    "How its complication slot is highlighted while a watch face editor focuses it "
    "(`watchface.editing.slot`): a ring drawn round the slot as it grows by 8 %. Every slot of a "
    "face that takes part in editing has the default ring; this restyles it. WFF draws its own.",
  )
  expandable["slots"] = {
    "compact": {"acceptedTraits": ["WffDrawable"]},
    "expanded": {"acceptedTraits": ["WffDrawable"]},
    "cue": {"acceptedTraits": ["WffDrawable"]},
  }
  for spec in (states, variant, expandable, highlight):
    spec["group"] = ADAPTIVE_GROUP
    spec["traits"] = ["RemoteComposeOnly", "DroppedInWff"]
  states["traits"].insert(0, "WffDrawable")
  variant["traits"].insert(0, "WffVariant")
  highlight["traits"].insert(0, "WffVariant")
  expandable["traits"].insert(0, "WffDrawable")
  return {"rc/layout-states": states, "rc/state-variant": variant, "rc/expandable-slot": expandable,
          "rc/edit-highlight": highlight}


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
  # Designs are written as Remote Compose Kotlin over :watchface-remote, each rc/ component from the
  # call published below: compose-ui-builder's `remote-compose-watch-face-source` document format
  # interprets the calls and knows no component.
  sem["documentFormat"] = {"adapter": "remote-compose-watch-face-source", "version": 1}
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
  for component_id, spec in feature_specs.items():
    assert component_id not in builtins
    builtins[component_id] = spec
  adaptive_specs = adaptive()
  for component_id, spec in adaptive_specs.items():
    assert component_id not in builtins
    builtins[component_id] = spec
  sem["remoteComposeSource"] = {"calls": calls()}
  # rc/* components sit wherever a WFF drawable may.
  menu = sem["componentMenu"]
  order = menu["groupOrder"]
  for group in groups:
    if group not in order:
      order.insert(order.index("Raw XML"), group)
  for component_id, spec in feature_specs.items():
    menu["components"][component_id] = {"group": spec["group"]}
  order.insert(order.index("Raw XML"), ADAPTIVE_GROUP)
  for component_id in adaptive_specs:
    menu["components"][component_id] = {"group": ADAPTIVE_GROUP}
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


def adaptive_template(digital):
  """The digital template, made room for a bottom inset: when a system strip claims the bottom
  150 px, the date and time move up and shrink first, then the complication rises above the strip
  (docs/design/adaptive-layout.md, the digital face's scenario 3)."""
  design = repin(digital, "adaptive-watch-face", "Adaptive watch face")
  nodes = design["nodes"]
  content = nodes["scene"]["slots"]["content"]

  def variant(variant_id, **pose):
    nodes[variant_id] = node(variant_id, "rc/state-variant", state="inset.bottom", **pose)[1]
    return variant_id

  def wrap(child, group_id, pose, **group):
    """[child] inside a group (WFF names every group) that moves into the inset by [pose]."""
    inset = variant(group_id + "-inset", **pose)
    nodes[group_id] = node(group_id, "wff/group", {"content": [child, inset]}, name=group_id, **group)[1]
    content[content.index(child)] = group_id

  wrap("title", "title-group", {"y": -30, "windowEnd": 0.7})
  wrap("clock", "clock-group", {"y": -60, "scale": 0.75, "windowEnd": 0.7},
       x=0, y=0, width=450, height=450)
  # WFF keeps a complication slot out of groups, so the slot carries its own pose: y 318 -> 222.
  nodes["steps"]["slots"]["variants"].append(variant("steps-inset", y=222, windowStart=0.2))
  _, states = node("states", "rc/layout-states", insetBottom=150, insetDurationMs=250)
  nodes["states"] = states
  content.insert(0, "states")
  return design


TEMPLATES = ["remote-watch-face", "adaptive-watch-face", "dive-watch-face", "dress-watch-face", "lcd-watch-face",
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
    "ui-builder/designs/adaptive-watch-face.json": adaptive_template(digital),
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
