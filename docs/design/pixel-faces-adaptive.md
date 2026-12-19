# Adaptive layout on the Pixel Watch face recreations

Design note, 2026-12-19. How the adaptive layout features of [`adaptive-layout.md`](adaptive-layout.md) (a
bottom inset the system claims, and a complication slot expanded by an important update) would free
space on each of the Pixel Watch face recreations in [`pixel-watch-faces.md`](pixel-watch-faces.md), in the
way that suits each face's style.

Every recreation is an original design in the spirit of a Pixel face, not Google's artwork (see the note at
the top of `pixel-watch-faces.md`). The adaptive variants are generated from them by
[`pixel-faces/make_adaptive.py`](pixel-faces/make_adaptive.py) into
[`pixel-faces/adaptive/designs/`](pixel-faces/adaptive/designs/), and played by `RemoteWatchFaceTree` and
rc-players with watchface-tools 0.19.0. Each picture below shows the face **at rest**, then **with a 150 px
media strip** (the host's `watchface.inset.bottom = 150`; the shaded band shows where the system draws its
strip), then, where the face has one, **half way through expanding a slot** and **with the slot expanded**
(`watchface.complication.<slot>.expanded` at 0.5, then 1). To regenerate:

```
python3 docs/design/pixel-faces/make_adaptive.py
./gradlew :watchface-remote:jvmTest --tests '*PixelRecreationRenderTest*' \
  -Pwatchface.pixel.designs=docs/design/pixel-faces/adaptive/designs \
  -Pwatchface.pixel.renders=docs/design/pixel-faces/adaptive/renders
```

## The four patterns

The strip claims everything below y 300 on a 450 px face, so content has the upper two-thirds of the circle.
How a face makes room follows from what the face *is*:

| Pattern | When it fits | What moves | Faces |
| --- | --- | --- | --- |
| **Stay put** | What is read already sits above the strip, and what the strip covers is continuous decoration | Nothing | Concentric (both) |
| **Lift** | A centred stack of text over a background or ring that is decoration | The stack rises as one; the background stays; the least important line fades | Large Scale, Photos, Weave, Prime |
| **Lift and tighten** | A dense data face, or a big time with data under it | The time scales to about 0.75 and rises; data rows fold up beneath it; what the face shows twice (a steps label beside a steps ring) gives way | Active, Modular, Track, Colourform, Ambient |
| **Shrink the dial** | An analog face | The whole dial (hands, bezel, slots) scales to 0.64 towards 12, so it sits above the strip around its own centre | Field, Expedition, Chronograph, Theme |

Three rules hold across them:

- **Clear before claimed.** What gives way fades over the first 35% of the move (`windowEnd = 0.35`), so it
  is gone before the strip arrives (the strip's own animation is about 300 ms; the face's is 250 ms).
- **Make room first.** Content that moves into space another node vacates starts later
  (`windowStart = 0.15…0.3`), so it never passes through its neighbour. Prime's pill waits for the date to
  fade before rising into its place.
- **The slot stays recognisable.** An expanding slot keeps its own shape, in its colour, as the card's
  cue: instead of fading with the rest of the slot, it shrinks with the growing box into a badge in the
  card's corner (an `rc/expandable-slot`'s `cue`), and the card's title sits beside it. The card's
  colour takes the slot's hue, dark enough that the badge still reads. The move is the expanded state's
  450 ms ease: the slot's text fades first, the box grows out of the slot carrying its shape, and the
  card's text arrives last.
- **Never under the hands.** An analog face cannot move its hands' centre, and a strip over the lower dial
  hides the hands whenever they point down: at 6:30 both are under it. Shrinking the dial is the only move
  that keeps the time readable. The dial finishes shrinking by 60% of the move, so a smaller strip (50 or
  100 px, which the host may send) is cleared too, and text too small to read once shrunk fades first.

## Per face

### Active: lift and tighten, steps card
![Active](pixel-faces/adaptive/compare/active-rings.png)

A data face: the time tightens (0.8) and rises a little, the date follows, and the lower row of dials and the
lower bezel arcs fade before the strip lands. The two upper dials and the upper arcs stay, so the face still
reads as Active. On an update, the steps dial grows into a card across the middle while the time steps back;
its blue progress ring, still showing progress, shrinks into the card's corner beside "Steps today".

### Modular: the cookies rise as a row, battery card
![Modular](pixel-faces/adaptive/compare/modular-cookies.png)

The cookie shapes are the face's signature, so they keep their shapes and rise as a row (0.85) under a
tighter time (0.74). On an update the other cookies give way and the battery cookie grows into a card in a
deep shade of its pink, shrinking as it goes into the card's corner, so the card reads as that cookie.

### Field: shrink the dial
![Field](pixel-faces/adaptive/compare/field-arcs.png)

The dial, its arcs and its two small dials shrink towards 12 together. This leaves the sides of the face
empty: a quieter alternative is to let the strip cover the lower arcs and shrink only to 0.8, accepting
that the hands pass under the strip between 4 and 8 o'clock.

### Track: the ring runs on, the digits tighten
![Track](pixel-faces/adaptive/compare/track-steps.png)

Track's ring is a running track that carries the steps, so it runs on under the strip. The stacked digits
tighten upwards (0.75); the steps label, which the ring already shows, gives way.

### Concentric: stays put
![Concentric](pixel-faces/adaptive/compare/concentric-rings.png)
![Concentric (WFF)](pixel-faces/adaptive/compare/concentric-wff.png)

Concentric is read at 3 o'clock, well above the strip, and its rings are continuous: hiding their lower third
hides nothing that is read. Moving them would break the face's one idea, so it has no layout states.

### Expedition: shrink the dial, labels fade
![Expedition](pixel-faces/adaptive/compare/expedition-gmt.png)

As Field, with the GMT hand and the bezel. Its small data labels (BPM, rain chance) would be 19 px once
shrunk, so they fade first; the hands, bezel and date stay.

### Chronograph: shrink the watch
![Chronograph](pixel-faces/adaptive/compare/chronograph-stopwatch.png)

The lower register and bezel would hide under the strip; the whole watch shrinks, registers and pushers with
it. The tachymeter scale becomes decoration at that size, which is true of a real chronograph too.

### Large Scale: weather tucks under the time
![Large Scale](pixel-faces/adaptive/compare/large-scale-weather.png)

The face is the time and the weather, so both stay: the time a little smaller (0.66), the weather row tucked
under it. Only the rain chance gives way.

### Prime: the words keep the stage, heart-rate card
![Prime](pixel-faces/adaptive/compare/prime-words.png)

The words are the face. They tighten (0.78); the date at the top gives way and the pill rises into its place,
starting only once the date has gone. On an update the pill grows into a card over the words. The pill is
the slot itself, so its rounded box visibly becomes the card and it needs no separate cue.

### Colourform: the south orb gives way
![Colourform](pixel-faces/adaptive/compare/colourform-gradients.png)

The orbs sit on the gradient ring at the compass points and cannot slide round it (a pose moves and scales,
it does not rotate), so the one at 6 o'clock fades. The time tightens a little (0.85) and the battery line
rises under it.

### Weave: the core floats up
![Weave](pixel-faces/adaptive/compare/weave-mesh.png)

The woven ring is decoration; the time, date, orbs and their glows float up inside it, just clear of the
strip.

### Photos: the time rises into the photo
![Photos](pixel-faces/adaptive/compare/photos-album.png)

The photo stays where it is; the time and date rise into it and the battery line gives way. The design's
scrim darkens the bottom of the photo, so the raised time sits on the brighter sky: on a light photo it would
want its own shadow or a scrim that follows it.

### Theme: shrink the dial
![Theme](pixel-faces/adaptive/compare/theme-configuration.png)

As Field; its date would be 15 px once shrunk, so it fades first.

### Ambient: lift and tighten
![Ambient](pixel-faces/adaptive/compare/ambient-variants.png)

A big time over a steps ring: the ring stays, the time tightens (0.78) and rises, the count follows, and the
steps pill (which the ring already shows) gives way.

## What compose-ui-builder's validator says

compose-ui-builder's `WatchFaceAdaptiveValidation` (yschimke/compose-ui-builder#1575) samples each state from
0 to 1 and each pair of states on an 11 × 11 grid, with the same pose maths, and checks the safe area,
overlaps, inset clearance (at 150, 100 and 50 px), text size and durations. Run over these designs, it shaped
them: its first pass found Expedition's labels at 19 px and Theme's date at 15 px once shrunk (now faded
first), dials that only cleared the full strip and not a 50 px one (now finished by 60% of the move), Prime's
words 1.9 px into the strip, and dates scaled below 24 px on Ambient and Colourform (now moved, not scaled).

| Face | Errors | Warnings |
| --- | --- | --- |
| Active | 4 | 2 |
| Modular | 0 | 3 |
| Prime | 0 | 1 |
| The other 12 | 0 | 0 |

The remaining findings, read:

- **Active's 4 errors are the validator's, not the face's.** Its bezel arcs are complication slots whose box
  is a whole 225 px quadrant, though they draw only a thin arc at the edge, so the expanded card "overlaps"
  them. The validator checks a slot's box, not what its layout draws; checking the layout's drawn bounds is
  the follow-up.
- **The warnings are blends.** Modular's, Prime's and Active's warnings appear only when the strip and an
  expansion are both part-way on at once: the gated blend passes the growing card near content that is still
  fading. A host sets at most one at a time (§3.1 of the design), and the inset wins.

## Follow-ups

- **Cues in compose-ui-builder.** Its Remote Compose source export, its WFF export and its validator do not
  know an `rc/expandable-slot`'s `cue` yet. The export should pass it to `WatchFaceExpandableSlot`. WFF
  should draw it at rest, as it was before it became a cue. The validator should check the badge it settles
  into.
- **Slot bounds from the drawn layout.** Use what a slot's layout draws for collisions, not its whole box
  (Active's bezel arcs).
- **Rotation in poses.** Colourform's south orb could slide round the ring to 4 o'clock instead of fading if
  a pose could turn a node about a point.
- **A scrim that follows the text.** Photos would keep its legibility if the scrim moved with the time.
- **These variants in the editor.** The adaptive designs are UI Builder documents: imported into the hosted
  editor (rc-watchface catalog), the Preview's Media strip and Expand slot controls play them, and the export
  writes them as Remote Compose source with their `adaptive.json`.
