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
browser as well as on a server. What Remote Compose cannot show (a bitmap resource, a gyro, a
`Launch`, a custom transform expression) is reported through `onNote` rather than dropped silently.

| Analog template | Digital template | A Remote Compose-only face |
| --- | --- | --- |
| ![Analog template](renders/analog-watch-face.png) | ![Digital template](renders/digital-watch-face.png) | ![Remote-only face](renders/remote-only-watch-face.png) |

The first two are `ui-builder-catalog/ui-builder/designs/*.json`, read as node trees and played by
the CMP player in `RemoteWatchFaceRenderTest`; the third uses the `rc/…` components. Regenerate with
`./gradlew :watchface-remote:jvmTest -Pwatchface.remote.renders=watchface-remote/renders`.

## Primitives

Eight `rc/…` components are building blocks rather than features: each knows nothing of any one
watch and draws from a value, so a face is built by combining them. A power reserve is an arc, a
scale and a pointer; a GMT bezel is a sector, a scale and labels; a ranged-value complication is an
arc bound to its slot.

| Id | Composable | Draws |
| --- | --- | --- |
| `rc/arc` | `RemoteArc` | An arc filling with its value over a track, whole or in segments, either way round: progress rings, gauges, retrograde tracks, segmented battery bars, ranged and goal complications. |
| `rc/weighted-arc` | `RemoteWeightedArc` | A slot's `WEIGHTED_ELEMENTS`, one arc split by weight in the provider's colours. |
| `rc/scale` | `RemoteScale` | Divisions of an arc or circle as lines, dots or triangles, with major marks and skips. |
| `rc/scale-labels` | `RemoteScaleLabels` | Labels spaced round an arc, upright or radial: numerals, bezel numbers, gauge ends. |
| `rc/pointer` | `RemotePointer` | A hand turned by its value through any sweep: a gauge needle, a retrograde or sub-dial hand. |
| `rc/sector` | `RemoteSector` | A filled ring or pie slice: a bezel's night half, a zone, a sector dial. |
| `rc/value-text` | `RemoteValueText` | A value as text, with prefix, suffix and decimals; a slot's text or title. |
| `rc/slot-image` | `RemoteSlotImage` | A slot's monochromatic, small or photo image. |

Every `value` is read by `WatchFaceData.source`: `hour`, `minute`, `seconds`, `day`, `week`,
`month`, `battery`, `steps`, `activeMinutes`, `calories`, a constant from 0 to 1, a named value, or
a complication slot: `complication.<slot>` is its ranged value as a fraction of its range,
`complication.<slot>.goal` its goal progress, and `complication.<slot>.<field>` any raw field.
Inside a WFF complication layout, `complication` and `complication.<field>` name the enclosing
slot, so one layout serves every slot.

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
| `watchface.ambient` (float) | 1 in ambient, 0 interactive. Hides `<Variant mode="AMBIENT" target="alpha" value="0">` parts and second hands. |
| `watchface.complication.<slotId>.text` / `.title` (string) | A complication's text; `--` until set. WFF's `[COMPLICATION.TEXT]` / `[COMPLICATION.TITLE]`. |
| `watchface.complication.<slotId>.value` / `.min` / `.max` / `.target` (float) | A ranged-value or goal complication; WFF's `[COMPLICATION.RANGED_VALUE_*]` and `[COMPLICATION.GOAL_PROGRESS_*]`. Previews as 62 of 0–100 until set. |
| `watchface.complication.<slotId>.elementCount`, `.element.<i>.weight` (float) / `.color` (colour) | A weighted-elements complication, up to six elements; elements from `elementCount` on weigh nothing. |
| `watchface.complication.<slotId>.monochromaticImage` / `.smallImage` / `.photoImage` (bitmap) | A complication's images; WFF's `[COMPLICATION.*_IMAGE]` parts draw them. A faint disc until set. |
| any name an `rc/progress-ring` names | Its progress, 0–1. |
| `watchface.battery` (0–100), `watchface.steps` / `.goal`, `watchface.activeMinutes` / `.goal`, `watchface.calories` / `.goal` | `WatchFaceData`: power reserve and activity rings. Preview defaults until set. |
| `watchface.sunrise`, `watchface.sunset` (minutes after midnight) | `rc/daylight-dial`. |
| `watchface.inset.bottom` (face px) | The height of a strip the system claims at the bottom (media controls, a notification peek), 0 when none. Set the final height when the system's own animation starts and 0 when its exit starts, never values in between: the face animates the move itself. Drives the bottom-inset layout state. |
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
In a design, `rc/layout-states` (in the scene's content) sets the authored strip height and the
duration, and an `rc/state-variant` child of a `wff/group` or `wff/complication-slot` (which
WFF keeps out of groups) is its pose; the
`adaptive-watch-face` template shows both. The WFF lane drops them and plays the face at rest.

Named values for faces that move content out of the way (a reserved inset, an expanded
complication, the editor's focus) are proposed in
[`docs/design/adaptive-layout.md`](../docs/design/adaptive-layout.md); none is read yet.

## Remote-Compose-only components

| Id | Composable | Why WFF cannot |
| --- | --- | --- |
| `rc/progress-ring` | `RemoteProgressRing` | One expression drives the sweep and the round moving cap; WFF needs a transform per arc. |
| `rc/day-progress-ring` | `RemoteDayProgressRing` | As above, over the day. |
| `rc/seconds-trail` | `RemoteSecondsTrail` | A frame-rate arc through the minute. |
| `rc/tick-ring` | `RemoteTickRing` | Any number of ticks from one loop; WFF spells each as a rotated group. |
| `rc/curved-text` | `RemoteCurvedText` | Text round a circle at any format version. |
| `rc/world-clock` | `RemoteWorldClock` | WFF has only the device's own time zone. |
