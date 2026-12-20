# watchface-remote

Watch face components as [Remote Compose](https://developer.android.com/jetpack/androidx/releases/compose-remote)
composables, on rc-players' Compose Multiplatform creation API (`ee.schimke.composeai:rc-creation-compose`),
for the JVM and Kotlin/Wasm.

The component catalog is a **superset of the Watch Face Format's**:

- every element the UI Builder's `wff-watchface` catalog models (`wff/…` ids) has a composable here
  (or, for declarations such as `ColorConfiguration`, a defined meaning), so any WFF design plays as
  Remote Compose;
- components only Remote Compose can draw (`rc/…` ids) let a design go further. A face that uses one
  runs on Remote Compose only, and the WFF exporter refuses it by name.

`WatchFaceComponents` lists them all, with the WFF element each mirrors and whether Remote Compose
draws it faithfully, approximately, or only Remote Compose can.

```kotlin
dependencies {
  implementation(platform("ee.schimke.watchface:watchface-tools-bom:<version>"))
  implementation("ee.schimke.watchface:watchface-remote")
}
```

## Authoring a face with the composables

```kotlin
val bytes: ByteArray = captureRemoteWatchFace {
  RemoteWatchFace(backgroundColor = 0xFF101418) {
    // WFF's components…
    WatchFacePartDraw(WatchFaceShape.ELLIPSE, 9f, 9f, 432f, 432f, stroke = WatchFacePaint.stroke(0xFF2A3441, 6f))
    WatchFaceTimeText("HH:mm", 0f, 175f, 450f, 100f, fontSize = 88f)
    WatchFaceClockHand(WatchFaceHand.HOUR, 219f, 115f, 12f, 120f)
    // …and Remote Compose's own.
    RemoteTickRing()
    RemoteDayProgressRing(radius = 170f)
    RemoteProgressRing(RemoteFloat.createNamedRemoteFloat("steps.fraction", 0f), radius = 150f)
    RemoteSecondsTrail()
  }
}
```

Every component draws in the face's own pixel space (450 x 450 unless `RemoteWatchFace` says
otherwise), as WFF positions elements, and scales to whatever size the player gives the document.
`WatchFaceGroup` moves, turns and scales its children, by constants or by expressions such as
`WatchFaceTime.hourAngle()`. Its `RemoteFloat` overload takes the offset and scale as expressions
too, so a named value the host sets (animated in the document, if wanted) moves or resizes
everything inside the group.

## Playing a UI Builder design without WFF XML

`RemoteWatchFaceTree` takes a `WatchFaceNode` tree — a design document's nodes, with each property
the WFF attribute name the design already carries — and plays it with the composables above. Nothing
writes or parses WFF XML on the way; `captureRemoteWatchFace(root)` returns the `.rc` bytes, in the
browser as well as on a server. What Remote Compose cannot show (a `Launch`, `[UTC_TIMESTAMP]`, raw
WFF) is reported through `onNote` rather than dropped silently.

The tree plays a design live, not as a snapshot:

- WFF expressions compile to Remote Compose expressions (`WffExpressions.kt`): numbers, `+ - * /
  %`, comparisons, `&& || !`, `?:`, the numeric functions (`round`, `floor`, `ceil`, `fract`,
  `abs`, `clamp`, `min`, `max`, `pow`, `sqrt`, `cbrt`, `exp`, `expm1`, `log`, `log2`, `log10`, the
  trigonometric ones, `deg`, `rad`, `rand`), the bitwise `& | ^ ~ << >>` on whole numbers, the text
  functions (`subText`, `textLength`, `numberFormat` with `DecimalFormat`'s digits, grouping,
  decimals, literal text, negative subpatterns, `%` and `‰` — live values round as 32-bit floats;
  ties created by float scaling can round up — `icuText` with the common ICU date letters,
  `icuBestText` with English formats; `WffTextFunctions.kt`) and the data sources: the clock, battery, steps, heart
  rate, the accelerometer, weather, notifications, `[AMPM_STRING]` (`AM`/`PM`, `A`/`P` for
  `_SHORT`), `[COMPLICATION.*]` inside a complication and
  `[CONFIGURATION.<id>]`.
- A `<Transform>` drives any target (`angle`, `x`, `y`, `alpha`, `width`, `height`, `pivotX`,
  `pivotY`, `scaleX`, `scaleY`, an arc's `startAngle` / `endAngle`, a stroke's `thickness`), `TO`
  or `BY`, with its `rotateWith` and `fillWith` presets and its `<Animation>`: its easing, its
  `repeat` (each play starting again from the old value, `-1` for ever), its `fps` (the play
  advancing in whole frames) and an angle's `angleDirection`, played on the document's clock from
  load. A later change of a live value eases straight to it at the player's frame rate. A numeric
  attribute may itself be an expression, a `<Gyro>` offsets by the wrist's tilt, a `<Condition>`
  draws its first true `<Compare>` (else its `<Default>`), and a template's parameters are
  expressions too.
- An AMBIENT `<Variant>` of any attribute (a colour, a size, a stroke's width, a dimming alpha)
  blends to its ambient value on `watchface.ambient`. An `rc/…` component takes them on its colour
  properties (`color`, `trackColor`, …) in its `variants` slot, and is faded by an enclosing
  group's opacity.
- User configurations are named values (below): a host switches a theme, a layout or a boolean
  without capturing the face again. `[CONFIGURATION.<id>.<n>]` colours follow them in `wff/…`
  attributes and `rc/…` components' colours alike.
- Linear, radial and sweep gradients paint fills and strokes, a sweep's start and end angles live
  when they are expressions; a font asset's `family` is passed to
  the player (as is the `family` of `rc/numeral-ring`, `rc/scale-labels`, `rc/value-text`,
  `rc/curved-text` and `rc/time-words`, empty for the player's default), and a host resolves it
  with its typeface loader; bitmaps, hand bitmaps, photos and bitmap font glyphs are named bitmaps the host
  supplies, drawn as placeholders until it does.
- A part-text with `circleStartAngle` (WFF `<TextCircular>`) lays its live template along a circle
  between its start and end angles, by its `align` and `circleDirection`. The circle is a
  constant (a live centre or size is drawn at its default, with a note); the angles may move. Its
  glyph height above and below the baseline is estimated from the font size, and a bitmap font is
  drawn with the default font.

| Analog template | Digital template | A Remote Compose-only face |
| --- | --- | --- |
| ![Analog template](renders/analog-watch-face.png) | ![Digital template](renders/digital-watch-face.png) | ![Remote-only face](renders/remote-only-watch-face.png) |

The first two are `ui-builder-catalog/ui-builder/designs/*.json`, read as node trees and played by
the CMP player in `RemoteWatchFaceRenderTest`; the third uses the `rc/…` components. Regenerate with
`./gradlew :watchface-remote:jvmTest -Pwatchface.remote.renders=watchface-remote/renders`.

## Primitives

Twelve `rc/…` components are building blocks rather than features: each knows nothing of any one
watch and draws from a value, so a face is built by combining them. A power reserve is an arc, a
scale and a pointer; a GMT bezel is a sector, a scale and labels; a ranged-value complication is an
arc bound to its slot.

| Id | Composable | Draws |
| --- | --- | --- |
| `rc/arc` | `RemoteArc` | An arc filling with its value over a track, whole or in segments, either way round: progress rings, gauges, retrograde tracks, segmented battery bars, ranged and goal complications. |
| `rc/weighted-arc` | `RemoteWeightedArc` | A slot's `WEIGHTED_ELEMENTS`, one arc split by weight in the provider's colours. |
| `rc/scale` | `RemoteScale` | Divisions of an arc or circle as lines, dots or triangles, with major marks and skips; optionally turned by a value. |
| `rc/scale-labels` | `RemoteScaleLabels` | Labels spaced round an arc, upright or radial: numerals, bezel numbers, gauge ends. A `rotation` value turns the ring, upright labels staying level, so numerals pass a fixed reading point. |
| `rc/pointer` | `RemotePointer` | A hand turned by its value through any sweep: a gauge needle, a retrograde or sub-dial hand. |
| `rc/sector` | `RemoteSector` | A filled ring or pie slice: a bezel's night half, a zone, a sector dial. |
| `rc/value-text` | `RemoteValueText` | A value as text, with prefix, suffix and decimals; a slot's text or title. |
| `rc/slot-image` | `RemoteSlotImage` | A slot's monochromatic, small or photo image. |
| `rc/polygon` | `RemotePolygon` | A rounded regular polygon or star: hexagons, squircles, stars, Material 3 Expressive "cookie" and scallop shapes (many sides, `innerRadius` near 0.9, `rounding` 1). |
| `rc/repeat` | `RemoteRepeat` | One dot, capsule, rounded rectangle or line copied round a ring or over a grid, each tilted, alternating for a weave, the set optionally turned by a value: radial bursts, meshes, woven patterns. |
| `rc/time-words` | `RemoteTimeWords` | The time in English words, "ten past four", "twenty-two minutes to five": five-minute or exact, one line or three, any zone. |
| `rc/stopwatch-control` | `RemoteStopwatchControl` | A pusher: a tap region that starts and stops, or resets, the face's own stopwatch. |

`rc/scale`, `rc/scale-labels` and `rc/repeat` take an optional `rotation` value (blank for none) and
`rotationSweep`, the degrees the whole ring turns per unit of the value (360 by default, negative
anticlockwise). With `rotation` `hour` and `rotationSweep` `-360`, a numeral ring brings the current
hour to twelve o'clock; with `seconds`, a bezel ticks round once a minute.

Every `value` is read by `WatchFaceData.source`: `hour`, `minute`, `seconds`, `day`, `week`,
`month`, `battery`, `steps`, `activeMinutes`, `calories`, a constant from 0 to 1, a named value, or
a complication slot: `complication.<slot>` is its ranged value as a fraction of its range,
`complication.<slot>.goal` its goal progress, and `complication.<slot>.<field>` any raw field.
Inside a WFF complication layout, `complication` and `complication.<field>` name the enclosing
slot, so one layout serves every slot.

### Value grammar

```
value      := zoned | stopwatch | complication | clock | data | constant | named
zoned      := clock-name "@" offset          e.g. hour@+5:30, hour24@-8, words.exact@+1
offset     := ["+" | "-"] hours [":" minutes] | "Z" | "UTC"     (hours 0–14)
stopwatch  := "stopwatch." ( "elapsed" | "seconds" | "minutes" | "hours" | "tenths" | "running" )
```

| Name | As a source (`rc/arc`, `rc/pointer`, a `rotation`: 0–1) | As a number or text (`rc/value-text`) |
| --- | --- | --- |
| `hour`, `minuteOfHour`, `minute`, `seconds`, `day` | Round a 12-hour dial, the hour, the minute, the day | — |
| `hour24`, `hour12`, `minute`, `second`, `dayOfWeek` | — | The clock's numbers |
| `<clock name>@<offset>` | The same, at that UTC offset (`hour@+5:30` is a GMT hand) | The same (`hour24@-8`, `dayOfWeek@+14` carries the date) |
| `words`, `words.exact` (optionally `@<offset>`) | — | The time in words: "five past ten", "eight minutes past ten" |
| `stopwatch.seconds` / `.minutes` / `.hours` | Over a minute, 30 minutes, 12 hours: sub-dial hands | Whole seconds, minutes and hours shown |
| `stopwatch.elapsed` | Over a minute | Seconds, with fraction (`decimals`) |
| `stopwatch.tenths`, `stopwatch.running` | The tenth's fraction; 1 while running | 0–9; 1 while running |

A zone is a fixed offset from UTC worked out from the device's own offset (`WatchFaceZone`), so it
is right wherever the wearer is; a zone's daylight saving is not applied, and only clock names (not
`dayOfMonth`) take one. The stopwatch (`WatchFaceStopwatch`) is three mutable values the document
keeps itself and an `rc/stopwatch-control` changes with a click action, so it needs no host. It
counts seconds of the local day, so one run lasts under 24 hours; a reset is its own pusher, as the
standard Remote Compose profile has no long-click modifier.

![The new primitives: hour numerals turning past a fixed index, a woven seconds ring, the time in words on a scalloped polygon, a +5:30 hour, a stopwatch register and its pusher](renders/primitives/new-primitives-face.png)

![A face from primitives alone: sector bezel, scale, labels, pointer hands, segmented battery arc, steps gauge, ranged complication](renders/primitives/primitives-face.png)

## Feature components

Thirty more `rc/…` components cover the features a survey of dress, dive, chronograph, pilot, haute
horlogerie, travel, LCD, novelty and smartwatch faces found in common. They include dial finishes
(sunburst, guilloché, fumé, sector, crystal glare), markers (applied indices, numerals, railroad
track, lume), shaped hands, mechanical complications (date and cyclops, pointer date, moon phase,
power reserve, retrograde, sub-dials, tachymeter, dive, GMT and world-time bezels, jumping hour),
movements (an open-heart balance and a tourbillon), digital displays (seven-segment, binary, word
clock) and data dials (activity rings, daylight). The survey, and what WFF can and cannot do for each, is in
[`docs/design/watch-face-features.md`](../docs/design/watch-face-features.md). `WatchFaceFeatures`
is the registry of every `rc/…` component, these thirty, the primitives and the six below: their properties, how
`RemoteWatchFaceTree` draws each, and the call a source exporter writes for each
(`WatchFaceFeatures.Feature.call`), which the `rc-watchface` catalog publishes.

![The surveyed archetypes](renders/features/all-faces.png)

## What a host supplies

| Named value | What it is |
| --- | --- |
| `watchface.ambient` (float) | 1 in ambient, 0 interactive. Plays every `<Variant mode="AMBIENT">`: hides or reveals parts, dims them, and switches colours and sizes. |
| `watchface.complication.<slotId>.text` / `.title` (string) | A complication's text; `--` until set. WFF's `[COMPLICATION.TEXT]` / `[COMPLICATION.TITLE]`. |
| `watchface.complication.<slotId>.value` / `.min` / `.max` / `.target` (float) | A ranged-value or goal complication; WFF's `[COMPLICATION.RANGED_VALUE_*]` and `[COMPLICATION.GOAL_PROGRESS_*]`. Previews as 62 of 0–100 until set. |
| `watchface.complication.<slotId>.elementCount`, `.element.<i>.weight` (float) / `.color` (colour) | A weighted-elements complication, up to six elements; elements from `elementCount` on weigh nothing. |
| `watchface.complication.<slotId>.monochromaticImage` / `.smallImage` / `.photoImage` (bitmap) | A complication's images; WFF's `[COMPLICATION.*_IMAGE]` parts draw them. A faint disc until set. |
| any name an `rc/progress-ring` names | Its progress, 0–1. |
| `watchface.battery` (0–100), `watchface.steps` / `.goal`, `watchface.activeMinutes` / `.goal`, `watchface.calories` / `.goal` | `WatchFaceData`: power reserve and activity rings. Preview defaults until set. |
| `watchface.sunrise`, `watchface.sunset` (minutes after midnight) | `rc/daylight-dial`. |
| `watchface.heartRate`, `watchface.battery.charging`, `watchface.is24Hour`, `watchface.notifications.unread` (float) | `[HEART_RATE]` (72), `[BATTERY_CHARGING_STATUS]` (0), `[IS_24_HOUR_MODE]` (1), `[UNREAD_NOTIFICATION_COUNT]` (3). |
| `watchface.accelerometer.x` / `.y` / `.z` (m/s²), `.angleX` / `.angleY` / `.angleZ` (degrees) | `[ACCELEROMETER_*]`, what a `<Gyro>` tilts by. Previews as a watch held flat (z 9.81, the rest 0). |
| `watchface.weather.<field>` (float), `watchface.weather.conditionName` (string) | `[WEATHER.<FIELD>]`, each segment in lower camel case: `[WEATHER.TEMPERATURE]` is `watchface.weather.temperature` (21), `[WEATHER.HOURS.1.TEMPERATURE]` `watchface.weather.hours.1.temperature`. Defaults in `WatchFaceData.defaults`. |
| `watchface.config.<id>` (float) | A user configuration: a list's or colour configuration's selected option index (0 the first), a boolean's 1 or 0. Defaults to the declared default. Drives `[CONFIGURATION.<id>]`, scene list and boolean switches, and the colours below. A flavor is applied by setting its configurations. |
| `watchface.config.<id>.<n>` (colour) | Colour `n` of colour configuration `<id>`'s selected option, `[CONFIGURATION.<id>.<n>]`. Follows `watchface.config.<id>` until the host sets it. |
| `watchface.resource.<name>` (bitmap) | A design's bitmap resource: a `<PartImage>`'s, a `<ClockHand>`'s, a bitmap font glyph's. A faint frame (a white bar for a hand, tinted by its `tintColor`) until set. |
| `watchface.photos.<id>` (bitmap) | The photo a `<Photos>` of photos configuration `<id>` shows; the host picks it and changes it. |
| `watchface.photos.<id>.<n>` (bitmap) | Photo `n` (0 the first) of those a design ships for `<id>` in `images`. With two or more and `change="TAP"`, the face shows the first and steps to the next on each tap of the photo, a counter the document keeps itself; a host may still replace each one. |
| `watchface.inset.bottom` (face px) | The height of a strip the system claims at the bottom (media controls, a notification peek), 0 when none. Set the final height when the system's own animation starts and 0 when its exit starts, never values in between: the face animates the move itself. Drives the bottom-inset layout state. |
| `watchface.complication.<slot>.expanded` (0 / 1) | 1 while complication slot `<slot>` shows an important update (a timer ending, a ride's ETA), then 0. Set it for the hold period and clear it when the update resolves; set at most one slot. Drives that slot's expanded layout state. |
| `watchface.editing` (0 / 1) | 1 while a watch face editor has a session open on the face, 0 when it closes. While it is 1, clear any expanded slot; insets may stay 0. Drives the editing state, which outranks every other. |
| `watchface.editing.slot` (slot id, or -1) | The complication slot the editor's user is focused on, -1 when none: that slot grows a little and a ring draws round it, cross-fading as the focus moves. |
| `watchface.editing.setting` (index, or -1) | The user-style setting being edited, at the index the face publishes in `adaptive.json`'s `editing.settings`, -1 when none. Drives that setting's editing pose. |
| `watchface.motion.reduced` (float) | 1 when the system asks for no animation: layout states land at once, as they do in ambient. |

## Adaptive layout

A face can move content out of the way when the system claims part of the screen. Phase 1 of
[`docs/design/adaptive-layout.md`](../docs/design/adaptive-layout.md) is the bottom inset: a
`WatchFaceGroup` takes `poses`, one `WatchFacePose` per layout state, and moves into each as the
state's progress runs.

```kotlin
val inset = WatchFaceStates.insetBottom(authored = 150f) // the pose fits a 150 px strip
WatchFaceGroup(x = 160f, y = 318f, poses = listOf(WatchFacePose(inset, y = 222f, windowStart = 0.2f))) {
  // a complication that rises above the strip
}
```

The host sets `watchface.inset.bottom` once; the document animates the move (a 250 ms tween by
default, shaped per group by its window and a smoothstep). A smaller inset moves content that share of the
way. Earlier poses in a group's list hold later ones back, so a group never blends past its poses.

`WatchFaceStates.expanded(slot)` is the state for an important update on a complication slot (a
450 ms move by default). `WatchFaceStates.prioritized(inset, expand2)` gates states by priority:
while a higher one is on, every group yields it before moving into a lower one, even a group with
no pose in it. An inset arriving while slot 2 is expanded draws slot 2's layout back as the inset's
comes in, so the face only blends validated poses with its rest pose. A design's states are gated
for it: the inset, then expanded slots by slot id.
In a design, `rc/layout-states` (in the scene's content) sets the authored strip height and the
durations, and an `rc/state-variant` child of a `wff/group` or `wff/complication-slot` (which
WFF keeps out of groups) is its pose; the
`adaptive-watch-face` template shows both. The WFF lane drops them and plays the face at rest.

`WatchFaceExpandableSlot(state = WatchFaceStates.expanded(2), …, card = …)` grows a complication
slot into a card while the host expands it. Its box morphs from the slot to the card, the compact
layout fades out first and the card's content fades in once the box has nearly grown, all clipped
to the moving box. In a design, `rc/expandable-slot` wraps a `wff/complication-slot` in its
`compact` slot and holds the card's content, which reads the slot's data, in `expanded`. WFF keeps
the compact slot.

`WatchFaceAdaptive.of(design)` is what the face tells its host, published beside the document as
`adaptive.json`: the bottom inset its poses are authored for (`max`, the largest it makes room
for), the slots it may expand, and the channels it reads, highest priority first. A host expands
only the slots listed.

```json
{
  "insets": { "bottom": { "authored": 150, "max": 150, "durationMs": 250 } },
  "expandable": [ { "slot": 2, "durationMs": 450 } ],
  "editing": { "settings": ["style", "accent", "complications"], "durationMs": 300 },
  "channels": ["editing", "editing.slot", "editing.setting", "inset.bottom", "complication.2.expanded"]
}
```

Editing outranks every other state. `WatchFaceStates.editing()` is on for the whole session, and
`WatchFaceStates.editingSetting(i)` while the editor is on setting `i` (a 300 ms move by default),
so a face can fade its hands while complications are edited, say; an editing pose fades or
scales and leaves what is edited where it is. `WatchFaceStates.editingHighlight(slot)` is how far
a slot is focused, 0..1, cross-fading over 250 ms as the focus moves. In a design, an
`rc/state-variant` names `editing` or `editing.setting.<i>`, `rc/layout-states` lists the settings
(`editingSettings`, comma-separated, by index) and `editingDurationMs`, and every complication slot
of a face that takes part in editing grows by 8 % with a ring round it while focused; an
`rc/edit-highlight` in the slot's variants restyles the ring (`shape`, `color`, `stroke`,
`padding`). WFF draws its own highlight and plays the face at rest.

## Remote-Compose-only components

| Id | Composable | Why WFF cannot |
| --- | --- | --- |
| `rc/progress-ring` | `RemoteProgressRing` | One expression drives the sweep and the round moving cap; WFF needs a transform per arc. |
| `rc/day-progress-ring` | `RemoteDayProgressRing` | As above, over the day. |
| `rc/seconds-trail` | `RemoteSecondsTrail` | A frame-rate arc through the minute. |
| `rc/tick-ring` | `RemoteTickRing` | Any number of ticks from one loop; WFF spells each as a rotated group. |
| `rc/curved-text` | `RemoteCurvedText` | Text round a circle at any format version; with `source`, a live string (`complication.<slot>.text` or `.title`, or any `rc/value-text` value), which WFF's `<TextCircular>` shows only inside a complication. |
| `rc/world-clock` | `RemoteWorldClock` | WFF has only the device's own time zone. |
