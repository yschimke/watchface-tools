#!/usr/bin/env python3
"""Adaptive variants of the Pixel Watch face recreations (docs/design/pixel-faces-adaptive.md).

Each recreation in designs/ gets the layout states of docs/design/adaptive-layout.md, chosen to suit
its style: what moves, what gives way, and what grows into a card. The result is written to
adaptive/designs/, with a sidecar that renders it at rest, with a 150 px bottom strip claimed
(`watchface.inset.bottom`) and, where the face has one, with a slot expanded. Run it from anywhere:

    python3 docs/design/pixel-faces/make_adaptive.py

then render with PixelRecreationRenderTest:

    ./gradlew :watchface-remote:jvmTest --tests '*PixelRecreationRenderTest*' \\
      -Pwatchface.pixel.designs=docs/design/pixel-faces/adaptive/designs \\
      -Pwatchface.pixel.renders=docs/design/pixel-faces/adaptive/renders

Poses go on groups and complication slots only. Content that moves together is a cluster: its
non-slot nodes are wrapped in one group posed about the cluster's pivot, and each slot gets the
pose that puts it where the group's transform would (WFF keeps slots out of groups).
"""

import copy
import json
from pathlib import Path

here = Path(__file__).resolve().parent
src = here / "designs"
out = here / "adaptive" / "designs"

SIZE = 450.0
INSET = "inset.bottom"
STRIP = 150  # the authored strip: the bottom third, as the default media strip
CUE = 60  # how wide a slot's cue settles in its card, px
CUE_AT = 24  # where it settles, px from the card's top left corner


def prop(value):
  if isinstance(value, str):
    kind = "string"
  elif isinstance(value, int):
    kind = "int"
  else:
    kind = "float"
  return {"type": kind, "value": value}


class Face:
  def __init__(self, name):
    self.name = name
    self.doc = json.loads((src / f"{name}.json").read_text())
    self.nodes = self.doc["nodes"]
    self.scene = self.nodes[self.doc["roots"][0]]
    self.content = self.scene["slots"]["content"]
    sidecar = src / f"{name}.values.json"
    self.values = json.loads(sidecar.read_text()) if sidecar.exists() else {"renders": [{}]}
    self.expanded_slot = None
    self.expanded_ms = None
    self.expandable_id = None

  def props(self, node_id):
    return {k: v.get("value") for k, v in self.nodes[node_id]["properties"].items()}

  def node(self, node_id, component, properties, slots=None):
    self.nodes[node_id] = {
      "id": node_id,
      "componentId": component,
      "properties": {k: prop(v) for k, v in properties.items()},
      "modifiers": [],
      "slots": slots or {},
      "eventBindings": {},
    }

  def variant(self, parent_id, slot, state, **pose):
    vid = f"{parent_id}-{state.replace('.', '-')}"
    while vid in self.nodes:
      vid += "-x"
    self.node(vid, "rc/state-variant", {"state": state, **pose})
    self.nodes[parent_id]["slots"].setdefault(slot, []).append(vid)

  def group(self, ids, gid, pivot=(225, 225)):
    """[ids] (scene content, in order) inside a new full-face group [gid], placed where the first was."""
    gid = f"adapt-{gid}"
    assert gid not in self.nodes, f"{self.name}: {gid} is taken"
    at = min(self.content.index(i) for i in ids)
    for i in ids:
      self.content.remove(i)
    self.node(
      gid,
      "wff/group",
      {"name": gid, "x": 0, "y": 0, "width": 450, "height": 450,
       "pivotX": round(pivot[0] / SIZE, 4), "pivotY": round(pivot[1] / SIZE, 4)},
      {"content": list(ids)},
    )
    self.content.insert(at, gid)
    return gid

  def is_slot(self, node_id):
    return self.nodes[node_id]["componentId"] == "wff/complication-slot"

  def cluster(self, gid, ids, state=INSET, dy=0.0, scale=None, pivot=(225, 225), alpha=None, **window):
    """[ids] move together in [state]: up or down by [dy], scaled by [scale] about [pivot], faded to
    [alpha] (0..255). Slots get the pose that puts them where the group's transform puts the rest."""
    slots = [i for i in ids if self.is_slot(i)]
    rest = {i for i in ids if not self.is_slot(i)}
    pose = dict(window)
    if alpha is not None:
      pose["alpha"] = alpha
    # Each run of the cluster's nodes that sits together in the scene gets a group of its own,
    # so the face keeps its paint order (hands above slots, say) while the runs move as one.
    runs, run = [], []
    for i in self.content:
      if i in rest:
        run.append(i)
      elif run:
        runs.append(run)
        run = []
    if run:
      runs.append(run)
    groups = []
    for n, members in enumerate(runs):
      g = self.group(members, gid if n == 0 else f"{gid}-{n + 1}", pivot)
      group_pose = dict(pose)
      if dy:
        group_pose["y"] = round(dy, 1)
      if scale is not None:
        group_pose["scale"] = scale
      self.variant(g, "content", state, **group_pose)
      groups.append(g)
    s = 1.0 if scale is None else scale
    for i in slots:
      p = self.props(i)
      w, h = p["width"], p["height"]
      cx = p["x"] + w / 2
      cy = p["y"] + h / 2
      nx = pivot[0] + (cx - pivot[0]) * s
      ny = pivot[1] + (cy - pivot[1]) * s + dy
      slot_pose = dict(pose)
      if dy or scale is not None:
        slot_pose["x"] = round(nx - w / 2, 1)
        slot_pose["y"] = round(ny - h / 2, 1)
      if scale is not None:
        slot_pose["scale"] = scale
      self.variant(i, "variants", state, **slot_pose)
    return groups + slots

  def fade(self, gid, ids, state=INSET, end=0.35):
    """[ids] give way in [state]: faded out over the first part of the move, before the strip lands."""
    return self.cluster(gid, ids, state, alpha=0, windowEnd=end)

  def dial(self, scale=0.64, top=20, small=()):
    """An analog face whole: every node scaled about the top of the dial, so the dial (hands, bezel,
    slots) sits above the strip around its own centre. It finishes shrinking at 60% of the move,
    so a smaller strip (50 px, 100 px) is cleared too. [small] are texts too small to read once
    shrunk: they fade first."""
    start = 0.0
    if small:
      self.fade("small-text", list(small), end=0.2)
      start = 0.15  # the labels are mostly gone before the dial starts to shrink
    self.cluster("dial", list(self.content), INSET, scale=scale, pivot=(225, top),
                 windowStart=start, windowEnd=0.6)

  def expandable(self, slot_id, card, title, text_color="#ffffffff", card_color="#ff1e2a33",
                 title_color="#ffaeb6c2", ms=450, cue=False):
    """[slot_id] grows into [card] (x, y, w, h) on an important update, with [title] above its text.
    With [cue], the card leaves its top left corner to the slot's shape (see `cue()`), and the title
    sits beside it."""
    p = self.props(slot_id)
    slot_number = p["slotId"]
    eid = f"{slot_id}-expandable"
    x, y, w, h = card
    if cue:
      # The badge is CUE px wide at (CUE_AT, CUE_AT); the title reads beside it, the value below.
      beside = CUE_AT + CUE + 16
      title_box = {"x": beside, "y": CUE_AT + (CUE - 34) / 2, "width": w - beside - 20,
                   "height": 34, "align": "START"}
      value_box = {"x": 20, "y": CUE_AT + CUE + 4, "width": w - 40,
                   "height": h - (CUE_AT + CUE + 4) - 12}
    else:
      title_box = {"x": 20, "y": 18, "width": w - 40, "height": 34, "align": "CENTER"}
      value_box = {"x": 20, "y": 58, "width": w - 40, "height": h - 80}
    self.node(f"{eid}-title", "wff/part-text",
              {"text": title, **title_box, "fontSize": 26, "color": title_color})
    self.node(f"{eid}-value", "wff/part-text",
              {"text": "%s", "parameters": "[COMPLICATION.TEXT]", **value_box, "fontSize": 64,
               "color": text_color, "align": "CENTER"})
    props = {"cardX": x, "cardY": y, "cardWidth": w, "cardHeight": h, "cornerRadius": 36,
             "cardColor": card_color}
    if cue:
      props.update({"cueX": CUE_AT, "cueY": CUE_AT, "cueSize": CUE})
    self.node(eid, "rc/expandable-slot", props,
              {"compact": [slot_id], "expanded": [f"{eid}-title", f"{eid}-value"]})
    self.content[self.content.index(slot_id)] = eid
    self.expandable_id = eid
    self.expanded_slot = slot_number
    self.expanded_ms = ms
    return f"complication.{slot_number}.expanded"

  def cue(self, ids):
    """Moves [ids] (the slot's shape, in its colour) out of the scene into the expandable slot's
    cue: they no longer fade on an update but shrink into the card's corner as it grows."""
    node = self.nodes[self.expandable_id]
    node.setdefault("slots", {})["cue"] = list(ids)
    for i in ids:
      if i in self.content:
        self.content.remove(i)
    return list(ids)

  def copy_layout(self, slot_id, gid, ids):
    """A group at [slot_id]'s rect holding copies of its layout's [ids] (its ring, say), so the
    shape can be a cue while the slot keeps its whole layout for WFF."""
    p = self.props(slot_id)
    copies = [self.copy_subtree(i, f"{gid}-") for i in ids]
    gid = f"adapt-{gid}"
    self.node(gid, "wff/group",
              {"x": p["x"], "y": p["y"], "width": p["width"], "height": p["height"]},
              {"content": copies})
    return gid

  def copy_subtree(self, node_id, prefix):
    node = copy.deepcopy(self.nodes[node_id])
    new_id = prefix + node_id
    assert new_id not in self.nodes, new_id
    node["id"] = new_id
    slots = {k: [self.copy_subtree(c, prefix) for c in v] for k, v in node.get("slots", {}).items()}
    node.pop("slots", None)
    if slots:
      node["slots"] = slots
    self.nodes[new_id] = node
    return new_id

  def write(self):
    states = {"insetBottom": STRIP, "insetDurationMs": 250}
    if self.expanded_ms:
      states["expandedDurationMs"] = self.expanded_ms
    self.node("layout-states", "rc/layout-states", states)
    self.content.insert(0, "layout-states")
    self.doc["id"] = f"{self.doc['id']}-adaptive"
    self.doc["title"] = f"{self.doc['title']} (adaptive)"
    out.mkdir(parents=True, exist_ok=True)
    (out / f"{self.name}.json").write_text(json.dumps(self.doc, indent=2) + "\n")
    base = self.values["renders"][0]
    renders = [
      {**copy.deepcopy(base), "suffix": ""},
      {**copy.deepcopy(base), "suffix": "-inset",
       "values": {**base.get("values", {}), "watchface.inset.bottom": STRIP}},
    ]
    if self.expanded_slot is not None:
      # Half way through the move, so the previews show the card on its way.
      renders.append({**copy.deepcopy(base), "suffix": "-expanding",
                      "values": {**base.get("values", {}),
                                 f"watchface.complication.{self.expanded_slot}.expanded": 0.5}})
      renders.append({**copy.deepcopy(base), "suffix": "-expanded",
                      "values": {**base.get("values", {}),
                                 f"watchface.complication.{self.expanded_slot}.expanded": 1}})
    sidecar = {"renders": renders}
    if "images" in self.values:
      sidecar["images"] = {k: f"../../designs/{v}" for k, v in self.values["images"].items()}
    (out / f"{self.name}.values.json").write_text(json.dumps(sidecar, indent=2) + "\n")


def active_rings():
  # Active is a data face: everything stays readable. The time tightens and rises a little, the
  # date follows, and the lowest row of dials and the lower bezel arcs give way before the strip
  # lands. On an update, the steps dial grows into a card while the time steps back.
  f = Face("active-rings")
  steps = f.expandable("complication-slot-6", (60, 92, 330, 196), "Steps today",
                       title_color="#ff7ab8ff", cue=True)
  # The steps dial's ring, progress and all, stays as the card's badge.
  f.cue([f.copy_layout("complication-slot-6", "steps-ring",
                       ["part-draw-12", "part-draw-13", "part-draw-14"])])
  expanded = steps
  f.fade("low-dials", ["complication-slot-7", "complication-slot-8", "complication-slot-9",
                       "complication-slot-2", "complication-slot-3"])
  time = f.cluster("time", ["digital-clock-1"], scale=0.8, dy=-12, windowEnd=0.7)
  date = f.cluster("date", ["part-text-3"], dy=-4, windowEnd=0.7)
  f.cluster("time-yields", time + date, expanded, alpha=0, windowEnd=0.4)
  f.fade("top-left-yields", ["complication-slot-5"], expanded, end=0.4)
  return f


def modular_cookies():
  # Modular's cookies are its signature: they keep their shapes and rise as a row, a little
  # smaller, while the time tightens above them. The middle cookie grows into a matching card.
  f = Face("modular-cookies")
  # The card is a deep shade of the cookie's pink, so the cookie, kept as its cue, still reads.
  expanded = f.expandable("complication-slot-2", (55, 108, 340, 188), "Battery",
                          card_color="#ff4a1f2e", text_color="#ffffffff",
                          title_color="#ffffc4d6", cue=True)
  cookies = ["polygon-1", "complication-slot-1", "polygon-2", "polygon-3",
             "complication-slot-3"]
  moved = f.cluster("cookies", cookies, scale=0.85, dy=-70, pivot=(225, 300), windowStart=0.2)
  f.cluster("cookie-2", ["complication-slot-2"], scale=0.85, dy=-70, pivot=(225, 300), windowStart=0.2)
  time = f.cluster("time", ["digital-clock-1"], scale=0.74, dy=-35, windowEnd=0.7)
  date = f.cluster("date", ["part-text-1"], dy=-8, windowEnd=0.7)
  f.cluster("time-yields", time + date, expanded, alpha=0, windowEnd=0.4)
  # The battery's own cookie does not fade with the others: it shrinks into the card's corner.
  battery = f.cue(["adapt-cookies-2"])
  f.fade("cookies-yield", [g for g in moved if g not in battery], expanded, end=0.4)
  return f


def field_arcs():
  # An analog dial cannot move its hands' centre, and a strip over the lower dial would hide
  # the hands whenever they point down. The whole dial shrinks towards 12, hands and all.
  f = Face("field-arcs")
  f.dial()
  return f


def track_steps():
  # Track's ring is a running track: it carries the steps, so it runs on under the strip. The
  # stacked digits tighten upwards; the steps label, which the ring already shows, gives way.
  f = Face("track-steps")
  f.fade("label", ["part-text-2"])
  f.cluster("digits", ["digital-clock-1", "digital-clock-2"], scale=0.75, pivot=(225, 110),
            windowEnd=0.8)
  return f


def concentric_rings():
  # Concentric is read at 3 o'clock, well above the strip, and its rings are continuous: hiding
  # their lower third hides nothing that is read. It stays put.
  return Face("concentric-rings")


def concentric_wff():
  return Face("concentric-wff")


def expedition_gmt():
  # The outdoor dial shrinks like Field; its small data labels fade, the hands and bezel stay.
  f = Face("expedition-gmt")
  f.dial(small=["part-text-2", "part-text-3", "part-text-4", "part-text-5"])
  return f


def chronograph_stopwatch():
  # The chronograph's lower register and bezel would hide under the strip; the whole watch
  # shrinks towards 12, registers and pushers with it.
  f = Face("chronograph-stopwatch")
  f.dial()
  return f


def large_scale_weather():
  # Large Scale is the time and the weather: both stay, the time a little smaller, the weather
  # row tucked under it; only the rain chance gives way.
  f = Face("large-scale-weather")
  f.fade("rain", ["part-text-5"])
  f.cluster("date", ["part-text-1"], dy=-4, windowEnd=0.7)
  f.cluster("time", ["digital-clock-1"], scale=0.66, dy=-40, windowEnd=0.7)
  f.cluster("weather", ["part-text-2", "part-text-3", "part-text-4"], dy=-50, windowStart=0.15)
  return f


def prime_words():
  # Prime's words are the face. They keep the stage and tighten; the date gives way at the top,
  # and the pill takes its place. On an update the pill grows into a card over the words.
  f = Face("prime-words")
  expanded = f.expandable("complication-slot-1", (60, 110, 330, 190), "Heart rate")
  f.fade("date", ["part-text-2"], end=0.3)
  words = f.cluster("words", ["time-words-1"], scale=0.78, pivot=(225, 110), windowEnd=0.8)
  f.cluster("pill", ["complication-slot-1"], dy=-296, windowStart=0.3)
  f.fade("words-yield", words, expanded, end=0.4)
  return f


def colourform_gradients():
  # The orbs sit on the gradient ring at the compass points and cannot slide round it, so the one
  # at 6 o'clock gives way; the time and its battery line tighten a little above the strip.
  f = Face("colourform-gradients")
  f.fade("south-orb", ["complication-slot-3"])
  f.cluster("date", ["part-text-1"], dy=-6, windowEnd=0.7)
  f.cluster("time", ["digital-clock-1"], scale=0.85, dy=-14, pivot=(225, 200), windowEnd=0.7)
  f.cluster("battery", ["part-text-6"], dy=-26, windowStart=0.2)
  return f


def weave_mesh():
  # The woven ring is decoration; the time, date and orbs float up inside it, just clear of the
  # strip.
  f = Face("weave-mesh")
  # The orbs' glows are full-face shapes of their own; they rise with the orbs.
  f.cluster("core", ["part-text-3", "digital-clock-1", "part-draw-2", "part-draw-3",
                     "complication-slot-1", "complication-slot-2"], dy=-24)
  return f


def photos_album():
  # The photo stays where it is; the time rises into it, and the battery line gives way.
  f = Face("photos-album")
  f.fade("battery", ["part-text-2"])
  f.cluster("time", ["part-text-1", "digital-clock-1"], dy=-80, windowEnd=0.8)
  return f


def theme_configuration():
  f = Face("theme-configuration")
  f.dial(small=["part-text-1"])
  return f


def ambient_variants():
  # A big digital time over a steps ring: the ring stays, the time tightens and rises, the count
  # follows, and the steps pill (which the ring already shows) gives way.
  f = Face("ambient-variants")
  f.fade("pill", ["part-draw-4", "part-text-3"])
  f.cluster("date", ["part-text-1"], dy=-10, windowEnd=0.7)
  f.cluster("time", ["digital-clock-1"], scale=0.78, dy=-16, pivot=(225, 210), windowEnd=0.7)
  f.cluster("count", ["part-text-2"], dy=-34, windowStart=0.15)
  return f


FACES = [
  active_rings, modular_cookies, field_arcs, track_steps, concentric_rings, concentric_wff,
  expedition_gmt, chronograph_stopwatch, large_scale_weather, prime_words, colourform_gradients,
  weave_mesh, photos_album, theme_configuration, ambient_variants,
]


def main():
  for make in FACES:
    make().write()
  print(f"wrote {len(FACES)} adaptive designs to {out}")


if __name__ == "__main__":
  main()
