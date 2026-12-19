#!/usr/bin/env python3
"""Writes the Pixel Watch face recreations in designs/ as UI Builder design documents.

Each face is an original design in the spirit of one of Google's Pixel Watch faces: the same
layout and data visualisation, none of Google's artwork, names or branding. They exist to show,
before and after, what the Remote Compose player gained for the gaps listed in
docs/design/pixel-watch-faces.md. PixelRecreationRenderTest plays them.

Run from anywhere: python3 docs/design/pixel-faces/make_designs.py
The JSON it writes is the source of truth for the renders; edit this script, not the JSON.
"""

import hashlib
import json
import math
from pathlib import Path

OUT = Path(__file__).resolve().parent / "designs"
FONTS = Path(__file__).resolve().parent / "fonts"
C = 225  # the face's centre

ENVIRONMENT = {
    "widthDp": 227,
    "heightDp": 227,
    "density": 2.0,
    "theme": "dark",
    "dynamicColor": False,
    "locale": "en-US",
    "fontScale": 1,
    "layoutDirection": "ltr",
    "windowPosture": "flat",
    "browserZoomPercent": 100,
    "animations": "settled",
    "networkAccess": False,
    "exportDevices": ["id:wearos_large_round"],
}


class Design:
    """A design document under construction: nodes by id, each with typed properties."""

    def __init__(self, doc_id, title, remote=False):
        self.doc_id = doc_id
        self.title = title
        self.remote = remote
        self.nodes = {}
        self.counts = {}
        self.assets = {}

    def node(self, component, _id=None, slots=None, **props):
        if _id is None:
            base = component.split("/")[1]
            self.counts[base] = self.counts.get(base, 0) + 1
            _id = f"{base}-{self.counts[base]}"
        assert _id not in self.nodes, _id
        properties = {}
        for name, value in props.items():
            if value is None:
                continue
            if isinstance(value, bool):
                kind = "boolean"
            elif isinstance(value, int):
                kind = "int"
            elif isinstance(value, float):
                kind = "float"
            elif isinstance(value, str) and value.startswith("#") and len(value) == 9:
                kind = "color"
            else:
                kind = "string"
            properties[name] = {"type": kind, "value": value}
        self.nodes[_id] = {
            "id": _id,
            "componentId": component,
            "properties": properties,
            "modifiers": [],
            "slots": {k: v for k, v in (slots or {}).items() if v},
            "eventBindings": {},
        }
        return _id

    def write(self, root):
        doc = {
            "schema": "compose-ui-builder-document/v1-candidate",
            "id": self.doc_id,
            "title": self.title,
            "revision": 0,
            "catalogPin": {
                "systemId": "rc-watchface" if self.remote else "wff-watchface",
                "catalogRevision": "rc-watchface-v1" if self.remote else "wff-v1",
                "capabilityDigest": "candidate",
                "nativeRuntimeId": "candidate",
            },
            "environment": ENVIRONMENT,
            "stateVariables": {},
            "roots": [root],
            "nodes": self.nodes,
        }
        if self.assets:
            doc["assets"] = self.assets
        OUT.mkdir(parents=True, exist_ok=True)
        (OUT / f"{self.doc_id}.json").write_text(json.dumps(doc, indent=2) + "\n")

    # --- WFF helpers -------------------------------------------------------------------------

    def scene(self, content, face=(), clock="DIGITAL", background="#ff000000"):
        slots = {"content": list(content)}
        if face:
            slots["face"] = list(face)
        return self.node(
            "wff/scene",
            "scene",
            slots,
            width=450,
            height=450,
            clipShape="CIRCLE",
            backgroundColor=background,
            clockType=clock,
            previewTime="10:08:32",
            wffVersion=4,
        )

    def disc(self, cx, cy, r, fill=None, stroke=None, width=None, variants=(), _id=None):
        return self.node(
            "wff/part-draw",
            _id,
            {"variants": list(variants)},
            shape="ellipse",
            x=cx - r,
            y=cy - r,
            width=2 * r,
            height=2 * r,
            fillColor=fill,
            strokeColor=stroke,
            strokeWidth=width,
        )

    def rect(self, x, y, w, h, fill, radius=None, variants=(), _id=None, **more):
        return self.node(
            "wff/part-draw",
            _id,
            {"variants": list(variants)},
            shape="round-rectangle" if radius else "rectangle",
            x=x,
            y=y,
            width=w,
            height=h,
            fillColor=fill,
            cornerRadiusX=radius,
            cornerRadiusY=radius,
            **more,
        )

    def arc(self, cx, cy, r, start, end, color, width, fill_with=None, variants=(), _id=None):
        """A ring arc of radius r about (cx, cy), in its parent's px; filled live by fill_with."""
        extra = list(variants)
        if fill_with:
            extra.insert(0, self.node("wff/transform", fillWith=fill_with))
        box = 2 * r
        return self.node(
            "wff/part-draw",
            _id,
            {"variants": extra},
            shape="arc",
            x=cx - r,
            y=cy - r,
            width=box,
            height=box,
            centerX=r,
            centerY=r,
            shapeWidth=box,
            shapeHeight=box,
            startAngle=start,
            endAngle=end,
            strokeColor=color,
            strokeWidth=width,
        )

    def text(self, x, y, w, h, text, size, color, params=None, align="CENTER", variants=(),
             family=None, _id=None):
        return self.node(
            "wff/part-text",
            _id,
            {"variants": list(variants)},
            text=text,
            parameters=params,
            x=x,
            y=y,
            width=w,
            height=h,
            fontSize=size,
            color=color,
            align=align,
            family=family,
        )

    def time(self, x, y, w, h, fmt, size, color, variants=(), align="CENTER", text_variants=()):
        t = self.node("wff/time-text", None, {"variants": list(text_variants)}, format=fmt,
                      hourFormat="24", align=align, fontSize=size, color=color)
        return self.node("wff/digital-clock", None, {"texts": [t], "variants": list(variants)},
                         x=x, y=y, width=w, height=h)

    def variant(self, target, value):
        return self.node("wff/variant", mode="AMBIENT", target=target, value=str(value))

    def group(self, content, angle=None, variants=(), _id=None, x=0, y=0, w=450, h=450, **more):
        return self.node(
            "wff/group",
            _id,
            {"content": list(content), "variants": list(variants)},
            x=x,
            y=y,
            width=w,
            height=h,
            pivotX=0.5,
            pivotY=0.5,
            angle=angle,
            **more,
        )

    def hand(self, preset, w, length, color, tail=0, radius=None, variants=()):
        """A bar from the centre, turned by a rotateWith preset."""
        left = C - w // 2 if w % 2 == 0 else C - w / 2
        body = self.rect(left, C - length, w, length + tail, color, radius=radius)
        turn = self.node("wff/transform", target="angle", rotateWith=preset)
        return self.group([turn, body], variants=variants)

    def slot(self, slot_id, x, y, w, h, types, layouts, provider=None, provider_type=None,
             bounds="OVAL"):
        return self.node(
            "wff/complication-slot",
            None,
            {"variants": list(layouts)},
            slotId=slot_id,
            supportedTypes=types,
            x=x,
            y=y,
            width=w,
            height=h,
            boundsType=bounds,
            defaultSystemProvider=provider,
            defaultSystemProviderType=provider_type or types.split()[0],
        )

    def layout(self, kind, content):
        return self.node("wff/complication", None, {"content": list(content)}, type=kind)

    def configurations(self, *content):
        return self.node("wff/user-configurations", "configurations", {"content": list(content)})


def values(doc_id, *renders):
    """The named values a host would set for each render of a design: designs/<id>.values.json."""
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / f"{doc_id}.values.json").write_text(json.dumps({"renders": list(renders)}, indent=2)
                                               + "\n")


def slot_values(slot_id, text=None, title=None, value=None, low=None, high=None, target=None):
    name = f"watchface.complication.{slot_id}."
    out = {}
    for field, v in [("text", text), ("title", title), ("value", value), ("min", low),
                     ("max", high), ("target", target)]:
        if v is not None:
            out[name + field] = v
    return out


ACTIVITY = {"watchface.steps": 7240, "watchface.steps.goal": 10000, "watchface.battery": 64}


# --- The faces ---------------------------------------------------------------------------------


def track():
    """Track: stacked hours and minutes framed by a perimeter steps ring and a battery ring."""
    d = Design("track-steps", "Track-style steps ring")
    content = [
        d.disc(C, C, 225, fill="#ff0b0f0c"),
        d.arc(C, C, 211, 0, 360, "#ff1d2b21", 18),
        d.arc(C, C, 211, 0, 360, "#ff8bd88f", 18, fill_with="steps-goal", _id="steps-ring"),
        d.arc(C, C, 191, 0, 360, "#ff22261d", 6),
        d.arc(C, C, 191, 0, 360, "#ffffd166", 6, fill_with="battery", _id="battery-ring"),
        d.text(125, 70, 200, 40, "%s %d", 26, "#ff9fb3a3", "[DAY_OF_WEEK_S]\n[DAY]"),
        d.time(0, 105, 450, 125, "HH", 132, "#ffffffff"),
        d.time(0, 215, 450, 125, "mm", 132, "#ff8bd88f"),
        d.text(125, 340, 200, 40, "%d steps", 24, "#ffcfd8d1", "[STEP_COUNT]"),
    ]
    d.write(d.scene(content))
    values(d.doc_id, {"values": ACTIVITY})


def ring_slot(d, slot_id, cx, cy, r, color, text_size=24, title=True, fill_with="ranged-value"):
    """A circular RANGED_VALUE slot: a disc, a track, an arc filled by the value, and its text."""
    x, y, size = cx - r, cy - r, 2 * r
    body = [
        d.disc(r, r, r, fill="#ff1a1d24"),
        d.arc(r, r, r - 6, 20, 340, "#ff2c313b", 7),
        d.arc(r, r, r - 6, 20, 340, color, 7, fill_with=fill_with),
        d.text(0, r - 19 if title else r - 15, size, 30, "%s", text_size, "#ffffffff",
               "[COMPLICATION.TEXT]"),
    ]
    if title:
        body.append(d.text(0, r + 7, size, 18, "%s", 12, "#ff9aa3b2", "[COMPLICATION.TITLE]"))
    kinds = "RANGED_VALUE" if fill_with == "ranged-value" else "GOAL_PROGRESS"
    return d.slot(slot_id, x, y, size, size, kinds, [d.layout(kinds, body)])


def quadrant_slot(d, slot_id, quadrant, color, fill_with="ranged-value"):
    """A ring slot over one quarter of the rim: an arc of the perimeter, filled by its value."""
    qx, qy = [(225, 0), (225, 225), (0, 225), (0, 0)][quadrant]
    start = quadrant * 90 + 6
    end = start + 78
    body = [
        d.arc(C - qx, C - qy, 213, start, end, "#ff23272f", 12),
        d.arc(C - qx, C - qy, 213, start, end, color, 12, fill_with=fill_with),
    ]
    kind = "RANGED_VALUE" if fill_with == "ranged-value" else "GOAL_PROGRESS"
    return d.slot(slot_id, qx, qy, 225, 225, kind, [d.layout(kind, body)], bounds="RECTANGLE")


def active():
    """Active: a dense digital face, five circular ring slots and four rim ring slots."""
    d = Design("active-rings", "Active-style ring complications")
    content = [
        quadrant_slot(d, 10, 0, "#ff7ab8ff"),
        quadrant_slot(d, 11, 1, "#ffff8a80"),
        quadrant_slot(d, 12, 2, "#ffffd180"),
        quadrant_slot(d, 13, 3, "#ffa5d6a7"),
        ring_slot(d, 1, 160, 105, 38, "#ffff8a80", 20, False),
        ring_slot(d, 2, 290, 105, 38, "#ff7ab8ff", 20, False),
        d.time(0, 150, 450, 110, "HH:mm", 104, "#ffffffff"),
        d.text(125, 252, 200, 32, "%s %d %s", 22, "#ffaeb6c2",
               "[DAY_OF_WEEK_S]\n[DAY]\n[MONTH_S]"),
        ring_slot(d, 3, 135, 330, 40, "#ffffd180", 20),
        ring_slot(d, 4, 225, 352, 40, "#ffa5d6a7", 20),
        ring_slot(d, 5, 315, 330, 40, "#ffce93d8", 20),
    ]
    d.write(d.scene(content))
    v = dict(ACTIVITY)
    for slot_id, value in [(10, 34), (11, 62), (12, 85), (13, 48)]:
        v.update(slot_values(slot_id, value=value, low=0, high=100))
    v.update(slot_values(1, "72", value=72, low=40, high=180))
    v.update(slot_values(2, "6.2k", value=62, low=0, high=100))
    v.update(slot_values(3, "64%", "BATT", 64, 0, 100))
    v.update(slot_values(4, "21°", "TEMP", 21, -10, 40))
    v.update(slot_values(5, "3/8", "CUPS", 3, 0, 8))
    values(d.doc_id, {"values": v})


def field():
    """Field: an analog dial with five-minute markers and four rim arcs."""
    d = Design("field-arcs", "Field-style analog with arcs")
    content = [d.disc(C, C, 225, fill="#ff14171a")]
    for i in range(60):
        if i % 5 == 0:
            mark = d.rect(C - 4, 34, 8, 26, "#ffe8e4da", radius=3)
        else:
            mark = d.rect(C - 1, 34, 2, 9, "#ff5f646b")
        content.append(d.group([mark], angle=i * 6))
    numerals = {0: "12", 3: "3", 6: "6", 9: "9"}
    for hour, label in numerals.items():
        a = math.radians(hour * 30)
        x, y = C + 140 * math.sin(a), C - 140 * math.cos(a)
        content.append(d.text(round(x) - 35, round(y) - 24, 70, 48, label, 40, "#ffe8e4da"))
    content += [
        quadrant_slot(d, 10, 0, "#ffffb74d", "goal-progress"),
        quadrant_slot(d, 11, 1, "#ff4fc3f7"),
        quadrant_slot(d, 12, 2, "#ffaed581", "goal-progress"),
        quadrant_slot(d, 13, 3, "#fff48fb1"),
        ring_slot(d, 1, 135, 225, 34, "#ff4fc3f7", 18, False),
        ring_slot(d, 2, 315, 225, 34, "#ffffb74d", 18, False),
        d.hand("hour", 14, 110, "#ffe8e4da", tail=16, radius=7),
        d.hand("minute", 10, 165, "#ffe8e4da", tail=16, radius=5),
        d.hand("second-sweep", 4, 180, "#ffff7043", tail=30),
        d.disc(C, C, 9, fill="#ffff7043"),
    ]
    d.write(d.scene(content, clock="ANALOG"))
    v = dict(ACTIVITY)
    v.update(slot_values(10, value=7240, target=10000))
    v.update(slot_values(11, value=40, low=0, high=100))
    v.update(slot_values(12, value=18, target=30))
    v.update(slot_values(13, value=75, low=0, high=100))
    v.update(slot_values(1, "72", value=72, low=40, high=180))
    v.update(slot_values(2, "21°", value=21, low=-10, high=40))
    values(d.doc_id, {"values": v})


def concentric_rc():
    """Concentric: hour, minute and second numeral rings turning past a reading pill at three."""
    d = Design("concentric-rings", "Concentric-style turning rings", remote=True)
    seconds = ",".join(f"{s:02d}" if s % 5 == 0 else "" for s in range(60))
    minutes = ",".join(f"{m:02d}" if m % 5 == 0 else "" for m in range(60))
    hours = ",".join(str(h) for h in [12] + list(range(1, 12)))
    content = [
        d.disc(C, C, 225, fill="#ff0c0e13"),
        d.rect(250, 201, 196, 48, "#ff2a3550", radius=24, _id="reading-pill"),
        d.node("rc/scale", divisions=60, radius=222, length=7, width=2, majorEvery=5,
               majorLength=12, majorWidth=3, color="#ff3d4557", majorColor="#ff8792a8",
               startAngle=90, rotation="seconds", rotationSweep=-360),
        d.node("rc/scale-labels", labels=seconds, radius=196, fontSize=20, color="#ffaab4c8",
               startAngle=90, orientation="upright", rotation="seconds", rotationSweep=-360),
        d.disc(C, C, 172, stroke="#ff222838", width=2),
        d.node("rc/scale", divisions=60, radius=168, length=6, width=2, majorEvery=5,
               majorLength=10, majorWidth=3, color="#ff3d4557", majorColor="#ffc5cde0",
               startAngle=90, rotation="minuteOfHour", rotationSweep=-360),
        d.node("rc/scale-labels", labels=minutes, radius=142, fontSize=26, color="#ffe6ebf5",
               startAngle=90, orientation="upright", rotation="minuteOfHour",
               rotationSweep=-360),
        d.disc(C, C, 116, stroke="#ff222838", width=2),
        d.node("rc/scale-labels", labels=hours, radius=86, fontSize=36, color="#ffffffff",
               startAngle=90, orientation="upright", rotation="hour", rotationSweep=-360),
        d.disc(C, C, 40, fill="#ff1a2030"),
        d.text(185, 210, 80, 30, "%s", 20, "#ff8fa3d6", "[DAY_OF_WEEK_S]"),
    ]
    d.write(d.scene(content, clock="DIGITAL"))


def concentric_wff():
    """The same reading in plain WFF: rings turned by custom transforms, numerals kept upright."""
    d = Design("concentric-wff", "Concentric-style rings in WFF transforms")
    hour = "([HOUR_0_11] + [MINUTE] / 60) * 30"
    minute = "([MINUTE] + [SECOND] / 60) * 6"

    def ring(labels, step, r, size, color, turn):
        numerals = []
        for i, label in enumerate(labels):
            base = 90 + i * step
            upright = d.node("wff/transform", target="angle", rotateWith="custom",
                             value=f"{turn} - {base}")
            text = d.node(
                "wff/part-text",
                None,
                {"variants": [upright]},
                text=label,
                x=C - 30,
                y=C - r - 22,
                width=60,
                height=44,
                fontSize=size,
                color=color,
                align="CENTER",
                pivotX=0.5,
                pivotY=0.5,
                angle=-base,
            )
            numerals.append(d.group([text], angle=base))
        spin = d.node("wff/transform", target="angle", rotateWith="custom", value=f"-{turn}")
        return d.group([spin] + numerals)

    content = [
        d.disc(C, C, 225, fill="#ff0d0f14"),
        d.rect(262, 199, 186, 52, "#ff3b2a4d", radius=26),
        ring([f"{m:02d}" for m in range(0, 60, 5)], 30, 178, 30, "#ffd9cbe8", minute),
        d.disc(C, C, 140, stroke="#ff272033", width=2),
        ring([str(h) for h in [12] + list(range(1, 12))], 30, 100, 42, "#ffffffff", hour),
        d.disc(C, C, 52, fill="#ff1c1726"),
        d.text(185, 205, 80, 40, "%02d", 30, "#ffc792ea", "[SECOND]"),
    ]
    d.write(d.scene(content))


def colourform():
    """Pride/Colourform: a sweep-gradient ring of colour round a radial-gradient centre."""
    d = Design("colourform-gradients", "Colourform-style gradients")

    def painted(shape_props, fill_color, gradient):
        fill = d.node("wff/fill", None, {"content": [gradient]}, color=fill_color)
        shape = d.node("wff/shape", None, {"content": [fill]}, **shape_props)
        return d.node("wff/part-draw", None, {"content": [shape]}, shape="none", x=0, y=0,
                      width=450, height=450)

    sweep = d.node(
        "wff/sweep-gradient",
        centerX=225,
        centerY=225,
        startAngle=0,
        endAngle=360,
        colors="#ffff6b6b #ffffb347 #fffff275 #ff7be495 #ff5ec8ff #ffa98bff #ffff7ac8 #ffff6b6b",
        positions="0 0.14 0.28 0.43 0.57 0.71 0.86 1",
    )
    glow = d.node(
        "wff/radial-gradient",
        centerX=225,
        centerY=200,
        radius=170,
        colors="#ff2c2547 #ff15121f #ff0a0910",
        positions="0 0.6 1",
    )
    sheen = d.node(
        "wff/linear-gradient",
        startX=0,
        startY=0,
        endX=450,
        endY=450,
        colors="#33ffffff #00ffffff #22000000",
        positions="0 0.5 1",
    )
    content = [
        painted({"shape": "ellipse", "x": 0, "y": 0, "width": 450, "height": 450}, "#ffa98bff",
                sweep),
        painted({"shape": "ellipse", "x": 0, "y": 0, "width": 450, "height": 450}, "#00000000",
                sheen),
        painted({"shape": "ellipse", "x": 70, "y": 70, "width": 310, "height": 310}, "#ff15121f",
                glow),
        d.text(125, 128, 200, 36, "%s %d", 26, "#ffcfc6ff", "[DAY_OF_WEEK_S]\n[DAY]"),
        d.time(0, 160, 450, 120, "HH:mm", 106, "#ffffffff"),
    ]
    for slot_id, (cx, cy) in enumerate([(225, 38 + 0), (412, 225), (225, 412), (38, 225)]):
        r = 30
        body = [
            d.disc(r, r, r, fill="#e6111018"),
            d.text(0, r - 14, 2 * r, 28, "%s", 20, "#ffffffff", "[COMPLICATION.TEXT]"),
        ]
        content.append(d.slot(slot_id + 1, cx - r, cy - r, 2 * r, 2 * r, "SHORT_TEXT",
                              [d.layout("SHORT_TEXT", body)]))
    content.append(d.text(125, 290, 200, 30, "%d%%", 22, "#ffbdb3e6", "[BATTERY_PERCENT]"))
    d.write(d.scene(content))
    v = dict(ACTIVITY)
    for slot_id, text in [(1, "72"), (2, "21°"), (3, "6.2k"), (4, "18")]:
        v.update(slot_values(slot_id, text))
    values(d.doc_id, {"values": v})


def prime():
    """Prime: the time spelt out in words, the date above, one pill complication below."""
    d = Design("prime-words", "Prime-style time in words", remote=True)
    pill = [
        d.rect(0, 0, 170, 50, "#ff1f2933", radius=25),
        d.text(0, 10, 170, 30, "%s", 24, "#ffffffff", "[COMPLICATION.TEXT]"),
    ]
    content = [
        d.text(105, 62, 240, 34, "%s %d %s", 24, "#ffffb86c",
               "[DAY_OF_WEEK_S]\n[DAY]\n[MONTH_S]"),
        d.node("rc/time-words", x=40, y=100, width=370, height=250, fontSize=62,
               color="#ffffffff", align="center", exact=False, stacked=True, case="lower"),
        d.slot(1, 140, 350, 170, 50, "SHORT_TEXT", [d.layout("SHORT_TEXT", pill)],
               bounds="ROUND_RECTANGLE"),
    ]
    d.write(d.scene(content))
    values(d.doc_id, {"values": slot_values(1, "72 bpm")})


def expedition():
    """Expedition: an outdoor analog with a seconds ring, four rim arcs and a 24-hour GMT hand."""
    d = Design("expedition-gmt", "Expedition-style GMT and seconds ring", remote=True)
    content = [
        d.disc(C, C, 225, fill="#ff101511"),
        d.node("rc/arc", value="seconds", radius=216, strokeWidth=10, segments=60, gap=2.2,
               roundCap=False, color="#ffffa040", trackColor="#ff222a24"),
    ]
    arcs = [("steps", "#ff9ccc65"), ("battery", "#ff4fc3f7"), ("activeMinutes", "#ffffd54f"),
            ("calories", "#ffff8a65")]
    for i, (value, color) in enumerate(arcs):
        content.append(d.node("rc/arc", value=value, radius=193, strokeWidth=10,
                              startAngle=i * 90 + 8, sweepAngle=74, color=color,
                              trackColor="#ff263028"))
    content += [
        d.node("rc/scale", divisions=24, radius=178, length=6, width=2, majorEvery=2,
               majorLength=10, majorWidth=3, color="#ff55605a", majorColor="#ffb7c4b9"),
        d.node("rc/scale-labels", labels=",".join(str(h) for h in [24] + list(range(2, 24, 2))),
               radius=152, fontSize=17, color="#ff9fae9f"),
        d.text(160, 112, 130, 30, "GMT +5:30", 18, "#ffffa040"),
        d.text(90, 205, 90, 40, "%d", 30, "#ffff8a80", "[HEART_RATE]"),
        d.text(90, 240, 90, 24, "BPM", 15, "#ff8b968c"),
        d.text(270, 205, 90, 40, "%d°", 30, "#ffe6efe6", "[WEATHER.TEMPERATURE]"),
        d.text(270, 240, 90, 24, "%d%% RAIN", 15, "#ff8b968c",
               "[WEATHER.CHANCE_OF_PRECIPITATION]"),
        d.text(175, 300, 100, 34, "%s %d", 22, "#ffe6efe6", "[DAY_OF_WEEK_S]\n[DAY]"),
        d.node("rc/pointer", value="day@+5:30", style="arrow", length=150, width=9,
               color="#ffffa040"),
        d.node("rc/styled-hands", style="sword", hourLength=100, minuteLength=150, handWidth=14,
               color="#ffeef3ee", lumeColor="#ffc8f5c0", shadow=True),
        d.node("rc/styled-seconds-hand", style="lollipop", length=170, tail=30,
               color="#ffffa040", sweep=True),
        d.node("rc/hand-cap", radius=9, color="#ffeef3ee", jewel="#ffffa040"),
    ]
    d.write(d.scene(content, clock="ANALOG"))
    values(d.doc_id, {"values": dict(ACTIVITY, **{"watchface.activeMinutes": 22,
                                                  "watchface.activeMinutes.goal": 30,
                                                  "watchface.calories": 1650,
                                                  "watchface.calories.goal": 2400})})


def chronograph():
    """Chronograph: a tachymeter, three registers and a working stopwatch on two pushers."""
    d = Design("chronograph-stopwatch", "Chronograph with a working stopwatch", remote=True)
    content = [
        d.disc(C, C, 225, fill="#ff15171b"),
        d.node("rc/tachymeter", radius=224, scaleWidth=30, color="#ffe9e5da",
               ringColor="#ff0c0d10"),
        d.node("rc/scale", divisions=240, radius=190, length=5, width=1, majorEvery=4,
               majorLength=10, majorWidth=2, color="#ff6d717a", majorColor="#ffd8d4c8"),
        d.node("rc/hour-indices", style="baton", radius=176, length=26, indexWidth=7,
               color="#ffd8d4c8", skip="3,6,9"),
        d.node("rc/subdial", kind="small-seconds", centerX=130, centerY=225, radius=50,
               color="#ff0f1013", scaleColor="#ffbdb8aa", handColor="#ffd8d4c8"),
        d.node("rc/subdial", kind="minutes", centerX=320, centerY=225, radius=50,
               color="#ff0f1013", scaleColor="#ffbdb8aa", handColor="#00000000"),
        d.node("rc/pointer", value="stopwatch.minutes", centerX=320, centerY=225, length=42,
               tail=8, width=4, color="#ffff5a3c"),
        d.node("rc/subdial", kind="hours", centerX=225, centerY=320, radius=50,
               color="#ff0f1013", scaleColor="#ffbdb8aa", handColor="#00000000"),
        d.node("rc/pointer", value="stopwatch.hours", centerX=225, centerY=320, length=42,
               tail=8, width=4, color="#ffff5a3c"),
        d.node("rc/value-text", value="stopwatch.elapsed", x=165, y=118, width=120, height=30,
               fontSize=22, color="#ffff5a3c", decimals=1, suffix=" s"),
        d.node("rc/stopwatch-control", action="toggle", x=318, y=82, width=50, height=50,
               color="#33ffffff", runningColor="#ffff5a3c"),
        d.node("rc/stopwatch-control", action="reset", x=318, y=318, width=50, height=50,
               color="#22ffffff", runningColor="none"),
        d.node("rc/styled-hands", style="baton", hourLength=105, minuteLength=165, handWidth=12,
               color="#ffeceae4", lumeColor="#ffeceae4", shadow=True),
        d.node("rc/pointer", value="stopwatch.seconds", length=195, tail=35, width=3,
               color="#ffff5a3c"),
        d.node("rc/hand-cap", radius=8, color="#ffff5a3c", jewel="none"),
    ]
    d.write(d.scene(content, clock="ANALOG"))
    # A tap on the start pusher: the stopwatch runs (its ring lights) from the frozen clock.
    values(d.doc_id, {"suffix": ""}, {"suffix": "-running", "clicks": [[343, 107]],
                                          "elapse": 754000})


def modular():
    """Modular: day and date over the time, three large slots on Expressive cookie shapes."""
    d = Design("modular-cookies", "Modular-style cookie slots", remote=True)
    shapes = [
        (112, 318, dict(sides=9, innerRadius=0.86, rounding=1.0), "#ffc9b8ff", "#ff2a1f4d"),
        (225, 335, dict(sides=6, innerRadius=0.78, rounding=1.0, rotation=30), "#ffffc4d6",
         "#ff4d1f2e"),
        (338, 318, dict(sides=12, innerRadius=0.9, rounding=1.0), "#ffb5ecd2", "#ff15402c"),
    ]
    content = [
        d.text(105, 58, 240, 40, "%s %d", 30, "#ffd6cfe6", "[DAY_OF_WEEK_F]\n[DAY]"),
        d.time(0, 95, 450, 140, "HH:mm", 128, "#fff4f0ff"),
    ]
    for slot_id, (cx, cy, shape, fill, ink) in enumerate(shapes, start=1):
        content.append(d.node("rc/polygon", centerX=cx, centerY=cy, radius=52, color=fill,
                              strokeColor="none", **shape))
        r = 44
        body = [
            d.text(0, r - 26, 2 * r, 36, "%s", 30, ink, "[COMPLICATION.TEXT]"),
            d.text(0, r + 8, 2 * r, 22, "%s", 15, ink, "[COMPLICATION.TITLE]"),
        ]
        content.append(d.slot(slot_id, cx - r, cy - r, 2 * r, 2 * r, "SHORT_TEXT",
                              [d.layout("SHORT_TEXT", body)]))
    d.write(d.scene(content, background="#ff0f0d14"))
    v = {}
    for slot_id, text, title in [(1, "72", "BPM"), (2, "64%", "BATT"), (3, "21°", "SUNNY")]:
        v.update(slot_values(slot_id, text, title))
    values(d.doc_id, {"values": v})


def weave():
    """Weave: counter-rotating rings of woven capsules round the time, two glowing orbs."""
    d = Design("weave-mesh", "Weave-style woven mesh", remote=True)

    def orb(cx, cy, r, inner, outer, slot_id):
        glow = d.node("wff/radial-gradient", centerX=cx, centerY=cy, radius=r,
                      colors=f"{inner} {outer} #00000000", positions="0 0.55 1")
        fill = d.node("wff/fill", None, {"content": [glow]}, color=outer)
        shape = d.node("wff/shape", None, {"content": [fill]}, shape="ellipse", x=cx - r,
                       y=cy - r, width=2 * r, height=2 * r)
        part = d.node("wff/part-draw", None, {"content": [shape]}, shape="none", x=0, y=0,
                      width=450, height=450)
        body = [d.text(0, 12, 56, 28, "%s", 17, "#ffffffff", "[COMPLICATION.TEXT]")]
        slot = d.slot(slot_id, cx - 28, cy - 26, 56, 52, "SHORT_TEXT",
                      [d.layout("SHORT_TEXT", body)])
        return [part, slot]

    content = [
        # Two sets of capsules crossing at ±40°, turning opposite ways: a woven band.
        d.node("rc/repeat", shape="capsule", count=36, radius=188, shapeWidth=9, shapeLength=58,
               tilt=40, color="#ff2f4688", rotation="seconds", rotationSweep=60),
        d.node("rc/repeat", shape="capsule", count=36, radius=188, shapeWidth=9, shapeLength=58,
               tilt=-40, color="#ff6b83db", rotation="seconds", rotationSweep=-60),
        d.node("rc/repeat", shape="capsule", count=28, radius=140, shapeWidth=7, shapeLength=40,
               tilt=40, color="#ff24356a", rotation="minuteOfHour", rotationSweep=-360),
        d.node("rc/repeat", shape="capsule", count=28, radius=140, shapeWidth=7, shapeLength=40,
               tilt=-40, color="#ff4a5fa8", rotation="minuteOfHour", rotationSweep=360),
        d.disc(C, C, 112, fill="#ff070910"),
    ]
    content += orb(185, 290, 26, "#ffa7c4ff", "#663b5bd9", 1)
    content += orb(265, 290, 26, "#ffffb3e0", "#66c23d8a", 2)
    content += [
        d.time(0, 170, 450, 90, "HH:mm", 74, "#fff2f4ff"),
        d.text(150, 145, 150, 30, "%s %d", 20, "#ff9fb2e6", "[DAY_OF_WEEK_S]\n[DAY]"),
    ]
    d.write(d.scene(content, background="#ff05060a"))
    values(d.doc_id, {"values": dict(slot_values(1, "72"), **slot_values(2, "64%"))})


def large_scale():
    """Large Scale: a huge time with today's weather under it."""
    d = Design("large-scale-weather", "Large Scale-style weather")
    content = [
        d.text(105, 60, 240, 36, "%s %d", 26, "#ffb0bec5", "[DAY_OF_WEEK_S]\n[DAY]"),
        d.time(0, 100, 450, 160, "HH:mm", 138, "#ffffffff"),
        d.text(60, 270, 150, 80, "%d°", 72, "#ffffcc80", "[WEATHER.TEMPERATURE]", align="END"),
        d.text(225, 280, 180, 32, "%s", 24, "#ffe0e0e0", "[WEATHER.CONDITION_NAME]",
               align="START"),
        d.text(225, 312, 180, 30, "H %d°  L %d°", 22, "#ff90a4ae",
               "[WEATHER.DAY_TEMPERATURE_HIGH]\n[WEATHER.DAY_TEMPERATURE_LOW]", align="START"),
        d.text(125, 360, 200, 30, "%d%% rain", 20, "#ff81d4fa",
               "[WEATHER.CHANCE_OF_PRECIPITATION]"),
    ]
    d.write(d.scene(content))
    values(d.doc_id, {"values": {"watchface.weather.temperature": 18,
                                 "watchface.weather.conditionName": "Partly cloudy",
                                 "watchface.weather.dayTemperatureHigh": 21,
                                 "watchface.weather.dayTemperatureLow": 12,
                                 "watchface.weather.chanceOfPrecipitation": 20}})


def themes():
    """A colour theme, live: the dial, scale, steps ring and seconds hand follow one setting."""
    d = Design("theme-configuration", "Live colour theme")
    options = [
        ("sage", "Sage", "#ffa5d6a7 #ff17261b #ff6f9a72"),
        ("coral", "Coral", "#ffff8a65 #ff2a1812 #ffb5634a"),
        ("iris", "Iris", "#ffb39ddb #ff1b1729 #ff7c6aa8"),
    ]
    option_ids = [d.node("wff/color-option", f"theme-{i}", id=i, displayName=name, colors=c)
                  for i, name, c in options]
    theme = d.node("wff/color-configuration", "theme", {"options": option_ids}, id="theme",
                   displayName="Colour theme", defaultValue="sage")
    accent, dial, muted = ("[CONFIGURATION.theme.0]", "[CONFIGURATION.theme.1]",
                           "[CONFIGURATION.theme.2]")
    content = [
        d.disc(C, C, 225, fill=dial, _id="dial"),
        d.arc(C, C, 212, 0, 360, "#22ffffff", 12),
        d.arc(C, C, 212, 0, 360, accent, 12, fill_with="steps-goal", _id="steps-ring"),
    ]
    for i in range(12):
        content.append(d.group([d.rect(C - 5, 40, 10, 34 if i % 3 == 0 else 20, accent if i % 3
                                       == 0 else muted, radius=4)], angle=i * 30))
    content += [
        d.text(125, 290, 200, 36, "%s %d", 24, accent, "[DAY_OF_WEEK_S]\n[DAY]"),
        d.hand("hour", 16, 105, "#fff5f5f5", tail=14, radius=8),
        d.hand("minute", 11, 160, "#fff5f5f5", tail=14, radius=5),
        d.hand("second-ticking", 4, 175, accent, tail=30),
        d.disc(C, C, 10, fill=accent),
    ]
    d.write(d.scene(content, face=[d.configurations(theme)], clock="ANALOG"))
    values(d.doc_id, {"values": ACTIVITY},
           {"suffix": "-coral", "values": dict(ACTIVITY, **{"watchface.config.theme": 1})},
           {"suffix": "-iris", "values": dict(ACTIVITY, **{"watchface.config.theme": 2})})


def ambient():
    """An ambient variant beyond hiding: colours, a stroke width and a dimming alpha switch."""
    d = Design("ambient-variants", "Ambient restyling")
    content = [
        d.disc(C, C, 225, fill="#ff0f2a3d", variants=[d.variant("fillColor", "#ff000000")]),
        d.arc(C, C, 208, 0, 360, "#ff1d4560", 16,
              variants=[d.variant("strokeColor", "#ff262626"), d.variant("strokeWidth", 3)]),
        d.arc(C, C, 208, 0, 360, "#ff4dd0e1", 16, fill_with="steps-goal",
              variants=[d.variant("strokeColor", "#ff7a7a7a"), d.variant("strokeWidth", 3)]),
        d.text(125, 95, 200, 36, "%s %d", 26, "#ffffcc80", "[DAY_OF_WEEK_S]\n[DAY]",
               variants=[d.variant("color", "#ff8c8c8c")]),
        d.time(0, 140, 450, 140, "HH:mm", 120, "#ffffffff",
               text_variants=[d.variant("color", "#ffd0d0d0")]),
        d.text(165, 280, 120, 50, "%02d", 40, "#ff4dd0e1", "[SECOND]",
               variants=[d.variant("alpha", 0)]),
        d.rect(150, 340, 150, 44, "#ff164a63", radius=22,
               variants=[d.variant("alpha", 90)]),
        d.text(150, 346, 150, 32, "%d steps", 22, "#ffe0f7fa", "[STEP_COUNT]",
               variants=[d.variant("color", "#ffb0b0b0")]),
    ]
    d.write(d.scene(content))
    values(d.doc_id, {"values": ACTIVITY},
           {"suffix": "-ambient", "values": dict(ACTIVITY, **{"watchface.ambient": 1})})


def photos():
    """Photos: the wearer's album behind a digital time, a scrim for legibility."""
    d = Design("photos-album", "Photos face")
    album = d.node("wff/photos-configuration", "album", id="album", configType="MULTIPLE",
                   displayName="Photos")
    photo = d.node("wff/photos", source="[CONFIGURATION.album]",
                   defaultImageResource="photo_default", change="TAP", width=450, height=450)
    image = d.node("wff/part-image", "photo", {"variants": [photo]}, x=0, y=0, width=450,
                   height=450)
    scrim = d.node("wff/linear-gradient", startX=0, startY=180, endX=0, endY=450,
                   colors="#00000000 #b3000000 #e6000000", positions="0 0.6 1")
    fill = d.node("wff/fill", None, {"content": [scrim]}, color="#80000000")
    shape = d.node("wff/shape", None, {"content": [fill]}, shape="rectangle", x=0, y=0,
                   width=450, height=450)
    content = [
        image,
        d.node("wff/part-draw", None, {"content": [shape]}, shape="none", x=0, y=0, width=450,
               height=450),
        d.text(125, 230, 200, 32, "%s %d %s", 22, "#ffffffff",
               "[DAY_OF_WEEK_S]\n[DAY]\n[MONTH_S]"),
        d.time(0, 255, 450, 120, "HH:mm", 104, "#ffffffff"),
        d.text(125, 370, 200, 30, "%d%%", 20, "#ffe0e0e0", "[BATTERY_PERCENT]"),
    ]
    d.write(d.scene(content, face=[d.configurations(album)]))


RANGED_FRACTION = ("clamp(([COMPLICATION.RANGED_VALUE_VALUE] - [COMPLICATION.RANGED_VALUE_MIN]) / "
                   "([COMPLICATION.RANGED_VALUE_MAX] - [COMPLICATION.RANGED_VALUE_MIN]), 0, 1)")


def polar(angle, r):
    """The point at WFF angle (degrees, 0 at twelve, clockwise) and radius r about the centre."""
    a = math.radians(angle)
    return C + r * math.sin(a), C - r * math.cos(a)


def font_asset(name):
    """A design asset binding for fonts/<name>.ttf: what a `family` of that name packs."""
    data = (FONTS / f"{name}.ttf").read_bytes()
    digest = "sha256:" + hashlib.sha256(data).hexdigest()
    return {"mediaType": "font/ttf", "contentDigest": digest,
            "source": {"type": "uploaded", "storageKey": digest}}


def curry():
    """Curry-style: an analog dial in Google Sans Flex, a coral digital block and four rim
    complications, one of them a band whose text runs along the rim."""
    d = Design("curry-rim-text", "Curry-style rim complications")
    font = "google_sans_flex_500"
    d.assets[font] = font_asset(font)
    coral, brown, cream = "#fff27858", "#ff46241a", "#ffe6e1da"
    numeral, minor = "#ffd6d1c8", "#ffc8c2bc"
    content = [d.disc(C, C, 225, fill="#ff000000")]

    def mark(r_out, length, width, color, angle):
        bar = d.rect(C - width / 2, C - r_out, width, length, color, radius=width / 2)
        return d.group([bar], angle=angle)

    # The minute track: rounded dashes, longer bars at the hours.
    for i in range(60):
        if i % 5 == 0:
            content.append(mark(195, 21.5, 3.8, cream, i * 6))
        else:
            content.append(mark(195, 6.5, 3.8, minor, i * 6))
    # Numerals 1-12, upright, in medium Google Sans Flex.
    for hour in range(1, 13):
        x, y = polar(hour * 30, 159)
        content.append(d.text(round(x) - 24, round(y) - 17, 48, 34, str(hour), 24, numeral,
                              family=font))
    # The inner seconds scale, from 10 to 50 (the digital block covers the rest): thick
    # rounded dashes, longer and brighter every five seconds, labelled inside the ring.
    for second in range(10, 51):
        if second % 5 == 0:
            content.append(mark(119, 14, 3.75, "#ff67635f", second * 6))
            x, y = polar(second * 6, 89)
            content.append(d.text(round(x) - 18, round(y) - 12, 36, 24, f"{second:02d}", 17,
                                  "#ff6b6864", family=font))
        else:
            content.append(mark(119, 5.6, 3.75, "#ff3a3836", second * 6))
    # The digital block: date, time with seconds and AM/PM, temperature.
    content += [
        d.text(110, 101, 230, 30, "%02d-%02d", 25.5, coral, "[MONTH]\n[DAY]", family=font),
        d.text(90, 127, 270, 30, "%d:%02d:%02d %s", 25.5, coral,
               "[HOUR_1_12]\n[MINUTE]\n[SECOND]\n[AMPM_STRING]", family=font),
        d.text(110, 154, 230, 30, "%d°", 25.5, coral, "[WEATHER.TEMPERATURE]", family=font),
    ]

    def rim(start, end, color, r=211, width=10.5, fill_with=None):
        """An arc on the rim with round ends, filled live when fill_with is set."""
        stroke = d.node("wff/stroke", color=color, thickness=width, wffExtras='{"cap":"ROUND"}')
        inner = [stroke]
        if fill_with:
            inner.append(d.node("wff/transform", fillWith=fill_with))
        shape = d.node("wff/shape", None, {"content": inner}, shape="arc", centerX=C, centerY=C,
                       width=2 * r, height=2 * r, startAngle=start, endAngle=end)
        return d.node("wff/part-draw", None, {"content": [shape]}, shape="none", x=0, y=0,
                      width=450, height=450)

    def along(text, params, angle, size, color, clockwise=True, align="CENTER", end=None):
        """Text written along the rim, centred on angle unless an end is given."""
        r = 211 + (0.39 if clockwise else 0.58) * size
        return d.node(
            "wff/part-text", None, text=text, parameters=params, x=0, y=0, width=450,
            height=450, fontSize=size, color=color, align=align, family=font,
            circleStartAngle=angle, circleEndAngle=angle if end is None else end,
            circleWidth=round(2 * r), circleHeight=round(2 * r),
            circleDirection=None if clockwise else "COUNTER_CLOCKWISE")

    def rim_arc(slot_id, start, end, track, value_at, icon, icon_at, clockwise=True):
        """A ranged-value arc on the rim: the track, the coral fill, a dark dot at the fill's
        end, and the value and an icon written along the rim past its start."""
        sweep = end - start
        dot = d.disc(C, C - 211, 3.2, fill="#ff000000")
        turn = d.node("wff/transform", target="angle", rotateWith="custom",
                      value=f"{start} + {sweep} * {RANGED_FRACTION}")
        body = [
            rim(start, end, track),
            rim(start, end, coral, fill_with="ranged-value"),
            d.group([turn, dot]),
            along("%s", "[COMPLICATION.TEXT]", value_at, 19, "#ffffffff", clockwise),
            along(icon, None, icon_at, 15, coral, clockwise),
        ]
        return d.slot(slot_id, 0, 0, 450, 450, "RANGED_VALUE",
                      [d.layout("RANGED_VALUE", body)], bounds="RECTANGLE")

    def rim_band(slot_id, start, end):
        """A short-text slot drawn as a dark band on the rim, its text written along it."""
        body = [
            rim(start, end, brown, r=212, width=28),
            along("☾", None, start + 19, 18, coral),
            along("%s", "[COMPLICATION.TEXT]", start + 26, 23, "#fff2eeea", align="START",
                  end=end),
        ]
        return d.slot(slot_id, 0, 0, 450, 450, "SHORT_TEXT", [d.layout("SHORT_TEXT", body)],
                      bounds="RECTANGLE")

    content += [
        rim_arc(1, 302, 344, brown, 294, "▮", 286),
        rim_arc(2, 210, 256, coral, 203, "♥\ufe0e", 195, clockwise=False),
        rim_arc(3, 120, 164, brown, 113, "✦", 106),
        rim_band(4, 12, 77),
        d.hand("hour", 12, 120, cream, radius=6),
        d.hand("minute", 7, 160, cream, radius=3.5),
        d.hand("second-sweep", 3, 145, coral, tail=16),
        d.disc(C, C, 5.5, fill="#ff000000", stroke=coral, width=2.5),
    ]
    d.write(d.scene(content, clock="ANALOG"))
    v = {"watchface.weather.temperature": 59}
    v.update(slot_values(1, "83", value=83, low=0, high=100))
    v.update(slot_values(2, "75", value=75, low=40, high=120))
    v.update(slot_values(3, "0", value=0, low=0, high=100))
    v.update(slot_values(4, "MON 61°"))
    values(d.doc_id, {"values": v})


if __name__ == "__main__":
    for make in [track, active, field, concentric_rc, concentric_wff, colourform, prime,
                 expedition, chronograph, modular, weave, large_scale, themes, ambient, photos,
                 curry]:
        make()
