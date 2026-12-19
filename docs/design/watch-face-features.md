# Watch face features: a survey, and the components that support them

What do real watch faces have that a design tool needs? This note reviews a varied set of faces —
mechanical classics, tool watches, haute horlogerie, digital LCDs and smartwatch faces — picks the
thirty features that recur across them, and maps each to a component in `:watchface-remote`.

Every feature here is an `rc/…` component: a Remote Compose composable, a `WatchFaceFeatures`
registry entry, a builtin of the `rc-watchface` UI Builder catalog, and a node
`RemoteWatchFaceTree` plays. A design that uses one runs on Remote Compose only.

![The surveyed archetypes, each composed from the feature components](../../watchface-remote/renders/features/all-faces.png)

## How the faces were chosen

The review worked from established archetypes rather than from individual models. Each archetype is
a family that many makers build to: a "dive watch" is recognisable whoever made it. The features come
from what the archetypes have in common, and none of the components copies a maker's design. Brand
names below say where a feature is canonical; they describe the genre, not an asset this project
ships.

| Archetype | Typical examples (genre, not copied) | What defines it |
| --- | --- | --- |
| Dress | Calatrava-style, Bauhaus dress, Breguet-style | Guilloché or sunburst dial, applied indices or Roman numerals, dauphine or leaf hands, moon phase, small seconds |
| Dive | ISO 6425 divers, Submariner and Seamaster lineages | Unidirectional 60-minute bezel, lume plots, sword or Mercedes-style hands, date with cyclops, lollipop seconds |
| Chronograph | Racing chronographs, Speedmaster and Daytona lineages | Tachymeter scale, two or three registers, baton hands, counterweighted seconds |
| Pilot / field | B-Uhr, flieger, military field | Railroad minute track, large Arabic numerals, triangle at twelve, arrow hands, power reserve |
| Haute horlogerie | Grand complications | Tourbillon, open heart, retrograde displays, power reserve, pointer date, regulator registers |
| Travel | GMT and world-timer watches | 24-hour two-tone bezel and GMT hand, city ring over a rotating 24-hour ring, day/night indication |
| Minimal / novelty analog | Jumping hour, sector, wandering hour | Hours in a window, sector dial zones |
| Digital LCD | Classic quartz LCD watches | Seven-segment digits with ghosted segments, blinking colon, day and date |
| Novelty digital | Word clocks, binary clocks | Time spelt out or encoded |
| Smartwatch | Wear OS and fitness faces | Activity rings against goals, battery, sunrise/sunset |

## The thirty features

Status in WFF means what the Watch Face Format can express today. *Bitmap* means it can be drawn
only as a pre-rendered image, so its colour, size and motion are fixed. *Per element* means it can
be written, but only as one hand-built WFF element per mark.

### Dial finishes

| # | Feature | Seen on | In WFF | Component |
| --- | --- | --- | --- | --- |
| 1 | Sunburst finish | dress, dive, haute | bitmap | `rc/sunburst-dial` — `RemoteSunburstDial` |
| 2 | Guilloché engraving: concentric, wave, clous de Paris | dress, haute | bitmap | `rc/guilloche-dial` — `RemoteGuillocheDial` |
| 3 | Fumé (smoked) gradient | dress, haute, dive | v3+ gradients, some elements | `rc/dial-vignette` — `RemoteDialVignette` |
| 4 | Sector dial | field, dress | per element | `rc/sector-dial` — `RemoteSectorDial` |
| 5 | Crystal reflection | haute, dress, dive | bitmap, never ambient-aware | `rc/crystal-glare` — `RemoteCrystalGlare` |

### Markers

| # | Feature | Seen on | In WFF | Component |
| --- | --- | --- | --- | --- |
| 6 | Hour indices: painted, applied with a bevel and shadow, dots, triangles, diamonds | all analog | per element, flat | `rc/hour-indices` — `RemoteHourIndices` |
| 7 | Arabic or Roman numerals (IIII), upright or radial | dress, pilot, field | per element | `rc/numeral-ring` — `RemoteNumeralRing` |
| 8 | Railroad minute track | pilot, field, dress | per element (sixty groups) | `rc/railroad-track` — `RemoteRailroadTrack` |
| 9 | Lume that glows in ambient | dive, pilot, field | ambient variant per element | `rc/lume-plots` — `RemoteLumePlots` |

### Hands

| # | Feature | Seen on | In WFF | Component |
| --- | --- | --- | --- | --- |
| 10 | Shaped hands (dauphine, sword, baton, leaf, arrow, skeleton) with a cast shadow | all analog | bitmap hands | `rc/styled-hands` — `RemoteStyledHands` |
| 11 | Second-hand styles (needle, lollipop, counterweight, arrow), sweep or tick | dress, dive, chronograph | bitmap; sweep needs `[SECOND_MILLISECOND]` | `rc/styled-seconds-hand` — `RemoteStyledSecondsHand` |
| 12 | Jewelled hand cap | dress, haute, chronograph | bitmap | `rc/hand-cap` — `RemoteHandCap` |

### Complications

| # | Feature | Seen on | In WFF | Component |
| --- | --- | --- | --- | --- |
| 13 | Date window, day-date, cyclops lens | dress, dive, field | text, no lens | `rc/date-window` — `RemoteDateWindow` |
| 14 | Pointer date | field, haute | per element | `rc/pointer-date` — `RemotePointerDate` |
| 15 | Moon phase, computed from the date | haute, dress | not expressible: no moon source | `rc/moon-phase` — `RemoteMoonPhase` |
| 16 | Power reserve, bound to the battery | haute, pilot | per element | `rc/power-reserve` — `RemotePowerReserve` |
| 17 | Retrograde weekday | haute | transform with an expression | `rc/retrograde-day` — `RemoteRetrogradeDay` |
| 18 | Sub-dials: small seconds, regulator minutes/hours, 24 hours | chronograph, dress, haute | per element | `rc/subdial` — `RemoteSubdial` |
| 19 | Tachymeter scale | chronograph | bitmap | `rc/tachymeter` — `RemoteTachymeterScale` |
| 20 | Dive bezel | dive | bitmap | `rc/dive-bezel` — `RemoteDiveBezel` |
| 21 | GMT bezel and hand | travel, pilot, dive | per element; one zone only | `rc/gmt-bezel` — `RemoteGmtBezel` |
| 22 | World-time city ring over a 24-hour ring that turns with UTC | travel, haute | not expressible: device zone only | `rc/world-time-ring` — `RemoteWorldTimeRing` |
| 23 | Jumping hour with a minute track | haute, minimal | per element | `rc/jumping-hour` — `RemoteJumpingHour` |

### Movements

| # | Feature | Seen on | In WFF | Component |
| --- | --- | --- | --- | --- |
| 24 | Open heart: a balance wheel swinging at 4 Hz | haute, dress | bitmap animation | `rc/balance-wheel` — `RemoteBalanceWheel` |
| 25 | Tourbillon: a cage turning once a minute | haute | bitmap animation | `rc/tourbillon` — `RemoteTourbillon` |

### Digital displays

| # | Feature | Seen on | In WFF | Component |
| --- | --- | --- | --- | --- |
| 26 | Seven-segment digits with ghosted segments | digital LCD | a segment font, no ghosting | `rc/segment-time` — `RemoteSegmentTime` |
| 27 | Binary clock | novelty digital | per element with conditions | `rc/binary-clock` — `RemoteBinaryClock` |
| 28 | Word clock | novelty digital, minimal | per element with conditions | `rc/word-clock` — `RemoteWordClock` |

### Data dials

| # | Feature | Seen on | In WFF | Component |
| --- | --- | --- | --- | --- |
| 29 | Activity rings against goals | smartwatch | complication ranged values | `rc/activity-rings` — `RemoteActivityRings` |
| 30 | Daylight: sunrise to sunset on a 24-hour disc | smartwatch, travel | weather complication only | `rc/daylight-dial` — `RemoteDaylightDial` |

![Every feature component, drawn from its design node with its defaults](../../watchface-remote/renders/features/all-features.png)

## What supports them

- **`WatchFaceTime`** gains `utcOffsetSeconds()`, `utcMinuteOfDay()` (world time) and `moonPhase()`.
  The moon phase is the moon's age in mean synodic months (29.530589 days) since the new moon of
  2024-01-11T11:57Z. That stays within hours of the true phase for decades.
- **`WatchFaceData`** names the values a host supplies: battery, steps, active minutes and calories
  with their goals, sunrise and sunset. Each has a plausible preview default, so a design never
  previews as an empty gauge. `WatchFaceData.source(…)` resolves a design's `level`/`progress`
  string the same way everywhere.
- **`WatchFaceFeatures`** is the single registry. `WatchFaceComponents` lists each entry,
  `RemoteWatchFaceTree` plays it from a design node, and `FeatureManifestTest` writes
  `ui-builder-catalog-remote/features.json`, which `generate.py` turns into catalog builtins. The
  catalog, the player and the composables therefore cannot disagree on a property.
- **Three archetype templates** in the catalog (`dive-watch-face`, `dress-watch-face`,
  `lcd-watch-face`) are made only of scene and feature nodes, and play from their design JSON.

| Dive | Dress | LCD |
| --- | --- | --- |
| ![Dive template](../../watchface-remote/renders/features/template-dive-watch-face.png) | ![Dress template](../../watchface-remote/renders/features/template-dress-watch-face.png) | ![LCD template](../../watchface-remote/renders/features/template-lcd-watch-face.png) |

## Checked at the frozen clock

The renders are played at Thursday 2025-12-18 10:08:32. Tests check what the features show then:
a waning crescent moon, two days before the new moon of 2025-12-20; "IT IS FIVE PAST TEN" on the
word clock; 10:08 on the seven-segment digits; the binary columns; and every feature drawing from
its design node without notes.

The survey also found two bugs in what was already there, both fixed here:

- `WatchFaceTime.digits` truncated unpadded numbers to their last digit, so `h` showed `0` at ten
  o'clock and the 18th showed `8`.
- `dayOfWeek()` passed the player's ISO weekday (Monday = 1) through as WFF's (Sunday = 1), so
  Thursday read `Wed`.

## Generic primitives added for the Pixel survey's gaps

A later pass over Google's Pixel Watch faces ([`pixel-watch-faces.md`](pixel-watch-faces.md),
gap analysis ranks 5, 11–15) found building blocks rather than features missing. Each is generic, an `rc/…` primitive or a value name every primitive
reads:

| Gap | Building block | How |
| --- | --- | --- |
| Label ring turned by a value (rotating bezels, numerals passing a reading point, date wheels) | `rotation` / `rotationSweep` on `rc/scale`, `rc/scale-labels` | The ring is drawn inside a rotation by the value; upright labels are turned back about their own centres so they stay level. Blank `rotation` draws exactly as before. |
| Polygon and star shapes (Material 3 Expressive slot shapes) | `rc/polygon` | A path through 2n (star) or n corners, each corner cut back along its edges and joined with a quadratic through it; full rounding meets mid-edge, giving cookie and scallop shapes. |
| Repeat and pattern fill (woven, mesh, radial capsule patterns) | `rc/repeat` | A dot, capsule, rounded rectangle or line copied round a ring or over a grid, each tilted and alternately turned 90°, the whole set optionally turned by a value. A self-contained shape repeater: a catalog node has no child slots to repeat. |
| Second time zone | `<clock name>@<offset>` in `WatchFaceData.source` / `number` (`hour@+5:30`, `hour24@-8`) | `WatchFaceZone` works from UTC (the device's minute of day less its offset), so `rc/pointer`, `rc/arc` and `rc/value-text` show another zone with no special component. Fixed offsets only: no zone database, no daylight saving. |
| Stateful stopwatch | `stopwatch.*` values and `rc/stopwatch-control` | Three document-owned mutable floats (running, banked seconds, run start) that a click action updates with expressions evaluated at the tap. Remote Compose keeps the state; no host is involved. |
| Time in words | `rc/time-words`, and `words` / `words.exact` in `rc/value-text` | Each word is a choice among constant strings by the hour and minute (`select` chains), so the phrase is real flowing text in any font, on one line or three, five-minute or exact, in any zone. |

What Remote Compose could not do here: the standard profile rejects the long-click modifier
(operation 83 is experimental), so reset is a second pusher rather than a long press on the first;
a pusher's tap region follows its groups' moves but not their turns or scales; and the stopwatch
counts seconds of the local day (the player exposes no epoch seconds precise enough in a float), so
one run lasts under 24 hours.

Each closed gap, these and the player's (live transforms, settings, ambient variants, gradients), is shown on an
original Pixel-style recreation rendered before (at `main`) and after in
[`pixel-watch-faces.md`](pixel-watch-faces.md).

## Not yet covered

- The compose-ui-builder Kotlin exporter needs a case per new `rc/…` id. That follows a release,
  because compose-ui-builder consumes the published `watchface-remote`. Until then, a design using
  these components plays through `RemoteWatchFaceTree`, but does not yet export to Kotlin source.
- Southern-hemisphere moon orientation, per-city daylight saving on the world-time ring, and a
  rotating bezel driven by touch are left for later. The bezel's `rotation` is a constant today.
- `RemoteWatchFaceTree` plays WFF expressions, transforms of every target (`fillWith` presets
  included), `<Condition>`s, gyros, ambient variants of any attribute, gradients, live user
  configurations, bitmaps and bitmap fonts. What it still cannot play is reported through `onNote`:
  - `[UTC_TIMESTAMP]`, which a float cannot hold to the millisecond (and Remote Compose has no
    live epoch value as a long), and so `icuText` / `icuBestText` of a timestamp; text functions
    and bitwise operators play, except a `numberFormat` pattern with `¤`, an exponent, zero
    padding with grouping or a minimum of two or more decimals below a larger maximum, and ICU
    letters beyond the common date and time ones (time zones, week fields, quarters), each noted
    by name; computed text compares (`==`) are noted too;
  - an `<Animation>`'s `fps` and `angleDirection` on a live value after its first play: the
    play from load repeats, steps and turns as the animation says (`repeat` included), but a
    later change of the value eases once, at the player's frame rate, straight to its new value,
    because the document has no clock for when a value last changed;
  - gradients held as raw XML;
  - an AMBIENT `<Variant>` of an `rc/…` component's property other than a colour (its colours
    blend on `watchface.ambient`, and an enclosing group's opacity fades it);
  - `<Photos>` `change` events, except a `TAP` over two or more photos the design ships
    (`watchface.photos.<id>.0`, `.1`, …), which the document steps through itself: the host sets
    `watchface.photos.<id>` to the photo to show;
  - `<Launch>`, and raw WFF.
- Bitmap resources, hand bitmaps, glyph bitmaps and photos are named bitmaps the host supplies
  (`watchface.resource.<name>`, `watchface.photos.<id>`): the document does not carry the design's
  assets, so until a host sets them a placeholder (a faint frame, a white bar for a hand) is drawn.
  A font asset's `family` is passed to the player as a typeface name the host's typeface loader
  resolves.
