# Google Pixel Watch faces, and whether the UI Builder catalogs can build them

Research note, 2026-12-18; updated 2026-12-19 with what this branch implemented and before/after renders.

> **About the images.** Every picture in this document is an **original recreation**: a design written for this
> repository in the spirit of a Pixel face (the same layout and data visualisation) with none of Google's artwork,
> branding or names. Google's own faces are not shown. Each design is a UI Builder document in
> [`pixel-faces/designs/`](pixel-faces/designs/) (written by
> [`pixel-faces/make_designs.py`](pixel-faces/make_designs.py)), played by `RemoteWatchFaceTree` and rc-players'
> CMP player at a frozen 10:08:32 on Thursday 18 December, with the named values a host would set (steps, battery,
> complication data) from the design's `.values.json`. **Before** is the player at `main` (869d990), where the gap
> existed; **after** is this branch. `PixelRecreationRenderTest` renders both:
>
> ```
> ./gradlew :watchface-remote:jvmTest --tests '*PixelRecreationRenderTest*' \
>   -Pwatchface.pixel.renders=docs/design/pixel-faces/after
> ```
>
> The player's notes for each design (what it drew approximately) are next to the PNGs as `<name>.notes.txt`.

## Read this first: how much is verified

- **Face facts.** These come from web search result summaries (Google support pages, 9to5Google, Android Police, Android
  Authority, Android Central, Droid-Life, PhoneArena, Technipages, the5krunner, WatchRanker, blog.google). The
  research session could not open those pages in full: the hosts are not on this environment's network allowlist.
  Every face fact is therefore tagged:
  - **[S]**: stated by the cited source, as seen in a search summary or snippet.
  - **[S-u]**: only from the unofficial WFF re-implementation `github.com/techgenius1/Pixel-Watchfaces`. It is a fan
    port, so treat it as a plausible description, not Google's spec.
  - **[S-c]**: the sources disagree.
  - **[I]**: inferred by me, not verified.
  - **[U]**: read from a screenshot the user supplied; the image itself is not in the repository.
- **Catalog facts.** These are verified from this repository: `ui-builder-catalog/ui-builder.json`,
  `ui-builder-catalog-remote/ui-builder.json` (its `wff/` builtins plus the `rc/` builtins),
  `watchface-remote/README.md`, `docs/design/watch-face-features.md`, and `watchface-remote/src/commonMain/`. The
  "now" facts are verified against this branch (commits 9e44766, 6c7097e, 5b8cc84, 8e6c191) and by the renders
  below; the "was" facts against `main` at 869d990.
- **No official per-face spec exists in what was found.** Google's help page
  (support.google.com/googlepixelwatch/answer/12662644) only describes how to change a face and edit its colours and
  complications. Slot counts and types below come from press coverage and are often approximate. Ambient-mode
  behaviour is almost entirely undocumented.
- **Names from the brief that could not be confirmed as Google faces:** Arcs (as a standalone face), Pixel Weather,
  Typograph, Sport, Minimal, Elements, Material, Elegant, Simple Digital, Infinity, Pulse, Pixel Bloom/Floral,
  Contour/Unfold, Horizon, Big Digit, and the Fitbit Exercise/Steps/Health faces. "Arcs" is a *layout option* of
  Field, Analog Arcs and Concentric. "Big Digit" is probably Big Time or Large Scale. These names are left out of the
  catalogue.

## What the catalogs can and cannot do (verified from the repo)

"Was" is `main` at 869d990, when this research was done; the rest is this branch.

| Capability | `wff-watchface` | `rc-watchface` (Remote Compose lane) |
| --- | --- | --- |
| Analog hands | `wff/analog-clock` + `wff/clock-hand` (bitmap `resource`), or `wff/group` + `wff/transform rotateWith=hour/minute/second-*` | Same presets played live. A hand bitmap is a host-supplied named bitmap (`watchface.resource.<name>`), a tinted bar until set (was: always a bar). `rc/styled-hands`, `rc/pointer`, `rc/styled-seconds-hand` |
| Digital time | `wff/digital-clock` + `wff/time-text` | Same, plus `rc/segment-time` |
| Complication slots | `wff/complication-slot` + `wff/complication type=…` layouts using `[COMPLICATION.*]` | Same. Text, title and ranged/goal numbers are host-fed named values. `rc/slot-image` covers monochromatic, small and photo images |
| **Data-driven arc** (ranged value, steps, battery) | **Typed now** (9e44766): `wff/transform.target` takes an arc's `startAngle`/`endAngle` and a stroke's `thickness`, and `fillWith` presets (`ranged-value`, `goal-progress`, `battery`, `steps-goal`) write the clamped sweep. Was: `wff/raw` only | Played live, presets included (was: drawn at the static sweep). `rc/arc` (segments, gap, round cap), `rc/progress-ring`, `rc/activity-rings`, `rc/weighted-arc` as before |
| Shapes | `wff/part-draw`: rect, round-rect, ellipse, arc, line. No path or polygon | Same, plus `rc/sector`, `rc/scale`, `rc/tick-ring`, and now `rc/polygon` (rounded polygons and stars: "cookie" and scallop shapes) and `rc/repeat` (one shape copied round a ring or over a grid) |
| Numerals round a dial | One `wff/part-text` per numeral, each in a rotated `wff/group`; now played turning and counter-rotating | `rc/scale-labels`, `rc/numeral-ring`. `rc/scale`, `rc/scale-labels` and `rc/repeat` now take `rotation`/`rotationSweep`: a ring turned by a value with upright labels (was: fixed angles) |
| Custom `<Transform>` expressions | Exported verbatim | **Played** (5b8cc84): a WFF-expression compiler (`WffExpressions.kt`) drives every target, `TO` or `BY`, eased by `<Animation>`. Was: drawn at the static value, angle targets only |
| `<Condition>`/`<Compare>` | Exported | **Played**: the first true branch, else the default. Was: default branch only |
| Colour/list/boolean user settings, flavors | `wff/color-configuration`, `wff/list-configuration`, `wff/boolean-configuration`, `wff/flavors` | **Live**: each setting is a named value `watchface.config.<id>`; scene switches follow it, and `[CONFIGURATION.<id>.<n>]` colours work in `wff/` attributes and `rc/` colours alike. Was: the default only, `rc/` colours constant |
| Ambient mode | `wff/variant mode=AMBIENT` on any target | **Any attribute** (colour, size, stroke width, dimming alpha) blends on `watchface.ambient`. Was: only an alpha variant that hides or reveals |
| Gradients | **Typed now**: `wff/linear-gradient`, `wff/radial-gradient`, `wff/sweep-gradient` in `wff/fill`/`wff/stroke`. Was: `wff/raw` only | **Painted** (was: flat). A sweep gradient's expression-valued angles are live: its stops turn and its span changes (#169) |
| Fonts | `family` names a system font or a font asset (`res/font/<name>`); **typed** `wff/bitmap-fonts`/`wff/bitmap-font`/`wff/bitmap-character`/`wff/bitmap-word` and a `bitmapFont` property on texts. Was: system fonts only, BitmapFonts via `wff/raw`. The catalog's `assetRegistry` is still `null`: packing a font into the bundle is server work in progress | `family` is passed to the player's typeface loader; bitmap-font glyphs are host-supplied named bitmaps |
| Bitmaps / backgrounds | `wff/part-image resource=…` | Named bitmaps: the design's own images when it ships them (`images`), else a faint frame until the host sets them (was: bounds outlined only) |
| Photos (user album) | **Typed now**: `wff/photos` in a `wff/part-image`, `wff/photos-configuration`. Was: `wff/raw` only | The photo is the named bitmap `watchface.photos.<id>`: the design's own image (`images`) or a placeholder, and a host can swap it at runtime (`RcNamedValue.Image`, yschimke/rc-players#1295). A design that ships `watchface.photos.<id>.0`, `.1`, … cycles them on `change="TAP"` (#170) |
| Wrist tilt | `wff/gyro` | **Played**: offsets by `watchface.accelerometer.*` (was: drawn untilted) |
| Weather, heart rate | `[WEATHER.*]`, `[HEART_RATE]` in `wff/part-text.parameters` | **Read** from named values (`watchface.weather.*`, `watchface.heartRate`), with preview defaults. Was: `--` unless through a complication |
| Second time zone | None (device zone only) | `rc/world-clock`, `rc/gmt-bezel`, `rc/world-time-ring`, and now any clock value at a UTC offset: `hour@+5:30`, `day@-8`, `hour24@+1`, `words@+9` (fixed offsets, no daylight saving) |
| Stopwatch | None | **New**: `stopwatch.*` values and `rc/stopwatch-control` pushers; the document keeps the state, no host needed |
| Animation and transitions | `wff/transform` presets, and **typed** `wff/animation` (duration, interpolation, repeat). Was: `wff/raw` only | A transform's `<Animation>` eases from old to new value, and plays `repeat`, `fps` and `angleDirection` on the document clock from load (#169); for a live target those three shape the first play only. Frame-rate seconds (`rc/seconds-trail`, `rc/balance-wheel`, `rc/tourbillon`) |

**What the verdicts mean.** A face is "Buildable in wff" when every element and setting maps to typed `wff/`
builtins, with `wff/raw` not required. **Buildable in wff†** means the same, but using vocabulary added on this
branch (9e44766: arc transforms and `fillWith`, gradients, photos, bitmap fonts, animation) that the WFF exporter in
compose-ui-builder does not write yet; the Remote Compose lane plays it today. It is "rc-watchface only" when it needs
an `rc/` component or value. It is "Partially" when either lane still drops something real; the missing piece is
named each time.

## Summary table

| # | Face | Release | Layout | Slots (per sources) | Verdict | Missing pieces |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | Analog | PW1 2022 | analog | some circular slots, count unconfirmed | **Buildable in wff** | — (hollow hands as bitmaps) |
| 2 | Classic | PW1 | analog | 2–4 circular | **Buildable in wff** | — (60 tick groups; `rc/tick-ring` is easier) |
| 3 | Dial | PW1 (maybe refreshed in PW2 [S-c]) | analog | 2–4 circular | **Buildable in wff** | — |
| 4 | Pacific | PW1 | analog, diver-style | switchable layouts [S-u] | **Buildable in wff** | — |
| 5 | Pilot | PW1 | analog | 2–4 | **Buildable in wff** | — |
| 6 | Pilot Bold | PW1 | analog, heavy numerals | 2–4 | Partially | custom font asset [I]: typed as a `family` and packed as `res/font/<name>` (compose-preview-server#2283); uploads reach the hosted editor with its next release |
| 7 | Radial | PW1 | analog + segmented radial complications | ~3 ranged [S-u] | **Buildable in wff†** | — (was: data-bound arc via `wff/raw`); in rc, `rc/arc segments` gives true segments |
| 8 | Index | PW1 | digital clock on left edge | line-style (long text) | **Buildable in wff** | — |
| 9 | Big Time | PW1 | digital, large numerals | 4–6 by layout | **Buildable in wff** | font fidelity [I] |
| 10 | Everyday | PW1 (+At a Glance slot Oct 2023) | digital, several layouts | 2 circular + 1 info line + top slot | **Buildable in wff** | — (a gradient background [I] is typed now) |
| 11 | Abstract | PW1 | analog over geometric shapes | unconfirmed | **Buildable in wff** | — |
| 12 | Shapes | PW1 | time drawn with shapes | unknown | **Buildable in wff†** (under-specified) | shape-glyph digits as a typed `wff/bitmap-font` [I] |
| 13 | Ink | PW1 | ink-blob background | unknown | **Buildable in wff** (static) | rc: the ink is a host-supplied bitmap; any ink motion unknown |
| 14 | Prime | PW1 | word clock, date, 1 pill slot [S-u] | 1 | **rc-watchface only** | words as flowing text: `rc/time-words` (was: Partially); wff still needs a condition per phrase |
| 15 | Concentric (original) | PW1 | rotating numeral rings, read at 3 o'clock | up to 3–4 | **Buildable in wff** (verbose) | — (rc now plays the counter-rotation; `rc/scale-labels rotation` is the short form) |
| 16 | Utility | PW1 | analog or digital | 4 | **Buildable in wff** | — |
| 17 | Track | PW1, updated PW3 | stacked digits + perimeter progress ring | 1 → 2 metrics + 1 slot | **Buildable in wff†** | — (was: data-bound arc in wff; colour themes default-only in rc) |
| 18 | Vista | PW1 | time over landscape art [S-u] | unknown | **Buildable in wff** | rc: the art is a host-supplied bitmap |
| 19 | Photos | PW1 era (via Google Photos) | digital over user photo, up to 30 photos | 1 line or 3 circular [S-c] | **Buildable in wff†** | rc: the host picks and changes the photo |
| 20 | Adventure | PW2 2023 | analog (or digital) + day/date | 4, +4 arcs | **Buildable in wff†** | — (was: arcs in wff; rc layout switch default-only) |
| 21 | Analog Arcs | PW2 | analog, arc slots | up to 8 | **Buildable in wff†** | — (as Adventure) |
| 22 | Analog Bold | PW2 | analog, Android 14 lock-clock style | multiple colours | Partially | bespoke typeface [I]: a font asset, packed as for #6 |
| 23 | Digital Bold | PW2 | big bold digits | up to 3 | Partially | bespoke typeface [I]: a font asset, packed as for #6 |
| 24 | Large Scale | PW2 | large digital | 1 slot or weather [S-c] | **Buildable in wff** | — (was: rc showed `[WEATHER.*]` as `--`) |
| 25 | Rotation | PW2 | analog + date [S-c] | 0 or 1 [S-c] | **Buildable in wff** (per the "analog + date" reading) | under-specified |
| 26 | Accessible | PW2 | large digital: Circular, Linear, Stacked, Just Time | 0–1 | **Buildable in wff** | — |
| 27 | Active | PW3 2024 (default) | dense multi-slot | 5 circular + 4 ring | **Buildable in wff†** | — (was: arcs in wff; rc settings) |
| 28 | Field | PW3 | analog, 5-min markers; Simple…Arcs layouts | up to 4 circular + 4 ring | **Buildable in wff†** | — (as Active) |
| 29 | Track (PW3 update) | PW3 | as Track | 2 progress + 1 | **Buildable in wff†** | — (as Track) |
| 30 | Modular | PW4 2025 (default) | day/date + time + circular slots | 3 large + 4 small [S-c] | **Buildable in wff** | Expressive slot shapes [I]: `rc/polygon` in rc; bitmaps in wff |
| 31 | Expedition | PW4 | analog/digital outdoor; seconds ring; GMT hand [S-u] | 4 outer arcs + 3 inner | **rc-watchface only** (for the GMT hand) | wff has no second time zone; the rest is wff† |
| 32 | Reveal | PW4 | digital time revealed by animated elements | unconfirmed | **Buildable in wff†** [I] | `wff/animation` is typed; rc eases each change once (no `repeat`) |
| 33 | Rushhour | PW4 | big-time or data-focus layout | 3–4 circular | **Buildable in wff** | — |
| 34 | Bold | PW4 | bold time, 8 colourways [S-u] | optional arc slots [S-u] | **Buildable in wff†** | — (was: arcs in wff; rc colourways) |
| 35 | Arts & Culture | PW4 | painting background + time | unconfirmed | Not buildable (as shipped) | rotating images from an online collection; a static painting is buildable |
| 36 | Pride / Colourform | PW4 | colour pattern/gradient [S-u] | 4–6 circular [S-u] | **Buildable in wff†** | — (was: no typed gradient; rc drew flat) |
| 37 | Concentric (redesign) | PW4 | continuously turning seconds/minutes rings, upright numerals, pill at 3 o'clock | up to 4 ring | **Buildable in wff†** (verbose) | — (was: arcs in wff; rc static expressions); `rc/scale-labels rotation` is the short form |
| 38 | Weave | PW5 2026 (on PW4 from Oct 2026) | counter-rotating woven mesh; responds to wrist motion | 2 orbs [S-u] | **Buildable in wff†** (verbose) | — (was: glow gradients, gyro in rc); `rc/repeat` is the short form |
| 39 | Chronograph | PW5 (on PW4) | analog; tachy/tele/pulsometer bezel; subdials [S-u] | 3 dials [S-u] | **rc-watchface only** | a working stopwatch: `stopwatch.*` and `rc/stopwatch-control`; WFF has no tap state to drive one |
| 40 | Multicolor Modular / Reveal | PW5 (on PW4) | as Modular/Reveal, multicolour complications | as base | as base (Modular: **Buildable in wff**) | per-slot colour configurations, now live in rc too |
| 41 | Stephen Curry Edition | PW5 | analog with 12 numerals, inner seconds scale, digital date/time/temperature block [U] | 4 edge arcs: 3 ranged with icon and value, 1 curved text [U] | **Buildable in wff†** | — (was: curved complication text); `wff/part-text` `circleStartAngle` writes `<TextCircular>`, and `rc/curved-text source` reads a slot's text |
| 42 | AI "Create Watch Face" output | PW5, PW4 Oct 2026 | static generated pattern + time, no analog [S] | unknown | **Buildable in wff** (output only) | the generator is out of scope; rc draws the bitmap once the host supplies it |

Totals over the 40 assessable faces, now: 19 buildable in WFF, 14 buildable in WFF with this branch's vocabulary (†:
playable in Remote Compose today, exported once compose-ui-builder writes it), 3 need Remote Compose (Prime,
Expedition's GMT hand, Chronograph's stopwatch), 3 partially buildable (all three for a bespoke typeface [I]), and 1
not buildable as shipped. Rows 40 and 41 are not counted separately. Row 41 (Curry) is assessed from a screenshot
since then: it was Partially, for curved complication text alone, and is now buildable in WFF† too.

At 869d990 the totals were 19 buildable in WFF, 0 needing Remote Compose alone, 20 partially buildable and 1 not
buildable. Partially buildable was the largest group, almost always because the WFF lane had no typed data-bound arc
and the Remote Compose lane, which had the arc, lost the user settings. Both are closed on this branch.

## Per-face sections

The sources listed under each release heading cover every face in it unless a face lists its own.

Each section keeps the research verdict, marked "at 869d990". A **Now** bullet says what this branch changed, and
where an original recreation exists, its before/after renders follow (see the note at the top).

### Pixel Watch 1 (October 2022)

PW1 shipped 18 faces plus a Photos face from Google Photos [S]. Sources:
https://9to5google.com/2022/10/06/pixel-watch-faces-apps/ ,
https://9to5google.com/2022/11/27/google-pixel-watch-faces/ ,
https://www.technipages.com/how-to-use-different-watch-faces-on-google-pixel-watch/ ,
https://the5krunner.com/2025/12/03/every-google-pixel-watch-4-watchface-options/

#### 1. Analog

- **Release:** PW1 [S].
- **Layout:** minimalist analog. Hour hands are hollow so complications show through [S, Technipages]. Supports
  dual colour [S].
- **Slots:** circular slots, count unconfirmed [I].
- **Ambient and motion:** not documented.
- **Verdict: Buildable in wff-watchface.**
  - Builtins: `wff/analog-clock`, `wff/clock-hand` ×3 with hollow-hand bitmaps (`resource`, `tintColor`),
    `wff/complication-slot` + `wff/complication` (SHORT_TEXT, SMALL_IMAGE), `wff/color-configuration` + `wff/color-option`.
  - The ambient look (hide seconds, dim) uses `wff/variant`.
  - In rc the hollow hands become solid bars. `rc/styled-hands style=skeleton` is the closest match.

#### 2. Classic

- **Release:** PW1 [S].
- **Layout:** analog. Options: hand style, hour/minute ticks, colour; 2–4 circular complications [S, the5krunner].
- **Verdict: Buildable in wff-watchface.**
  - Builtins: `wff/analog-clock`, `wff/clock-hand`, ticks as `wff/part-draw` lines in rotated `wff/group`s (60 of
    them), `wff/list-configuration` for hand and tick styles, `wff/color-configuration`, `wff/complication-slot` ×4
    with `wff/list-option complicationSlotIds` for 2 vs 4 slots.
  - In rc, `rc/tick-ring` or `rc/scale` replaces the 60 groups, but the style lists play their default only.

#### 3. Dial

- **Release:** PW1 [S]. 9to5Google's PW2 gallery also lists it [S-c].
- **Layout:** analog. Options: colour, indicator/dial style, 2–4 circular complications [S, the5krunner].
- **Verdict: Buildable in wff-watchface**, with the same builtins as Classic plus a `wff/list-configuration` for the
  dial style.

#### 4. Pacific

- **Release:** PW1 [S].
- **Layout:** diver-inspired analog. Dot-and-triangle indices, smoothly sweeping seconds, switchable layouts [S-u].
- **Verdict: Buildable in wff-watchface.**
  - Builtins: `wff/part-draw` ellipse and triangle-by-lines indices (or a bitmap), `wff/transform rotateWith=second-sweep`,
    `wff/list-configuration` for layouts.
  - Triangles are not a `part-draw` shape, so they need a bitmap or lines [I]. `rc/hour-indices` and `rc/lume-plots` cover
    this natively in rc.

#### 5. Pilot

- **Release:** PW1 [S].
- **Layout:** analog, pilot numerals; 2–4 complications [S].
- **Verdict: Buildable in wff-watchface.** Builtins: `wff/part-text` numerals in rotated groups, `wff/analog-clock`,
  `wff/complication-slot`. rc equivalents are `rc/numeral-ring` and `rc/railroad-track`.

#### 6. Pilot Bold

- **Release:** PW1 [S].
- **Layout:** like Pilot, but with a thicker numeral typeface for legibility [S].
- **Verdict at 869d990: Partially buildable.**
  - **Missing:** a way to bundle a font. `part-text.family` names a family, but the catalog's `assetRegistry` is
    null, so a non-system face cannot be shipped except through `wff/raw` BitmapFonts.
  - Whether the face uses a bundled font is inferred [I].
- **Now:** `family` can name a font asset (`res/font/<name>`) and BitmapFonts are typed
  (`wff/bitmap-font`); the Remote Compose lane passes the family to the player's typeface loader. The server packs
  a font asset as `res/font/<name>` (compose-preview-server#2283, merged); accepting font uploads in the design asset
  store is the remaining part, in compose-ui-builder.

#### 7. Radial

- **Release:** PW1 [S].
- **Layout:** analog with segmented radial complications; the port stacks 3 circular gauges on the right [S, S-u].
- **Verdict at 869d990: Partially buildable.**
  - **Missing in wff:** a segmented arc whose sweep follows `[COMPLICATION.RANGED_VALUE_VALUE]`. `wff/transform` cannot
    target `endAngle`, so it needs `wff/raw`.
  - **In rc:** `rc/arc value=complication.<slot> segments=N gap=…` inside the slot, or
    `rc/weighted-arc`, draws it. Colour options then play default only.
- **Now: Buildable in wff†.** A `wff/transform fillWith=ranged-value` on the arc writes the sweep, and the rc lane
  plays it and the colour options live. The Active and Field recreations below show the same arc in a slot.

#### 8. Index

- **Release:** PW1 [S].
- **Layout:** digital clock on the left edge, which suits right-wrist wearers. Small line-style, text-based
  complications [S, 9to5Google, Technipages].
- **Verdict: Buildable in wff-watchface.** Builtins: `wff/digital-clock`, `wff/time-text`, `wff/complication-slot`
  ×N with LONG_TEXT/SHORT_TEXT `wff/complication` layouts (`wff/part-text` with `[COMPLICATION.TEXT]`).

#### 9. Big Time

- **Release:** PW1 [S].
- **Layout:** digital, large numerals, dual colour, 4–6 complications depending on layout [S, the5krunner].
- **Verdict: Buildable in wff-watchface.** Builtins: `wff/time-text`, `wff/color-configuration`,
  `wff/list-configuration` + `wff/list-option complicationSlotIds`.
- Exact typography needs a bundled font [I]; see gap 4.

#### 10. Everyday

- **Release:** PW1 [S]. At a Glance top slot added Oct 2023 [S]
  (https://9to5google.com/2023/10/13/at-a-glance-complications/).
- **Layout:** digital with several layouts, including "Big". Two circular complications, one line-style "Info"
  complication, and a top slot At a Glance can fill. The background is not pure black [S].
- **Verdict: Buildable in wff-watchface.**
  - At a Glance is a complication provider, so it fits `wff/complication-slot` with LONG_TEXT/SHORT_TEXT.
  - A tinted background is a `wff/part-draw` fill. If it is a gradient [I], that needs `wff/raw`.

#### 11. Abstract

- **Release:** PW1 [S].
- **Layout:** analog over coloured geometric shapes, with pill hands [S-u]; dual colour [S].
- **Verdict: Buildable in wff-watchface.** Builtins: `wff/part-draw` ellipses and round-rects tinted from
  `wff/color-configuration`, `wff/clock-hand`, or `wff/group` + `wff/transform` with `wff/part-draw` round-rect hands.

#### 12. Shapes

- **Release:** PW1 [S].
- **Layout:** time drawn with geometric shapes [S]. Complications unknown.
- **Verdict at 869d990: Partially buildable (under-specified).**
  - If the digits are built from shapes [I], WFF needs a BitmapFont (only via `wff/raw`) or one shape group per
    digit value under `wff/condition`.
  - rc would need a "glyph set" primitive similar to `rc/segment-time`, but with arbitrary per-digit shapes.
- **Now: Buildable in wff†** if the digits are glyph images [I]: `wff/bitmap-fonts` + `wff/bitmap-character` and a
  `bitmapFont` on `wff/time-text` are typed, and the rc lane draws each glyph as a host-supplied bitmap.

#### 13. Ink

- **Release:** PW1 [S].
- **Layout:** fluid ink-blob backdrop, one of the few non-black backgrounds [S].
- **Verdict: Buildable in wff-watchface** (static).
  - Builtins: `wff/part-image` background plus time or hands.
  - In rc the bitmap is not carried; only its bounds are outlined.
  - Whether the ink moves is unknown. If it does, it needs `PartAnimatedImage` (only via `wff/raw`).

#### 14. Prime

- **Release:** PW1 [S].
- **Layout:** typographic word clock that spells the time, with the date at top and one pill complication at the
  bottom [S-u].
- **Verdict at 869d990: Partially buildable.**
  - **In wff:** one `wff/condition`/`wff/compare` branch per phrase. That is possible but unmanageable in the builder,
    and the rc lane draws only the default branch.
  - **In rc:** `rc/word-clock` lights letters in a fixed grid; it does not typeset words.
  - **Missing:** a time-in-words string source for `rc/value-text` / `wff/part-text`.
- **Now: rc-watchface only.** `rc/time-words` (and `words` / `words.exact` in `rc/value-text`) typesets the phrase as
  real text, five-minute or exact, one line or three, in any zone. WFF itself has no such source, so the face stays
  Remote Compose only.
- **Recreation, before and after:**

  | Before (`main`, 869d990) | After (this branch) |
  | --- | --- |
  | ![Word clock recreation, before](pixel-faces/before/prime-words.png) | ![Word clock recreation, after](pixel-faces/after/prime-words.png) |

  *After:* `rc/time-words` reads "five past ten" in three lines, and `[MONTH_S]` now reads "Dec". *Before:* the
  component was unknown and skipped, and the month read `--`. *Still approximate:* English only.

#### 15. Concentric (original)

- **Release:** PW1 [S].
- **Layout:** concentric numeral rings that turn independently past a fixed reading point (3 o'clock [I]). Up to 3–4
  complications on the inner or outer ring, with colour and hand-style options [S, the5krunner].
- **Verdict at 869d990: Buildable in wff-watchface** (verbose).
  - Each ring is a `wff/group` with `wff/transform rotateWith=hour|minute|second-*`, holding `wff/part-text` numerals.
  - Keeping numerals upright needs a per-numeral `wff/transform rotateWith=custom value=-(…)`.
  - **rc lane:** custom transforms are drawn static, so the numerals tilt or stand still. `rc/scale-labels` and
    `rc/numeral-ring` have no value-driven rotation.
- **Now:** the rc lane plays the custom counter-rotation transforms, so the WFF version turns as it would on a
  watch.
- **Recreation, before and after:**

  | Before (`main`, 869d990) | After (this branch) |
  | --- | --- |
  | ![Concentric rings from WFF transforms, before](pixel-faces/before/concentric-wff.png) | ![Concentric rings from WFF transforms, after](pixel-faces/after/concentric-wff.png) |

  *After:* each ring is a `wff/group` turned by a custom `<Transform>` (`-([HOUR_0_11] + [MINUTE] / 60) * 30`), each
  numeral counter-rotated to stay level: the pill reads 10 and between 05 and 10 at 10:08:32. *Before:* custom
  transforms were drawn at their static value, so the rings read 12 and 00. *Still approximate:* nothing noted; the
  design needs 26 groups and 26 transforms, where the rc version below needs three components.

#### 16. Utility

- **Release:** PW1 [S].
- **Layout:** analog and digital variants; four readable complications; often shown with a Fitbit shortcut [S].
  Slot types unconfirmed.
- **Verdict: Buildable in wff-watchface.** Builtins: `wff/list-configuration` (analog vs digital) choosing between
  `wff/analog-clock` and `wff/digital-clock`, `wff/complication-slot` ×4, and `wff/launch` for an app shortcut.
  rc plays only the default layout and no Launch.

#### 17. Track

- **Release:** PW1; updated with PW3 [S].
- **Layout:** stacked digital time framed by a full-perimeter progress ring for battery or steps; dual colour [S].
- **Verdict at 869d990: Partially buildable.**
  - **In wff:** the ring's sweep must follow `[STEP_PERCENT]`/`[BATTERY_PERCENT]` or a ranged complication, which
    needs `wff/transform target=endAngle`; today that is `wff/raw` only.
  - **In rc:** `rc/arc value=steps|battery|complication.<slot>` or `rc/progress-ring` draws it, but the dual-colour
    setting plays default only.
- **Now: Buildable in wff†.** The ring is a `wff/part-draw` arc with `wff/transform fillWith=steps-goal` (or
  `battery`, `ranged-value`); the rc lane plays it and the dual-colour setting live.
- **Recreation, before and after:**

  | Before (`main`, 869d990) | After (this branch) |
  | --- | --- |
  | ![Track-style steps ring, before](pixel-faces/before/track-steps.png) | ![Track-style steps ring, after](pixel-faces/after/track-steps.png) |

  *After:* the outer ring sweeps to 72% from `[STEP_PERCENT]` (7,240 of 10,000) and the inner one to 64% from
  `[BATTERY_PERCENT]`, and `[STEP_COUNT]` reads 7240. *Before:* both arcs drew their full static circle and the count
  read `--`. *Still approximate:* `wff/part-draw`'s arc shorthand has no stroke cap, so the ends are square.

#### 18. Vista

- **Release:** PW1 [S].
- **Layout:** minimal time over a stylised landscape [S-u].
- **Verdict: Buildable in wff-watchface** (`wff/part-image` + `wff/time-text`). Not in rc (bitmap).

#### 19. Photos

- **Release:** PW1 era, through Google Photos [S] (https://support.google.com/photos/answer/12776450).
- **Layout:** up to 30 photos from an album, chosen on the phone or the watch. Linear or stacked digital time. One
  line-style or three circular complications [S-c].
- **Verdict at 869d990: Partially buildable.**
  - **Missing:** a `Photos`/`PhotosConfiguration` builtin. WFF supports user photos; this catalog only reaches them
    through `wff/raw`.
  - rc's `rc/slot-image kind=photo` shows a complication's PHOTO_IMAGE, not a user album.
- **Now: Buildable in wff†.** `wff/photos` (inside a `wff/part-image`) and `wff/photos-configuration` are typed. The
  rc lane draws the photo the host puts in `watchface.photos.<id>`.
- **Recreation, before and after:**

  | Before (`main`, 869d990) | After (this branch) |
  | --- | --- |
  | ![Photo face, before](pixel-faces/before/photos-album.png) | ![Photo face, after](pixel-faces/after/photos-album.png) |

  *After:* the photo is the design's own sample (`designs/photos-album.sample.png`, an original drawn landscape),
  written into the document as `watchface.photos.album.0` through `RemoteWatchFaceTree`'s `images`, with a second
  photo as `.1`; a tap on the photo shows the next one (#170), as in the tapped render below. With no image the
  named bitmap is a placeholder frame, and a host can swap it at runtime (yschimke/rc-players#1295). The
  linear-gradient scrim is painted, and `[MONTH_S]` and `[BATTERY_PERCENT]` read. *Before:* only the image's bounds
  were outlined, the scrim was flat and the sources read `--`.

  ![Photo face after a tap, showing the second photo](pixel-faces/after/photos-album-tapped.png)

### Pixel Watch 2 (October 2023)

PW2 added Adventure, Analog Arcs, Analog Bold, Digital Bold, Large Scale and Rotation, which reached PW1 by
Nov 2023, plus Accessible [S]. Sources:
https://9to5google.com/2023/10/07/google-pixel-watch-2-watch-faces/ ,
https://www.droid-life.com/2023/07/31/pixel-watch-2-watch-faces-exclusive/ ,
https://www.androidauthority.com/exclusive-pixel-watch-2-watch-faces-3347238/ ,
https://www.androidpolice.com/google-pixel-watch-gets-successors-watch-faces/ ,
https://www.phonearena.com/news/Original-Pixel-Watch-gets-a-dash-of-Pixel-Watch-2-charm-The-6-new-watch-faces_id152574

#### 20. Adventure

- **Layout:** analog hands with day-of-week and date, 4 complication slots. Can switch to a digital clock, or add
  arcs that bring 4 more slots [S].
- **Verdict at 869d990: Partially buildable.**
  - **In wff:** everything is typed except the 4 arc complications, which need a data-bound arc (`wff/raw`).
  - **In rc:** `rc/arc value=complication.<slot>` draws the arcs, but the analog/digital and arcs-on/off settings play
    default only.
- **Now: Buildable in wff†.** The arcs take `fillWith`; the analog/digital and arcs on/off settings are live in rc.

#### 21. Analog Arcs

- **Layout:** like Adventure, with arc complications on by default. Up to 8 slots, colour customisable [S]. A
  pre-launch leak described Max, Minimal and Numerals designs [S, unconfirmed].
- **Verdict at 869d990: Partially buildable**, for the same reasons as Adventure.
- **Now: Buildable in wff†**, as Adventure.

#### 22. Analog Bold

- **Layout:** matches the Android 14 lock-screen clock style: chunky hour hand and numerals, several colours [S].
- **Verdict at 869d990: Partially buildable.**
  - **Missing:** a bundled typeface, since Android 14 lock clocks use bespoke fonts [I].
  - Hands and colours are typed (`wff/clock-hand`, `wff/color-configuration`).
- **Now:** still Partially, for the font alone; see Pilot Bold.

#### 23. Digital Bold

- **Layout:** Android 14 lock-screen style; big bold digits, several colours, up to 3 complications along the side [S].
- **Verdict at 869d990: Partially buildable.**
  - **Missing:** a bundled typeface [I].
  - If the digits change weight or animate as the Android 14 clocks do [I], that also needs an animation primitive.
- **Now:** still Partially, for the font; a weight or digit animation would use the typed `wff/animation` [I].

#### 24. Large Scale

- **Layout:** large digital clock with either a single complication or weather [S-c].
- **Verdict at 869d990: Buildable in wff-watchface.**
  - Builtins: `wff/time-text`, plus `wff/part-text` with `[WEATHER.TEMPERATURE]` in `parameters`, or a
    `wff/complication-slot`.
  - rc shows `[WEATHER.*]` as `--` unless weather comes from a complication.
- **Now:** the rc lane reads `[WEATHER.*]` from named values a host sets (`watchface.weather.temperature` and so
  on), with preview defaults.
- **Recreation, before and after:**

  | Before (`main`, 869d990) | After (this branch) |
  | --- | --- |
  | ![Large digital face with weather, before](pixel-faces/before/large-scale-weather.png) | ![Large digital face with weather, after](pixel-faces/after/large-scale-weather.png) |

  *After:* temperature, condition, high/low and rain chance read from `watchface.weather.*`. *Before:* every weather
  source read `--`. *Still approximate:* the values are the host's; until it sets them the preview defaults show.

#### 25. Rotation

- **Layout:** either analog with date and no complications, or analog with cellular info [S-c]. Despite the name,
  no rotating element is documented.
- **Verdict: Buildable in wff-watchface** under the "analog + date" reading (`wff/analog-clock`, `wff/part-text`
  `[DAY]`). Under-specified.

#### 26. Accessible

- **Layout:** built for simplicity and legibility. Variants Circular, Linear (date above time), Stacked Time and Just
  Time; one variant has a single side complication [S, pre-launch leaks]. Possibly PW2-only [I].
- **Verdict: Buildable in wff-watchface.** Builtins: `wff/time-text` (stacked via two elements),
  `wff/list-configuration`, and one `wff/complication-slot`.

### Pixel Watch 3 (August 2024)

Sources:
https://9to5google.com/2024/08/13/pixel-watch-3-hands-on/ ,
https://9to5google.com/2024/09/09/google-pixel-watch-3-review/ ,
https://9to5google.com/2024/09/13/pixel-watch-3-new-faces/ ,
https://9to5google.com/2024/10/14/pixel-watch-3-concentric-face/

#### 27. Active

- **Release:** PW3 default face [S].
- **Layout:** 5 circular plus 4 ring/arc complication slots; dense on 41 mm [S]. Digital time [I].
- **Verdict at 869d990: Partially buildable.**
  - **In wff:** the circular slots are typed, but the 4 ring slots need data-bound arcs (`wff/raw`).
  - **In rc:** `rc/arc` or `rc/weighted-arc` per ring slot, `rc/value-text`, `rc/slot-image`. Settings play default
    only.
- **Now: Buildable in wff†.** Each ring slot's layout holds a `wff/part-draw` arc with
  `wff/transform fillWith=ranged-value`, reading its own slot's `[COMPLICATION.RANGED_VALUE_*]`.
- **Recreation, before and after:**

  | Before (`main`, 869d990) | After (this branch) |
  | --- | --- |
  | ![Dense digital face with ring complications, before](pixel-faces/before/active-rings.png) | ![Dense digital face with ring complications, after](pixel-faces/after/active-rings.png) |

  *After:* four rim slots and five circular slots each fill from their slot's ranged value (34%, 62%, 85%, 48% on the
  rim). *Before:* every arc drew its full static sweep, and `[MONTH_S]` read `--`. *Still approximate:* nothing noted;
  complication values are host-fed (here from the design's `.values.json`).

#### 28. Field

- **Layout:** analog with 5-minute markers. Layouts run from "Simple" (no complications) to "Arcs" (4 circular + 4
  ring) [S].
- **Verdict at 869d990: Partially buildable**, as Active.
  - The analog base is typed: `wff/analog-clock`, `wff/part-draw` markers.
  - rc's `rc/scale divisions=12` replaces the markers.
- **Now: Buildable in wff†**, as Active; `fillWith=goal-progress` serves GOAL_PROGRESS slots.
- **Recreation, before and after:**

  | Before (`main`, 869d990) | After (this branch) |
  | --- | --- |
  | ![Analog face with five-minute markers and rim arcs, before](pixel-faces/before/field-arcs.png) | ![Analog face with five-minute markers and rim arcs, after](pixel-faces/after/field-arcs.png) |

  *After:* the top-right and bottom-left rim arcs follow GOAL_PROGRESS (7,240 of 10,000; 18 of 30), the others
  RANGED_VALUE, and the two circular slots their own values. *Before:* all six arcs were full. *Still approximate:*
  nothing noted.

#### 29. Track (PW3 update)

- **Layout:** two progress metrics and space for a third slot [S].
- **Verdict at 869d990: Partially buildable**, as Track (#17). Two nested `rc/arc`s, or `rc/activity-rings`, cover the rc lane.

*Also seen:* a redesigned 4-ring Concentric (battery, heart rate and more between the minute and seconds rings,
shown in always-on mode) appeared in Google's Oct 2024 design video but did not ship in 2024 [S]
(https://gagadget.com/en/540148-updated-concentric-watch-face-for-pixel-watch-supports-four-functions-in-always-on-mode/).
It most likely became the PW4 Concentric [I].
- **Now: Buildable in wff†**, as Track.

### Pixel Watch 4 (announced Aug 20 2025, retail Oct 9 2025; Wear OS 6, Material 3 Expressive)

A "Match watch face" system theme takes its colours from the face [S, Android Central]. Sources:
https://www.androidauthority.com/google-pixel-watch-4-watch-faces-apk-teardown-3603416/ ,
https://www.androidheadlines.com/2025/10/the-pixel-watch-4-is-bringing-8-new-watch-faces-to-wear-os.html ,
https://9to5google.com/2025/10/08/pixel-watch-4-41mm-review/ ,
https://the5krunner.com/2025/12/03/every-google-pixel-watch-4-watchface-options/ ,
https://blog.google/products/pixel/pixel-watch-4/ ,
https://www.androidcentral.com/wearables/google-pixel-watch-4-review

#### 30. Modular

- **Release:** PW4 default [S].
- **Layout:** 3 large circular plus 4 small complications [S, hands-on]; or day/date fixed above the time with 3
  circular slots [S-c, 9to5Google]. PW5 added a Multicolor variant [S].
- **Verdict at 869d990: Buildable in wff-watchface.** Builtins: `wff/time-text`, `wff/part-text` `[DAY_OF_WEEK_S] [DAY]`,
  `wff/complication-slot` ×3–7, `wff/color-configuration`.
- Material 3 Expressive slot backgrounds, if they are scalloped or "cookie" shapes [I], are not a `wff/part-draw`
  shape. They would need bitmaps, or a polygon/path primitive (gap 9).
- **Now:** `rc/polygon` draws Expressive cookie, flower and scallop shapes (many sides, `innerRadius` near 0.9,
  `rounding` 1) in the rc lane. WFF has no polygon, so an exported face would still need bitmaps for them.
- **Recreation, before and after:**

  | Before (`main`, 869d990) | After (this branch) |
  | --- | --- |
  | ![Modular face on cookie-shaped slots, before](pixel-faces/before/modular-cookies.png) | ![Modular face on cookie-shaped slots, after](pixel-faces/after/modular-cookies.png) |

  *After:* three slots on a nine-point cookie, a six-point flower and a twelve-point scallop, and `[DAY_OF_WEEK_F]`
  reads "Thursday". *Before:* `rc/polygon` was unknown and skipped, leaving the slot text on nothing, and the day read
  `--`. *Still approximate:* nothing noted; the shapes are Remote Compose only.

#### 31. Expedition

- **Layout:** outdoor analog or digital. Offset seconds hand; the main ring acts as a seconds marker; central
  complications for date, weather, steps and heart rate [S]. GMT hand, 4 outer arcs and 3 inner complications [S-u].
- **Verdict at 869d990: Partially buildable.**
  - **In wff:** the arcs are untyped, and there is no second time zone.
  - **In rc:** `rc/gmt-bezel showHand` (constant `offsetHours`), `rc/scale` seconds ring, `rc/arc` ×4,
    `rc/subdial kind=seconds`. A user-picked zone and the analog/digital switch play default only.
- **Now: rc-watchface only, for the GMT hand.** Any clock value takes a UTC offset (`day@+5:30` turns a hand round
  24 hours in that zone); the arcs, settings, heart rate and weather are played.
- **Recreation, before and after:**

  | Before (`main`, 869d990) | After (this branch) |
  | --- | --- |
  | ![Outdoor analog with a GMT hand, before](pixel-faces/before/expedition-gmt.png) | ![Outdoor analog with a GMT hand, after](pixel-faces/after/expedition-gmt.png) |

  *After:* the 24-hour arrow (`rc/pointer value=day@+5:30`) reads 15:38, the seconds ring fills to :32, and
  `[HEART_RATE]` and the weather read. *Before:* the zoned value was an unset named value, so the arrow pointed at 24,
  and the readings were `--`. *Still approximate:* a fixed offset with no daylight saving, set in the design rather
  than picked by the wearer.

#### 32. Reveal

- **Layout:** animated clock elements "reveal" the digital time [S]. Transition and slot details unconfirmed. PW5
  added a Multicolor variant [S].
- **Verdict at 869d990: Partially buildable.**
  - The resting frame is a `wff/time-text` face.
  - **Missing:** an eased transition or animation primitive, in WFF an `<Animation>` inside `<Transform>` (only via
    `wff/raw`); and in rc, a tween value source.
- **Now: Buildable in wff†** [I]: `wff/animation` (duration, interpolation, repeat) is typed. The rc lane eases each
  change, and plays `repeat`, `fps` and `angleDirection` (#169).

#### 33. Rushhour

- **Layout:** large-time or data-focus layout, accent colour, 3–4 high-visibility circular complications [S,
  the5krunner, untested by that author].
- **Verdict: Buildable in wff-watchface** (`wff/time-text`, `wff/list-configuration`, `wff/color-configuration`,
  `wff/complication-slot`).

#### 34. Bold

- **Layout:** bold time, 8 colourways, optional arc complications [S-u only; the face itself is confirmed by the PW4
  teardown, S].
- **Verdict at 869d990: Partially buildable.** The arcs are untyped in wff, and rc loses the colourways.
- **Now: Buildable in wff†**: arcs take `fillWith`, and the colourways are live in rc.

#### 35. Arts & Culture

- **Layout:** a classic painting with the time. The background rotates through Google Arts & Culture
  collections [S].
- **Verdict: Not buildable (as shipped).** The rotating artwork is an online content feed outside both catalogs. A
  fixed painting (`wff/part-image`) or a PHOTO_IMAGE complication (`rc/slot-image kind=photo`, if a provider
  existed) approximates it.

#### 36. Pride / Colourform

- **Layout:** colourful Pride-collection face; whether it is the same design as "Colourform" is unconfirmed [S-c].
  Colour pattern or gradient, 4–6 circular complications [S-u].
- **Verdict at 869d990: Partially buildable.**
  - **Missing:** a typed gradient paint. In WFF that is only `wff/raw`; in rc gradients are drawn flat.
  - Hard-edged colour bands are buildable with `wff/part-draw` arcs or rects, or with `rc/sector`.
- **Now: Buildable in wff†.** `wff/linear-gradient`, `wff/radial-gradient` and `wff/sweep-gradient` are typed
  children of `wff/fill`/`wff/stroke`, and the rc lane paints them.
- **Recreation, before and after:**

  | Before (`main`, 869d990) | After (this branch) |
  | --- | --- |
  | ![Colour-ring face with gradients, before](pixel-faces/before/colourform-gradients.png) | ![Colour-ring face with gradients, after](pixel-faces/after/colourform-gradients.png) |

  *After:* a sweep gradient rings the dial, a radial gradient lights the centre and a linear sheen crosses both;
  `[BATTERY_PERCENT]` reads. *Before:* each gradient was drawn with its flat fallback colour (noted), and the battery
  read `--`. *Still approximate:* nothing noted; a sweep gradient with expression angles would draw them static.

#### 37. Concentric (PW4 redesign)

- **Layout:** white hour, minute and second numerals running to the edge of the domed display [S, Android Central].
  Seconds and minutes rings rotate continuously with upright numerals, with a highlight pill at 3 o'clock; Half Dial,
  Arcs and Minimal layouts; 8 colourways [S-u]. Up to 4 ring complications [S/I].
- **Verdict at 869d990: Partially buildable.**
  - **In wff:** the rings are verbose but possible, as #15. The ring complications are untyped arcs.
  - **In rc:** ring rotation via group presets works, but the counter-rotation keeping numerals upright is a custom
    expression and is drawn static.
  - **Missing:** a label ring whose rotation follows a value, with upright labels.
- **Now: Buildable in wff† (verbose)**, as #15 with typed ring-complication arcs; in rc, `rotation` on
  `rc/scale-labels` and `rc/scale` is the label ring turned by a value.
- **Recreation, before and after:**

  | Before (`main`, 869d990) | After (this branch) |
  | --- | --- |
  | ![Concentric rings turned by values, before](pixel-faces/before/concentric-rings.png) | ![Concentric rings turned by values, after](pixel-faces/after/concentric-rings.png) |

  *After:* hour, minute and seconds rings turn by `hour`, `minuteOfHour` and `seconds` with `rotationSweep -360`,
  labels upright, so the pill at three reads 10, 08 and 32. Each upright label is pulled in by its own width as it
  passes three and nine o'clock, so the two-digit figures clear the ticks there as they do at twelve. *Before:*
  `rotation` was an unknown property, ignored without a note, so the rings stood still at 12, 00 and 00. *Still
  approximate:* nothing noted.

### Pixel Watch 5 (August 2026), and on Pixel Watch 4 from Oct 2026

The Pixel Watch Faces app v4.2.12 brought these to PW4, along with "11 new complication styles" that carry their own
colours instead of Dynamic Color [S]. Sources:
https://9to5google.com/2026/08/12/google-pixel-watch-5-hands-on/ ,
https://9to5google.com/2026/08/19/pixel-watch-5-initial-review/ ,
https://9to5google.com/2026/10/09/pixel-watch-4-update-adds-ai-face-generator/ ,
https://www.androidauthority.com/google-pixel-watch-5-faces-older-watch-4-3721113/ ,
https://www.androidpolice.com/pixel-watch-5-exclusive-faces-are-coming-to-your-watch-4/

#### 38. Weave

- **Layout:** "Neural Expressive" design; responds to wrist motion [S]. Counter-rotating woven capsule mesh with a
  "Dynamic" toggle; Stacked, Linear and Analog layouts; 2 glowing side complication orbs; 8 colourways [S-u].
- **Verdict at 869d990: Partially buildable.**
  - **In wff:** wrist tilt is typed (`wff/gyro`), and counter-rotation could use rotated `wff/group`s of round-rects.
    The glow needs a gradient (`wff/raw`).
  - **In rc:** no gyro, no gradients, and settings play default only.
  - **Missing:** a repeat/pattern primitive, typed gradients, and gyro in rc.
- **Now: Buildable in wff† (verbose)**, with gradients typed and the gyro played in rc; `rc/repeat` is the short
  form of the mesh.
- **Recreation, before and after:**

  | Before (`main`, 869d990) | After (this branch) |
  | --- | --- |
  | ![Woven mesh face, before](pixel-faces/before/weave-mesh.png) | ![Woven mesh face, after](pixel-faces/after/weave-mesh.png) |

  *After:* two pairs of `rc/repeat` capsule rings cross at ±40° and turn opposite ways with the seconds and the
  minute; the orbs glow with radial gradients. *Before:* `rc/repeat` was unknown and skipped, and the glows were
  flat. *Still approximate:* a still frame cannot show the counter-rotation; this design does not use the gyro.

#### 39. Chronograph

- **Layout:** analog that "functions like its namesake" [S]. Tachymeter, Telemeter, Pulsometer or no bezel; classic
  12h/30m/60s subdials, or 3 complication dials; 8 colourways [S-u].
- **Verdict at 869d990: Partially buildable.**
  - **In rc:** `rc/tachymeter`; `rc/scale` + `rc/scale-labels` for telemeter and pulsometer; `rc/subdial` ×3;
    `rc/styled-hands`.
  - **Missing:** a working stopwatch, meaning tap-driven start/stop state feeding the subdials. Neither lane has one.
  - Bezel choice plays default only in rc.
- **Now: rc-watchface only.** `rc/stopwatch-control` pushers start, stop and reset a stopwatch the document keeps;
  `stopwatch.seconds` / `.minutes` / `.hours` drive `rc/pointer` hands on the registers, `stopwatch.elapsed` an
  `rc/value-text`.
- **Recreation, before and after:**

  | Before (`main`, 869d990) | After (this branch) | After, a tap on the start pusher |
  | --- | --- | --- |
  | ![Chronograph with a working stopwatch, before](pixel-faces/before/chronograph-stopwatch.png) | ![Chronograph with a working stopwatch, after](pixel-faces/after/chronograph-stopwatch.png) | ![Chronograph with a working stopwatch, after](pixel-faces/after/chronograph-stopwatch-running.png) |

  *After:* the tachymeter, registers and hands are unchanged; right, the face 12 min 34 s after a tap on the upper pusher: the stopwatch runs, its ring lights, the
  centre hand reads 34 s and the registers have moved on. *Before:* both pushers were unknown and skipped, so nothing could start it. *Still approximate:*
  the upper-right register is scaled 0–60 while `stopwatch.minutes` turns once in 30 minutes, so 12½ minutes reads as 25; reset is a second pusher (the
  standard profile has no long-click), and one run lasts under 24 hours.

#### 40. Multicolor Modular / Multicolor Reveal

- **Layout:** Modular and Reveal with the new multicolour complication styles [S].
- **Verdict at 869d990:** as the base face (Modular: **Buildable in wff-watchface**). Each slot gets a `wff/color-configuration`;
  rc plays the defaults.
- **Now:** the per-slot colour configurations are live in rc too.

#### 41. Stephen Curry Edition face

- **Release:** exclusive to the Curry edition bundle [S]
  (https://9to5google.com/2026/08/12/google-pixel-watch-5-stephen-curry-edition/).
- **Source:** a screenshot the user supplied [U]. The description below is read from that image. Google's artwork is
  not reproduced here.
- **Layout:** analog.
  - **Outer edge:** a 60-tick minute track, with longer ticks every five minutes. Inside it, Arabic numerals 1–12,
    upright, in white.
  - **Inner ring:** a dashed seconds scale labelled every five seconds (10 … 50) in grey. The labels under the digital
    block are hidden by it.
  - **Hands:** white baton hour and minute hands with rounded ends. A thin orange seconds hand runs from an orange ring
    cap at the centre.
  - **Digital block:** above the centre, three orange lines: date (`08-24`), time with seconds and AM/PM
    (`12:15:33 AM`), and temperature (`59°`).
- **Slots (4, all on the rim) [U]:**
  - Upper left, about 10 to 12 o'clock: a ranged-value arc (battery), orange fill over a dark track. A dot marks the
    fill's end, and the value `83` and a battery icon sit at the arc's lower end.
  - Lower left, about 7 to 10 o'clock: a ranged-value arc (heart rate), the same style, with `75` and a heart icon.
  - Lower right, about 4 to 6 o'clock: a ranged-value arc at 0 (an activity value), track only, with `0` and an
    activity icon.
  - Upper right, about 12:30 to 3:30: a wide dark-brown band holding curved text, `☾ MON 61°`. That is a short- or
    long-text complication (day and weather) written along the arc.
- **Colours:** orange accent, dark-brown tracks, white numerals and hands, on black. Any colour options are
  unconfirmed [I].
- **Verdict at f76343d: Partially buildable.**
  - **WFF:**
    - minute track, numerals and seconds scale: `wff/part-draw` and `wff/part-text` in rotated groups;
    - hands: `wff/analog-clock` + `wff/clock-hand`;
    - digital block: `wff/part-text` with `[MONTH_Z]-[DAY_Z]`, `[HOUR_1_12_Z]:[MINUTE_Z]:[SECOND_Z] [AMPM_STRING]` and
      `[WEATHER.TEMPERATURE]`;
    - three arc slots: `wff/complication-slot` with a part-draw arc and `wff/transform fillWith=ranged-value`, the
      end dot in a `wff/group` turned by a custom `wff/transform` with the same fraction, and the value and icon from
      `[COMPLICATION.TEXT]` and a small-image part.
  - **Remote Compose:**
    - `rc/tick-ring`, `rc/numeral-ring`, `rc/scale` + `rc/scale-labels`, `rc/styled-hands`;
    - the arcs: `rc/arc value=complication.<slot>`, with a `rc/pointer` dot on the same value, plus `rc/value-text`
      and `rc/slot-image`.
  - **Missing at f76343d: curved complication text.** WFF has `<TextCircular>` inside a `<PartText>` (since v1), but
    the catalog had no typed builtin for it, so it was only reachable through `wff/raw`. In the Remote Compose lane,
    `rc/curved-text` drew fixed text only, not a slot's `[COMPLICATION.TEXT]`.
- **Now: Buildable in wff†.**
  - **Catalog:** `wff/part-text` takes a circle: setting `circleStartAngle` (with `circleEndAngle`) writes its
    `<Text>` as a `<TextCircular>` holding the same `<Font>` or `<BitmapFont>`, with its `align`.
    `circleCenterX` / `circleCenterY` default to the middle of the part, `circleWidth` / `circleHeight` to its size,
    and `circleDirection` to `CLOCKWISE`. The catalog states this as an override in `statusSemantics.xmlProjection`,
    which compose-ui-builder interprets generically (its override `let`, `drop` and `owned` keys); an import reads a
    `<TextCircular>` back as the typed part-text.
  - **Player:** such a part-text draws its live template (`[COMPLICATION.TEXT]` inside a complication, the clock,
    weather, configurations) along the circle by its angles, align and direction, with its size and colour.
  - **Remote Compose:** `rc/curved-text` takes a `source`: `complication.<slot>.text` or `.title`, or anything
    `rc/value-text` shows.
- **Evidence:** an original recreation of this layout was built from these pieces and played by
  `RemoteWatchFaceTree`, but it is not kept in the repository. It used:
  - Google Sans Flex, an OFL font, as a design font asset named by `family`;
  - rounded minute dashes and hour bars, and a dashed seconds ring labelled inside;
  - a coral three-line date, time (`[AMPM_STRING]`) and temperature block;
  - three `fillWith ranged-value` rim arcs with end dots, and values and icons written along the rim;
  - a band whose slot text ran along the rim.

  Played on `main` before this work, the circle properties were unknown, so the rim texts were drawn flat and
  `[AMPM_STRING]` read `--`. Played with it, every piece drew as intended, with no notes.
- **Still approximate:**
  - icons are the slots' images, which only a host supplies;
  - the player estimates a glyph's height above and below the baseline from the font size;
  - a circular text's circle must be constant (its angles may move);
  - a bitmap font along a circle is drawn with the default font.

#### 42. AI "Create Watch Face" generator

- **What it is:** a text, voice or category prompt produces 6 static candidates. Prompts set colours and patterns;
  there is no layout change and no analog output [S]
  (https://9to5google.com/2026/08/21/google-pixel-watch-5-ai-face-generator-feature/).
- **Verdict at 869d990:** the *output* is **Buildable in wff-watchface** (`wff/part-image` + `wff/time-text`). The generator is a
  product feature, not a face design. rc cannot carry the bitmap.
- **Now:** rc draws the output as a host-supplied bitmap.

## Cross-cutting themes

- **Data-driven geometry.** Ring and arc complications and progress rings appear on Radial, Track, Adventure, Analog
  Arcs, Active, Field, Expedition, Bold and Concentric. The Remote Compose lane always had them (`rc/arc`,
  `rc/weighted-arc`, `rc/progress-ring`, `rc/activity-rings`). The WFF lane now has them typed: an arc's `startAngle`,
  `endAngle` and `thickness` are transform targets, and `fillWith` writes the clamped sweep for a ranged value, a goal,
  the battery or the step goal.
- **Complication-driven layout.** Pixel faces switch slot counts and layouts by setting: "Simple" to "Arcs", 2 vs 4
  slots, analog vs digital. In WFF this is typed (`wff/list-configuration`, `wff/list-option complicationSlotIds`). In
  rc the scene switches now follow `watchface.config.<id>`, so a host changes the layout without capturing the face
  again.
- **Custom fonts.** Pilot Bold, Big Time, Analog/Digital Bold, Concentric and the PW4 faces all use Google-specific
  type [I]. `family` can now name a font asset and BitmapFonts are typed; the rc lane passes the family to the player.
  The server now packs a font asset into the bundle (compose-preview-server#2283, merged); accepting font
  uploads in the design asset store is still in progress in compose-ui-builder, so the three typeface faces stay
  Partially until it ships.
- **Per-face colour themes.** Almost every face has colourways: 8 on most PW4/PW5 faces [S-u]. Typed in WFF, and now
  live in rc: `[CONFIGURATION.<id>.<n>]` colours follow the selected option in `wff/` attributes and `rc/` colours.
- **Ambient variants.** Barely documented for Pixel faces; only Concentric's always-on complications are mentioned.
  Pixel faces typically dim or outline in ambient [I]. WFF handles any `wff/variant`; rc now blends any attribute's
  variant on `watchface.ambient`.
- **Animations.** Reveal (transitions), Weave (counter-rotation, wrist motion), Concentric (continuous ring rotation),
  Shapes [I]. Time-locked rotation works in both lanes. `wff/animation` is typed and eases once in rc; a ring turned
  by a value is `rotation` on `rc/scale`, `rc/scale-labels` and `rc/repeat`.
- **Photo faces.** Photos (user album) is typed now (`wff/photos`); Arts & Culture's online feed stays out of scope.
- **Static evaluation in the rc lane** is gone: custom `<Transform>` values, every transform target, `<Condition>`
  branches and expression-valued attributes compile to Remote Compose expressions. What still cannot be expressed is
  reported through `onNote` (see the gap analysis).

### Settings and ambient, before and after

These two recreations are not one Pixel face each; they show the two cross-cutting gaps every face with colourways or
an always-on look had in the rc lane.

**A colour theme, live.** One `wff/color-configuration` with three options colours the dial, the scale, a steps ring
(`fillWith=steps-goal`) and the seconds hand. The host picks an option by setting `watchface.config.theme` (0, 1, 2).

| Before: option 2 asked for | After: option 0 | After: option 1 | After: option 2 |
| --- | --- | --- | --- |
| ![Theme face before, option 2](pixel-faces/before/theme-configuration-iris.png) | ![Theme face, option 0](pixel-faces/after/theme-configuration.png) | ![Theme face, option 1](pixel-faces/after/theme-configuration-coral.png) | ![Theme face, option 2](pixel-faces/after/theme-configuration-iris.png) |

*After:* each option recolours the face from one named value, `wff/` and `rc/` colours alike, and the steps ring
sweeps to 72%. *Before:* every option drew the default (sage), and the ring was full. *Still approximate:* nothing
noted.

**An ambient look beyond hiding.** `wff/variant mode=AMBIENT` turns the dial black, thins and greys the progress
ring (`strokeColor`, `strokeWidth`), greys the date, time and step text (`color`), dims the pill (`alpha 90`) and
hides the seconds (`alpha 0`).

| Before: interactive | Before: ambient | After: interactive | After: ambient |
| --- | --- | --- | --- |
| ![Ambient face before, interactive](pixel-faces/before/ambient-variants.png) | ![Ambient face before, ambient](pixel-faces/before/ambient-variants-ambient.png) | ![Ambient face, interactive](pixel-faces/after/ambient-variants.png) | ![Ambient face, ambient](pixel-faces/after/ambient-variants-ambient.png) |

*After:* every variant blends on `watchface.ambient`. *Before:* only the alpha-0 variant was played (the seconds
hide); colours, the stroke width and the dimming alpha were dropped with a note each, and `[STEP_COUNT]` read `--`.
*Still approximate:* nothing noted; the blend is a cross-fade of values, not WFF's own ambient transition.

## Gap analysis: which building blocks are closed, and which remain

At 869d990 this section ranked sixteen missing building blocks by the Pixel faces each would unlock. All sixteen now
have an answer, in three places:

- the **WFF catalog vocabulary** (`ui-builder-catalog/ui-builder.json`, 9e44766): typed builtins and properties that
  remove `wff/raw` from a design;
- the **Remote Compose player** (`RemoteWatchFaceTree` and `WffExpressions.kt`, 5b8cc84): plays what WFF designs say
  instead of a snapshot of their defaults;
- new **`rc/` primitives and value names** (6c7097e, 8e6c191): generic building blocks, none of them specific to a
  Pixel face.

| Rank | Building block (faces at 869d990) | Status | Where and how |
| --- | --- | --- | --- |
| 1 | Data-bound arc sweep in the WFF lane (10) | **Closed** in the catalog, the player and WFF export (compose-ui-builder#1561) | `wff/transform.target` takes `startAngle`, `endAngle` (written inside the `<Arc>`) and `thickness` (inside the `<Stroke>`); `fillWith` = `ranged-value`, `goal-progress`, `battery`, `steps-goal` writes the clamped sweep. The player plays them live. Track, Active and Field above. |
| 2 | Live user settings in the rc lane (10, ~25 use settings) | **Closed** | `wff/*-configuration` are named values `watchface.config.<id>`; colours `watchface.config.<id>.<n>` follow them unless the host sets them. Scene list and boolean switches, `wff/` colours and every `rc/` colour property read them. The theme face above. |
| 3 | Expressions in the rc lane (3–4) | **Closed**, with noted exceptions | `WffExpressions.kt` compiles arithmetic, comparisons, logic, `?:`, the numeric functions and the clock, battery, health, weather, accelerometer, complication and configuration sources, the bitwise operators, and the text functions `subText`, `textLength`, `numberFormat` (negative subpatterns, `%`, `‰`) and `icuText`/`icuBestText` (English) (#171). `<Condition>` draws its first true `<Compare>`. **Still noted:** `[UTC_TIMESTAMP]`, which no live value holds to the millisecond, and `numberFormat` currency and exponents. Both Concentric recreations above. |
| 4 | Bundled fonts (4–6 [mostly I]) | **Partly closed** | Catalog: `family` names a font asset (`res/font/<name>`); `wff/bitmap-fonts`, `wff/bitmap-font`, `wff/bitmap-character`, `wff/bitmap-word` and `bitmapFont` on texts. Player: passes `family` to the typeface loader; glyphs are host bitmaps. Server: packs font assets as `res/font/<name>` (yschimke/compose-preview-server#2283, merged). Design asset store accepts TTF/OTF uploads (compose-ui-builder#1561, merged); end to end once the server picks up that release. |
| 5 | Label ring turned by a value (2–3) | **Closed** | `rotation` and `rotationSweep` on `rc/scale`, `rc/scale-labels` (upright labels stay level) and `rc/repeat`. In WFF, custom transforms, now played. Concentric above. |
| 6 | Typed gradient paint (3–4) | **Closed** | `wff/linear-gradient`, `wff/radial-gradient`, `wff/sweep-gradient` in `wff/fill` / `wff/stroke`, colours may be `[CONFIGURATION.<id>.<n>]`; the player paints them. Colourform above. |
| 7 | Ambient variants beyond alpha in rc (all restyling faces [I]) | **Closed** | Any attribute's AMBIENT variant blends on `watchface.ambient`, and so does any `rc/` colour property, derived shades included; an enclosing group's partial alpha fades `rc/` components too (#170). Exported Kotlin draws the interactive colour. The ambient face above. |
| 8 | Photos builtin (2–3) | **Closed**; a feed stays out of scope | `wff/photos` and `wff/photos-configuration`; the player draws `watchface.photos.<id>`. Photos above. |
| 9 | Eased transition (2–3) | **Closed**, with one note | `wff/animation` (duration, interpolation, controls, repeat, fps, angleDirection) inside `wff/transform`; the player plays all of them on the document clock from load (#169). For a live target, `fps` and `angleDirection` shape the first play; later changes ease directly. **Open:** an `animate(…)` source for `rc/` properties. |
| 10 | Weather and heart rate outside complications in rc (2) | **Closed** | `[WEATHER.*]`, `[HEART_RATE]` and the other device sources read `watchface.*` named values with preview defaults. Large Scale and Expedition above. |
| 11 | Polygon/path shape (1–2 [I]) | **Closed in rc**, open in WFF | `rc/polygon`: rounded polygons and stars. WFF has no polygon element; an exported face needs a bitmap. Modular above. |
| 12 | Repeat/pattern fill (1) | **Closed in rc** | `rc/repeat`: a dot, capsule, rounded rectangle or line round a ring or over a grid, tilted, alternating, turned by a value. Weave above. |
| 13 | Second time zone value (1) | **Closed in rc**, with limits | Any clock value at an offset: `hour@+5:30`, `day@-8`, `hour24@+1`, `words.exact@+9`. Fixed offsets: no zone database or daylight saving, and the offset is a design constant rather than a wearer's setting. Expedition above. |
| 14 | Stateful timer (1) | **Closed in rc**, with limits | `stopwatch.elapsed/.seconds/.minutes/.hours/.tenths/.running` and `rc/stopwatch-control` (toggle, reset), state kept in the document. Reset is a second pusher (no long-click in the standard profile); a pusher's tap region follows its groups' moves, not turns or scales; one run lasts under 24 hours. Chronograph above. |
| 15 | Time-in-words source (1) | **Closed in rc** | `rc/time-words`; `words` / `words.exact` in `rc/value-text`. English only. Prime above. |
| 16 | Gyro in rc (1) | **Closed** | `wff/gyro` offsets its parent by `watchface.accelerometer.*` (a watch held flat until the host sets them). |

**Still open:**

- **WFF export of the new vocabulary** has landed: compose-ui-builder interprets the catalog's
  `statusSemantics.xmlProjection` generically (yschimke/compose-ui-builder#1561, merged). It reaches the hosted
  editor once that release is picked up.
- **Font uploads.** The server packs a font asset named by `family` (yschimke/compose-preview-server#2283), and the
  design asset store accepts TTF/OTF uploads (yschimke/compose-ui-builder#1561), both merged. They work end to end
  once the server picks up that compose-ui-builder release.
- **Curved complication text** (Curry, row 41) is closed: `wff/part-text` writes `<TextCircular>` from its circle
  properties, and `rc/curved-text` reads a slot's text through `source`. It reaches the hosted editor's export once
  the compose-ui-builder release with the override `let`, `drop` and `owned` keys is picked up; until then an older
  interpreter writes the circle's attributes only partly. The player's circle is a constant path (live angles,
  constant centre and size).
- **Remote Compose limits**, from `watchface-remote/README.md` and `docs/design/watch-face-features.md`, each
  reported through `onNote` where it applies:
  - `[UTC_TIMESTAMP]`, which no live value holds to the millisecond, and `numberFormat` currency and exponents;
    live values round as 32-bit floats;
  - for an animation of a live value, `fps` and `angleDirection` shape its first play only;
  - gradients held as raw XML, `<Launch>`, raw WFF, and `<Photos>` `change` other than `TAP`;
  - a tap region ignores a group's rotation or scale (photos and the stopwatch);
  - time zones are fixed offsets without daylight saving, which needs a time zone source in the player; the
    stopwatch's limits under rank 14.

  Closed since the first pass: text functions and bitwise operators (#171), animation `repeat`, `fps` and
  `angleDirection` and live sweep gradients (#169), partial alpha and ambient colours on `rc/` components and photos
  that change on tap (#170), and design images in the document plus host-swapped named bitmaps (#167,
  yschimke/rc-players#1295).
- **Outside both lanes:** a polygon in WFF itself, a wearer-picked second zone, and Arts & Culture's online feed.
