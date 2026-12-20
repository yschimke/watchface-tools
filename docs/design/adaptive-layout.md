# Adaptive layout for Remote Compose watch faces

**Status:** design proposal. Two prerequisites have landed: proportional tween reversal in the CMP
player (yschimke/rc-players#1271) and expression-driven group geometry (#140). Phase 1 is not
started.
**Scope:** watch faces authored in the Compose UI Builder (`rc-watchface` catalog). These faces are
played as Remote Compose through `watchface-remote`, with a WFF lane as fallback.
**Constraint:** every move animates inside the Remote Compose document. The host never tweens a value
and nothing depends on WFF.

---

## 0. Summary

**Recommendation: named poses, compiled to animated expressions.**

1. **The host publishes a small set of step-valued named values**, such as
   `watchface.inset.bottom = 150` or `watchface.complication.2.expanded = 1`. It sets the final value
   once and never animates it.
2. **The designer authors *poses*.** A pose is a per-node override of position, size, scale and
   alpha for each *layout state* the face supports: *inset bottom*, *slot 2 expanded*, *editing
   complications*, and so on. The pose lives on the node as a child `rc/state-variant`. This mirrors
   how WFF's own `<Variant mode="AMBIENT">` is already modelled as a child node.
3. **Each state compiles to one animated progress float**, its *channel*. The channel is the clamped
   host value fed through Remote Compose's `animateRemoteFloat` (a linear tween). Every node property
   is then a pure expression of the channels:
   `x = x_rest + ease(stage(p, start, end)) · (x_pose − x_rest)`.
   Staging windows on one shared progress order the moves ("make room before you take it"). Because
   the progress simply runs backwards, the reverse is automatically the mirror image.
4. **Determinism comes from construction.** The layout at any instant is a pure function of a few
   progress values in [0, 1]. The UI Builder can therefore *sample the whole transition space* and
   prove no overlap, round-screen safety and minimum text size, before the face ships.
5. **The WFF lane degrades.** It emits the rest pose only and drops every `rc/state-variant` with a
   note. The system's own overlays (editor highlight, media and notification peeks) then draw over a
   static WFF face, which is what WFF faces do today.

Region- or constraint-based layout (b) is kept, but only as an **authoring assistant**: "auto-arrange
this pose" generates a pose at design time. It never runs as a solver on the watch.

---

## 1. What Remote Compose gives us (and what it does not)

Everything this design relies on, with the file that implements it. The creation API is under
`yschimke/rc-players/third_party/remote-creation-compose/` (`expression/…` and `compose/…`). The
player is under `rc-player/`.

### 1.1 Creation API

| Mechanism | Where | Used for |
| --- | --- | --- |
| `animateRemoteFloat(rf, duration, type, spec, initialValue, wrap)` wraps a float expression in an `AnimatedFloatExpression`, which animates whenever the evaluated input changes | `expression/.../compose/state/RemoteFloatOperations.kt` (~L655) | **The core primitive:** one per channel |
| `RemoteTweenSpec(durationMillis, easing)` and `remoteTween(...)`; `RemoteEasing.Standard / Linear / Accelerate / Decelerate / Anticipate / Overshoot / Bounce / Elastic`, `RemoteEasing.cubic(x1,y1,x2,y2)`, `RemoteEasing.spline(points)` | `expression/.../compose/state/RemoteAnimation.kt` | Public, non-restricted way to build the same animated float |
| `remoteSpring(dampingRatio, stiffness)` (`RemoteSpringSpec`), packed as the five-word spring format | `RemoteAnimation.kt` (~L26, ~L103) | Optional spring channel (§5.4) |
| `animateRemoteFloatAsState(target, spec)` / `animateRemoteDpAsState` | `RemoteAnimation.kt` (~L129, ~L178) | Same thing, in Compose style |
| `cubicEasing(x1, y1, x2, y2, progress)`: cubic Bézier as an *expression*, not an animation | `RemoteFloatOperations.kt` (~L469); presets at ~L612–618 | Per-stage easing inside a staging window |
| `interpolateRemoteFloat(progress, from, to, type, spec, wrap)` | `RemoteFloatOperations.kt` (~L580) | Eased lerp in one call |
| `lerp`, `clamp`, `min`, `max`, `abs`, `selectIfGe/Gt/Le/Lt`, `mad` | `RemoteFloatOperations.kt` | Stage windows, gating, slot equality, reduced-motion bypass |
| `RemoteFloat.createNamedRemoteFloat(name, default)` | used by `watchface-remote/.../WatchFaceTime.kt` (`watchface.ambient`) and `WatchFaceComplicationData.kt` | Reading host values |
| Canvas `translate / rotate / scale` with `RemoteFloat` arguments; `clipRect(left, top, right, bottom: RemoteFloat)` | `compose/.../layout/RemoteCanvas.kt` (~L1050), `RemoteDrawScope.kt` (~L102, ~L529) | Animated position, scale and clip |
| Paint colour alpha as an expression: `color.copy(alpha = RemoteFloat)` | `compose/.../painter/RemotePainter.kt` (~L64) | Animated fades |
| `RemoteModifier.animationSpec(...)`, `animateEnterExit(...)`, `RemoteEnterTransition` / `RemoteExitTransition` (fade, slide, rotate, particle, custom); `AnimationSpec` packs a motion and a visibility channel plus `SEQUENCE` | `compose/.../modifier/AnimateSpecModifier.kt` | Layout-component bounds animation and state-layout visibility. Considered in option (d), not used in phase 1 |

### 1.2 Player (rc-player)

| Behaviour | Where | What it means for us |
| --- | --- | --- |
| A float expression with an animation **re-targets whenever its evaluated target changes**. A tween continues *from the displayed value*; a spring keeps its velocity. The first evaluation settles at the target, so a face never animates in on its first frame | `rc-player/runtime/.../RcFloatExpressionRuntime.kt` | A host step on a named value *is* the animation trigger. No event, no host tween. A mid-flight reversal is continuous |
| Tween easings: standard, accelerate, decelerate, linear, anticipate, overshoot, bounce, elastic, custom cubic and spline. `RcSpringAnimation` ports AndroidX's `SpringStopEngine` | `rc-player/runtime/.../RcFloatAnimation.kt` | Every easing we name is supported |
| Layout `AnimationSpec` motion and visibility timelines, and the exact AndroidX `AnimateMeasure.paint` transforms | `rc-player/runtime/.../RcAnimationTimeline.kt`, `rc-player/compose/.../RcBoundsAnimation.kt` | Option (d) is feasible in rc-player |
| State layouts cross-fade through `RcAnimatedAlternatives`, with shared elements. The player places branches TopStart where upstream centres them ("matching that is a layout change") | `rc-player/compose/.../RcComposePlayer.kt` (~L2336), `RcSharedElements.kt` | A known semantic divergence between players. One reason not to build on state layouts first |
| `withoutDefaultAnimations()` gives every layout component without a spec a disabled one | `rc-player/edit/.../RcWithoutDefaultAnimations.kt` | Canvas transform animation is unaffected; only layout bounds animation is |

### 1.3 Gaps: what Remote Compose lacks today

1. **No delay or sequencing on float animations.** `SEQUENCE` exists only for layout `AnimationSpec`.
   We sequence by *staging windows on one progress value* (§5.2), which is purely expression-level
   and needs no new operation.
2. **An interrupted tween restarted its full duration.** *Fixed in the CMP player:*
   yschimke/rc-players#1271 runs a reversal of a running tween for the share of the interrupted leg
   it retraces (reversed at 90 %, it returns in 90 % of the duration). A same-direction retarget
   still runs the full duration, as AndroidX does. Other players (AndroidX on the watch) keep the
   full-duration behaviour.
3. **`cubicEasing`, `animateRemoteFloat` and `interpolateRemoteFloat` are `@RestrictTo(LIBRARY_GROUP)`.**
   Not a blocker: this is lint-only, and `watchface-remote` already uses restricted operators
   (`RemoteFloat + Float`) under its per-file `@file:Suppress("RestrictedApi")` convention. New
   files follow it.
4. **No "animation settled" callback to the host.** Nothing here needs one, because the host never
   waits. Noted in case a host wants to delay its own strip until the face has cleared.
5. **Text cannot reflow mid-animation.** A grow from short text to card is a box morph plus a content
   cross-fade (§5.3), not a continuous text relayout.
6. **`watchface-remote` held group geometry as plain `Float`.** *Fixed:*
   yschimke/watchface-tools#140 makes the frame's translate, pivots and clip `RemoteFloat`, and adds
   a `WatchFaceGroup` overload taking `x`, `y`, `scaleX` and `scaleY` as expressions. Still open:
   animated alpha (`fade(color, alpha)` is static), which needs paint alpha threaded through the
   components (phase 2).
7. **To verify:** that the AndroidX on-watch player evaluates animated float expressions *inside
   canvas transforms and paint alpha* frame by frame, as rc-player does. rc-player's runtime is
   written to match AndroidX `FloatExpression`, but we need a conformance golden (phase 1 exit
   criterion).

---

## 2. The model: options compared

Each option was judged on five axes:

- **P**: predictability (the same inputs always give the same frames)
- **Pv**: previewability (can the builder show and validate every state and mid-frame?)
- **D**: designer simplicity
- **RC**: Remote Compose feasibility today
- **W**: WFF fallback

### (a) Named layout states with per-node poses and declarative transitions ✅ *recommended, with (c) underneath*

The designer picks a state such as *Inset bottom* and drags things; the builder records the deltas
as `rc/state-variant` children. Transitions are declared per state: duration, easing and a staging
window per node.

- **P: high.** A pose is a constant, and the transition is a fixed function of a progress in [0, 1].
- **Pv: high.** The builder renders each state as a still, scrubs progress, and *samples* the
  transition for validation.
- **D: high.** This is "the face, in another state", which matches how Watch Face Studio and Figma
  variants already work. The designer never writes constraints.
- **RC: high.** Poses compile to `lerp` and `clamp` over one animated float (§1.1).
- **W: clean.** The rest pose is the WFF face.
- **Weakness:** the number of states grows with the number of slots. This is handled by *per-slot
  templated states* (an "expanded" pose authored once per expandable slot) and by priority gating
  (§4.4), not by authoring every combination.

### (b) Region or constraint layout that shrinks, grows or hides by priority

Nodes belong to regions with priorities; a solver reflows them when space shrinks.

- **P: medium to low.** The result depends on content sizes and the solver's tie-breaks. A
  complication whose text gets longer can reflow its neighbours.
- **Pv: medium.** The builder can run the solver, but validation is only as good as the content
  samples tried.
- **D: medium.** Designers reason about priorities and constraints, not about pictures.
- **RC: low.** Remote Compose has row and column layout and bounds animation (`RcBoundsAnimation`),
  but no constraint solver. Priority hiding would have to be precomputed anyway.
- **W: poor.** WFF is absolute-positioned, so a solver result is one more static pose.
- **Kept as:** an *authoring assistant*. "Auto-arrange for inset 150" runs a solver in the builder
  and writes an ordinary pose the designer then adjusts.

### (c) Host-driven named values only, with existing primitives binding to them

The host publishes `watchface.inset.bottom`, and nodes bind `y` to an expression of it, for example
`y = 280 − inset`.

- **P: high**, if the expressions are simple.
- **Pv: medium.** The builder can set values, but "what does it look like" is hidden in expressions.
- **D: low.** It is expression authoring per property, and staging gets hard to read.
- **RC: high.** It is exactly what Remote Compose evaluates.
- **W: clean.** Drop the bindings.
- **Kept as:** the *runtime contract and compilation target* of (a). Designers author poses; the
  compiler writes the (c)-style expressions.

### (d) Remote Compose layout tree with `RemoteStateLayout` and `animationSpec` bounds animation

Re-express the face as layout components (Box/Row) and switch state with a state layout that
animates bounds and enter/exit.

- **P: medium.** The motion depends on the players' lookahead behaviour, and players differ today
  (the alignment divergence noted in `RcComposePlayer.kt`).
- **Pv: medium.** Each player renders a little differently, and a mid-frame cannot be sampled
  without the player.
- **D: medium.**
- **RC: partial.** `watchface-remote` draws the face as canvases in one frame
  (`WatchFace.kt`, `WatchFaceCanvas`), not as a layout tree, so this is a rewrite. Bounds animation
  also forces the lookahead pass on every frame of a transition.
- **W: same as (a).**
- **Kept as:** a later option for **cards** inside an expanded slot, where real text layout matters
  (§8, phase 4).

### Scores

| | P | Pv | D | RC | W |
| --- | --- | --- | --- | --- | --- |
| (a) poses + declarative transitions | ●●● | ●●● | ●●● | ●●● (via c) | ●●● |
| (b) constraint and priority solver | ●○○ | ●●○ | ●●○ | ●○○ | ●○○ |
| (c) named values bound directly | ●●● | ●●○ | ●○○ | ●●● | ●●● |
| (d) RC state layouts | ●●○ | ●●○ | ●●○ | ●●○ | ●●● |

**Decision: (a) as the authoring model, (c) as the compiled form, and (b) as a design-time
generator.**

---

## 3. Named-value contract (host → face)

All values are **floats set as steps**. The host never interpolates. Units are **face pixels**, the
design's own coordinate space (450 × 450 by default): the host converts from device pixels with the
same scale the player applies to the document.

| Named value | Range | Set by | When | Face effect |
| --- | --- | --- | --- | --- |
| `watchface.inset.bottom` | 0 – face height (face px) | The face host (the app or service embedding the RC player), relaying the system | When a system surface claims a bottom strip (media controls, notification peek): set to the strip's **final** height **at the start** of the system's own enter animation. Reset to 0 at the start of its exit | Drives the *Inset bottom* channel |
| `watchface.inset.top` | as above | Face host | Top strip (for example an ongoing-activity chip) | *Inset top* channel (phase 3) |
| `watchface.complication.<slot>.expanded` | 0 / 1 | Face host, by policy | An important update on that slot: a timer ending, a ride ETA, a heart-rate alert from the health service, or a user tap if the face allows it. Set to 1 for the hold period (the host's policy, for example 8 s or until the event resolves), then 0. Only for slots the face **declares expandable** (§3.2) | *Slot `<slot>` expanded* channel |
| `watchface.editing` | 0 / 1 | Watch face editor host | 1 while an editing session is open; 0 when it closes | Gates every editing channel |
| `watchface.editing.slot` | slot id, or −1 | Editor host | The complication slot the user is focused on, −1 when none | Per-slot highlight channels |
| `watchface.editing.setting` | index, or −1 | Editor host | The user-style setting being edited (style, colour, …), as the index the face published (§3.2) | Per-setting editing pose |
| `watchface.motion.reduced` | 0 / 1 | Face host | Mirrors the system "remove animations" accessibility setting | Every channel snaps (§5.5) |
| `watchface.ambient` | 0 / 1 | Face host (exists today) | Ambient entry and exit | Channels snap in ambient; ambient-hidden parts unaffected |

Existing names (`watchface.complication.<slot>.text` and so on, from `WatchFaceComplicationData.kt`)
are unchanged. An expanded card reads richer fields from the same namespace, for example
`.title`, `.text` and `.value`.

### 3.1 Rules for hosts

- **Steps only.** Writing intermediate values would double-animate: the face would tween towards
  each intermediate in turn.
- **Clear before claimed.** The host sets an inset at the *start* of the system strip's enter
  animation. The face's inset transition is authored to be **no longer** than the system's (default
  250 ms against a 300 ms system strip), so content has left the strip before the strip arrives.
- **At most one expanded slot.** If the host sets several, the face's priority order decides
  (§4.4). The host should not rely on that.
- **Editing wins.** While `watchface.editing = 1`, the host should clear `expanded` values and is
  free to leave insets at 0.

### 3.2 What the face publishes back (face → host metadata)

Exported next to the `.rc` document as `adaptive.json` (and in the source export as a `const`
object):

```json
{
  "insets": { "bottom": { "authored": 150, "max": 150, "durationMs": 250 } },
  "expandable": [ { "slot": 2, "durationMs": 450 } ],
  "editing": { "settings": ["style", "accent", "complications"], "durationMs": 300 },
  "channels": ["inset.bottom", "complication.2.expanded", "editing", "editing.slot", "editing.setting"]
}
```

A host reads this to know which slots it may expand, the largest inset the face handles, and the
index of each editing setting. An inset larger than `max` is still allowed: the system strip then
covers content, which is exactly today's behaviour.

---

## 4. UI Builder authoring

### 4.1 New catalog entries (`rc-watchface`)

| Id | Kind | Properties | Notes |
| --- | --- | --- | --- |
| `rc/layout-states` | Declaration, in the scene's `face` slot (beside `configurations`) | `states[]`: `id`, `channel` (`inset.bottom`, `complication.<slot>.expanded`, `editing`, `editing.setting=<i>`, `editing.slot=*`), `authoredValue` (inset px), `durationMs`, `curve` (`tween` \| `spring`), `priority` | One per face. Generates `adaptive.json` |
| `rc/state-variant` | Child of any `wff/group`, `wff/part-*`, `wff/complication-slot` or `rc/*` node, like `wff/variant` and `wff/transform` today | `state` (id), `x`, `y`, `width`, `height`, `scale`, `alpha`, `window` (`start`, `end` in 0–1), `easing` (`standard` \| `decelerate` \| `accelerate` \| `linear` \| `cubic(x1,y1,x2,y2)`) | Absent properties keep the rest value. `width`/`height` only on boxes (slots, part-draw shapes); text sizes change through `scale` |
| `rc/edit-highlight` | Child of `wff/complication-slot` | `shape` (`circle` \| `roundRect`), `stroke`, `color`, `padding` | Drawn only by the editing-slot channel (§5.3). A sensible default exists, so most faces never author one |
| `rc/expandable-slot` | Wraps a `wff/complication-slot` | slots: `compact` (the existing layout) and `expanded` (a card layout bound to `complication` fields); `cardBox` = the expanded rect; `cornerRadius` | Its expanded state and `rc/state-variant` children are generated. Its `compact` layout is all the WFF lane sees |

`RemoteWatchFaceTree.motion()` already walks `wff/variant` and `wff/transform` children. It grows a
third case, `rc/state-variant`, collected into a `poses` list on `Motion`.

### 4.2 State switcher

A segmented control in the canvas toolbar, populated from `rc/layout-states`:

```
┌───────────────────────────────────────────────────────────────────────────┐
│ State: [ Rest ] [ Inset ▾ bottom 150 ] [ Expanded ▾ slot 2 ] [ Editing ▾ ] │
│        ▶ Play   ⟲ Reverse   ├────●─────────┤ p = 0.35   ☐ Ghost rest pose  │
└───────────────────────────────────────────────────────────────────────────┘
```

- Selecting a state shows that pose. Dragging, resizing or fading a node writes an
  `rc/state-variant` for the selected state, never the node's rest properties. Rest is the only
  state in which edits touch the node itself.
- **Ghost rest pose:** rest-pose outlines are drawn under the current pose, with arrows from rest to
  pose.
- **Inspector:** a "State overrides" section lists the node's variants, each with a *reset to rest*
  button, plus the node's staging window as a two-handle range slider over the state's timeline.
- **Timeline lane** (collapsible, under the canvas): one bar per node that moves in the selected
  state, positioned by its window, like a motion editor. Dragging a bar edits `window`.
- **Auto-arrange** (option (b) as a generator): for an inset state, it proposes a pose that clears
  the strip by moving, then scaling, then hiding nodes in reverse `priority`. It writes ordinary
  variants.

### 4.3 Preview controls: simulate and play

Preview controls already drive named values (`UI_BUILDER_WATCH_FACE.md` → "Preview: two surfaces").
This adds:

| Control | Sets | Plays |
| --- | --- | --- |
| **Media strip** | `inset.bottom = 150` for 4 s, then 0 | Through the real `.rc` document in `RcComposePlayer`: the animation is the document's own |
| **Notification peek** | `inset.bottom = 110` for 3 s | Same |
| **Ride ETA / Timer done / HR alert** on slot *n* | Sample `complication.n.*` fields plus `expanded = 1` for 6 s, then 0 | Same |
| **Edit face** | `editing = 1`, then steps through `editing.setting` 0…k and `editing.slot` across the slots, 1.5 s each | Same |
| **Scrub** | Nothing on the host. The builder compiles a *preview variant* in which each channel's `animateRemoteFloat` is replaced by a constant `p` | Exact stills at any progress |
| **Reduced motion** / **Ambient** | `motion.reduced`, `ambient` | Confirms the snap path |
| **Interrupt** | Flips the value back at 50 % of the transition | Shows the reversal (§5.1) |

The Android tab (DWF push) is not involved: these states are Remote Compose only.

### 4.4 Validation (runs on every edit, like `watchFaceCost`)

The validator evaluates the **compiled** layout function, not the authored data, so it validates
exactly what ships.

1. **Sampling.** For each state, p ∈ {0, 1/60, 2/60, …, 1}. For each pair of states that can
   overlap in time, an 11 × 11 grid over (p_a, p_b), because a state cross-fade is a convex blend
   (§5.1).
2. **Round safe area.** Every content box's four corners (rounded-rect corners count at radius
   r_c inset) must lie within a circle of radius 225 − 12 = 213 face px about the centre. A square
   frame uses its own inset rect. *Error.*
3. **Overlap.** For every pair of nodes in the *content* layer, at every sample, their transformed
   boxes must be ≥ 8 face px apart. Layers marked `background` (dial, finishes, ticks) and `overlay`
   (hands, cap) are exempt: hands passing over complications is normal. *Error at a settled pose,
   warning mid-transition* if the intrusion is ≤ 4 px for ≤ 2 samples.
4. **Inset clearance.** At p = 1 of an inset state, no content box may intersect the strip
   `y ≥ H − authoredValue`. It is also checked at the inset values the host may send below the
   authored value: settled at `p = v / authored` for v ∈ {50, 100}. *Error.*
5. **Minimum text size.** Effective size = `fontSize × Π scale` (along the node's group chain,
   p-dependent) must be ≥ 24 face px for any text with alpha > 0.5 at that sample (about 12 sp on a
   227 dp, 450 px face). *Error at a settled pose, warning mid-transition.*
6. **Legibility under fades.** A text node with 0.05 < alpha < 0.5 at a settled pose is a *warning*
   ("half-faded text at rest").
7. **Ordering hints.** If a node's box at p grows into a neighbour's *rest* box before that
   neighbour's window has started, report "make room first: start `left-slot` before `slot-2` or
   delay `slot-2`", with a one-click window fix.
8. **Duration contract.** Inset duration ≤ 250 ms by default (*warning* above, since the system
   strip is about 300 ms). Expand and editing durations between 200 and 600 ms.

Results appear on the canvas as red outlines at the failing frame. The timeline marks the failing
range.

---

## 5. Compilation and transitions

### 5.1 Channels

For each state *s* in `rc/layout-states`:

```text
raw_s   = clamp(named(s.channel) / s.authoredValue, 0, 1)        // insets
        | clamp(named("watchface.complication.2.expanded"), 0, 1)
        | editing · (abs(named("watchface.editing.setting") − i) ≤ 0.5)  // via selectIfLe
anim_s  = animateRemoteFloat(raw_s, duration = s.durationMs/1000, type = LINEAR)
          // equivalently RemoteTweenSpec(durationMs, RemoteEasing.Linear).animate(raw_s)
snap    = max(named("watchface.motion.reduced"), named("watchface.ambient"))
p_s     = selectIfGe(snap, 0.5, raw_s, anim_s)                   // snap: no tween
```

**Priority gating**, so at most one pose dominates. States are listed in priority order:
editing settings, then insets, then expanded slots in ascending slot id.

```text
w_1 = p_1
w_k = p_k · Π_{j<k} (1 − p_j)
```

Σw ≤ 1 always, so every frame is a convex blend of validated poses with the rest pose. During an
interrupt (for example an inset arriving while slot 2 is expanded), slot 2's weight falls *as* the
inset weight rises: the face blends through rest-ward positions, never through an unvalidated
combination. The 11 × 11 grid in §4.4 checks exactly this. A designer who wants a real combined
pose (expanded *and* inset) can add a combined state later (phase 4).

### 5.2 Node properties and staging windows

For a node with rest value `v₀`, and per state a pose value `v_s`, window `[a_s, b_s]` and easing
`E_s`:

```text
stage_s = clamp((p_s − a_s) / (b_s − a_s), 0, 1)
e_s     = E_s(stage_s)                       // eased once
w_s     = e_s · Π_{j<s} (1 − e_j)            // suppressed by this node's own eased stages
v       = v₀ + Σ_s w_s · (v_s − v₀)
```

The easing is applied once, inside `e_s`. Priority suppression uses the same node's eased stages
of the higher-priority states, not their raw channels. A node with no pose in a higher-priority
state `j` still uses `e_j` with the default window [0, 1] and easing, so it yields while `j` is
active. Then `Σ_s w_s = 1 − Π_s (1 − e_s) ≤ 1` for every node: each property is a convex blend of
its rest value and its validated poses, whatever the channels are doing. This is the per-node form
of §5.1's gating, which it replaces at the property level.

- `E_s` is `cubicEasing(x1,y1,x2,y2, stage)` (restricted API) or the public-ops fallback
  `stage·stage·(3 − 2·stage)`, which is close to `standard` for short moves.
- Applied to `x` and `y` (group translate), `scale` (group scale about the node's pivot),
  `width`/`height` (only the morph box of an `rc/expandable-slot` and shapes that draw a box) and
  `alpha` (paint alpha).
- **Reverse symmetry.** When the host clears the value, p runs 1 → 0 and every stage replays
  backwards. The node that moved *last* on the way in moves *first* on the way out. "Make room before
  you take it" on enter becomes "give back before you return" on exit, with no second authored
  transition.
- **Expression cost.** Per animated property, about 8 ops per state. A face with 3 states and 12
  moving properties is about 300 float ops, evaluated only while a channel is animating or a host
  value changes. Compare `rc/seconds-trail`, which evaluates every frame.

### 5.3 Per-scenario compilation

| Scenario | What compiles | Remote Compose ops |
| --- | --- | --- |
| **Expand** | The slot's morph box: `x, y, w, h, cornerRadius` lerp from the slot rect to `cardBox` in window [0.35, 0.85]. Compact content alpha 1 → 0 in [0.25, 0.45]; expanded content alpha 0 → 1 in [0.75, 1.0]; both are clipped to the morph box (`clipRect` with `RemoteFloat` edges). Neighbours move and scale in [0, 0.55] | `animateRemoteFloat`, `clamp`, `lerp`, `cubicEasing`, canvas `translate/scale/clipRect`, `drawRoundRect` with expression geometry, paint alpha |
| **Editing setting *i*** | The per-setting pose (for example complications at alpha 0.45, hands at 0.25) with weight `w_edit,i` | as above |
| **Editing slot highlight** | Per slot *n*: `raw_n = editing · (|editing.slot − n| ≤ 0.5)` and `h_n = selectIfGe(snap, 0.5, raw_n, animateRemoteFloat(raw_n, 0.25 s))`, the same snap path as §5.1, so reduced motion and ambient land at once. The highlight ring draws at alpha `h_n` and stroke width `4·h_n`; the slot scales by `1 + 0.08·h_n` about its centre. Moving the focus from slot 2 to slot 3 makes `h_2` fall while `h_3` rises: a cross-fade, never a jump | one animated float per slot |
| **Inset** | The pose weighted by `w_inset`, with stage windows | as above |

### 5.4 Curves, durations and easing

| State | Default duration | Channel | Per-node easing | Why |
| --- | --- | --- | --- | --- |
| Inset (enter and exit) | 250 ms | Linear tween | `standard` (0.4, 0, 0.2, 1) for moves; `accelerate` for fade-outs | Must finish before the ~300 ms system strip lands |
| Expand | 450 ms | Linear tween | `standard` moves; morph box `decelerate` (0, 0, 0.2, 0.95); content fade-in `decelerate` | A grow reads as an arrival; neighbours clear first |
| Collapse | the same 450 ms (the reverse) | | | Symmetric by construction |
| Editing setting | 300 ms | Linear tween | `standard` | |
| Editing slot highlight | 250 ms | Linear tween | `standard` | Fast enough to follow rotary scrolling |
| Optional spring | — | `remoteSpring(dampingRatio = 1f, stiffness = 380f)` (critically damped, about 0.35 s to settle) | Windows still apply to its 0..1 value | Interruptions keep velocity. **No overshoot** (dampingRatio 1), because an overshoot could break the overlap proof |

Bans enforced by validation: `Overshoot`, `Anticipate`, `Bounce` and `Elastic` on any property that
moves content (decorative alpha only). Overshoot leaves [0, 1] and voids the sampled-safety
argument.

### 5.5 Ambient and reduced motion

`p_s = selectIfGe(snap, 0.5, raw_s, anim_s)` makes every channel jump to its target. There are no
tweens at the ambient frame rate and none under "remove animations". If ambient is entered *during*
a transition, the face lands at the settled pose. Ambient-specific poses are out of scope; existing
`wff/variant` ambient handling is unchanged.

### 5.6 The WFF lane

| Construct | WFF exporter |
| --- | --- |
| `rc/layout-states` | Dropped, with the note "adaptive layout states are Remote Compose only; WFF plays the rest pose" |
| `rc/state-variant` | Dropped per node, noted once |
| `rc/edit-highlight` | Dropped. The WFF editor draws its own slot highlight |
| `rc/expandable-slot` | Emits its `compact` slot as a normal `<ComplicationSlot>`. `expanded` is dropped |

These four are **degrade**, not refuse, so the WFF exporter needs a "drop with note" class
alongside "refuse by name" for `rc/…` components.

**Refuse** only when the rest pose itself is invalid: rest is what WFF ships, so its validation
errors block WFF export as they do today. A design whose rest pose hides required content (a slot
at alpha 0 at rest that exists only in a pose) gets the warning "invisible in WFF".

### 5.7 Kotlin source export (`WatchFaceRemoteComposeExporter`)

It writes the same library calls `RemoteWatchFaceTree` makes, so the golden check (source draws
what the interpreter draws) keeps holding:

```kotlin
@Composable
fun AnalogAdaptiveFace() {
  RemoteWatchFace(backgroundColor = 0xFF0E1319) {
    // rc/layout-states
    val inset = rememberWatchFaceState(WatchFaceStates.insetBottom(authored = 150f), durationMs = 250)
    val expand2 = rememberWatchFaceState(WatchFaceStates.expanded(slot = 2), durationMs = 450)
    val editStyle = rememberWatchFaceState(WatchFaceStates.editingSetting(index = 0), durationMs = 300)
    val states = WatchFaceStatePriority(editStyle, inset, expand2) // gating, §5.1

    WatchFaceGroup(
      x = 70f, y = 175f, width = 100f, height = 100f,
      poses = listOf(
        WatchFacePose(expand2, x = 84f, y = 128f, scale = 0.84f, window = 0f..0.55f),
        WatchFacePose(inset, alpha = 0f, window = 0f..0.4f, easing = WatchFaceEasing.Accelerate),
      ),
      states = states,
    ) { /* slot 1 … */ }
    // …
  }
}
```

`rememberWatchFaceState` returns the channel (`p_s`, §5.1). `WatchFacePose` carries the constants.
`WatchFaceGroup` gains `poses` and `states`, and its `Translate` and `Scale` become `RemoteFloat`.
The catalog publishes the calls for `rc/state-variant` and the other new builtins through
`statusSemantics.remoteComposeSource.calls`, as for every `rc/…` component, so the exporter learns
nothing new by name. `adaptive.json` is written beside the source as
`object AnalogAdaptiveFaceAdaptive { const val JSON = """…""" }`.

---

## 6. Ordering moves so nothing overlaps mid-animation

These rules are enforced by §4.4 check 7 and pre-filled by the builder:

1. **Make room before you take it.** Nodes that *yield* (neighbours that move, shrink or fade) get
   windows that *start* at 0. The node that *grows* starts no earlier than the point where the
   neighbours have yielded at least 60 % of their distance (default 0.35 in a 450 ms state).
2. **Fade out before you shrink past legibility.** Any text whose effective size would fall below
   24 px during a scale gets an alpha window that ends before the scale crosses that size.
3. **Content swaps happen at the extremes.** Compact content leaves before the box is half grown;
   expanded content arrives once the box is ≥ 90 % grown, so text never draws in a box too small to
   hold it. It is clipped to the morph box regardless.
4. **One axis at a time near the rim.** A node near the rim (any corner beyond 180 px from centre)
   moves towards the centre *before* growing. The builder splits its window into a translate window
   and a size window.
5. **Reverse is free.** Because windows replay backwards, no separate exit ordering is authored.
   The validator checks both directions anyway, which are the same samples.

```
progress p   0.0       0.25      0.5       0.75      1.0
             |---------|---------|---------|---------|
neighbours   [====== move/shrink ======]                       standard
titles       [== fade ==]                                      accelerate
compact txt            [= fade =]                              accelerate
morph box                    [======== grow ========]          decelerate
card content                                    [= fade in =]  decelerate
```

---

## 7. Worked examples (450 × 450, round; safe radius 213 about (225, 225))

Boxes are `(x, y, w, h)` in face px. ✓ marks a check done by hand with corner distance √(dx² + dy²)
to the centre.

### 7.1 Analog face, three complications

**Rest.** Dial and ticks (background layer). Hands (overlay layer): hour 120, minute 175,
second 190 long, pivot (225, 225).

| Node | Rest box | Text |
| --- | --- | --- |
| slot 1 (left, circle) | (70, 175, 100, 100) | value 30 px, title 24 px |
| slot 2 (bottom, circle, expandable) | (175, 280, 100, 100) | value 30 px, title 24 px |
| slot 3 (right, circle) | (280, 175, 100, 100) | value 30 px, title 24 px |

Rim check: slot 2's corner (175, 380): dx 50, dy 155 → 163 ✓. Slot 3's corner (380, 275):
155, 50 → 163 ✓.

```
           12                                  12
      .-----------.                       .-----------.
    /               \                   /   (1)   (3)   \       slots 1,3 up+shrink
   |  (1)   ·   (3)  |        →        |        ·        |
   |         \       |                 |  ┌───────────┐  |
    \       (2)     /                   \ │ RIDE  4 min│ /       slot 2 → card
      '-----------'                       '└───────────┘'
        Rest                               Slot 2 expanded
```

#### Scenario 1: slot 2 expands (a ride ETA)

State `expanded.2`, 450 ms.

| Node | Rest | Expanded pose | Window | Notes |
| --- | --- | --- | --- | --- |
| slot 1 | (70, 175, 100, 100), scale 1 | centre (126, 170), scale 0.84 → box (84, 128, 84, 84) | [0, 0.55] | value 30 × 0.84 = 25.2 ✓; the title would be 20.2 ✗, so title alpha → 0 in [0, 0.3] |
| slot 3 | (280, 175, 100, 100) | (282, 128, 84, 84) | [0, 0.55] | same |
| slot 2 morph box | (175, 280, 100, 100), r = 50 | (95, 262, 260, 112), r = 28 | [0.35, 0.85] | |
| slot 2 compact content | alpha 1 | alpha 0 | [0.25, 0.45] | |
| card content | alpha 0 | alpha 1: "RIDE" 24 px, "4 min" 44 px, "Toyota · ABC 123" 24 px | [0.75, 1.0] | bound to `.title`, `.text`, `.value` |
| hands | unchanged | unchanged | — | overlay layer: drawn over the card, as over any complication |

Checks:

- Card corners (95, 374): 130, 149 → 197.7 ✓. (355, 374): same ✓. Top corners at dy 37 ✓.
- Slot 1 corner (84, 128): 141, 97 → 171 ✓.
- Gap from slot 1's bottom (212) to the card top (262) is 50 ✓. Gap from the card's bottom (374)
  to the 6 o'clock tick (starts at y ≈ 395) is 21 ✓.
- Mid-frame at p = 0.45: slot 1's stage is 0.82, eased (smoothstep) ≈ 0.91, so its box is ≈ (85.3, 132, 85.4, 85.4),
  with its bottom at ≈ 217. The morph stage is 0.2; decelerate starts fast, eased ≈ 0.45, so the box
  is ≈ (139, 272, 172, 105). Slot 1's bottom (217) against the morph top (272): clear ✓.
- Collapse: the host sets 0, p runs back, the card content fades first, the box shrinks, then
  slots 1 and 3 return.

#### Scenario 2: editing (setting "complications", focus on slot 3)

States `editing.setting=2` and the slot-3 highlight, 300 ms and 250 ms.

| Node | Rest | Editing pose | Notes |
| --- | --- | --- | --- |
| hands | alpha 1 | alpha 0.25 | So the slots read clearly; positions are unchanged. Editing never moves the thing being edited |
| dial ticks | alpha 1 | alpha 0.6 | |
| slots 1, 2 (unfocused) | alpha 1 | alpha 0.45 | Their positions stay put. The 0.45 is a fade-to-context, exempt from check 6 because editing is a transient state |
| slot 3 (focused, `h₃ → 1`) | (280, 175, 100, 100) | scale 1.08 about (330, 225) → (276, 171, 108, 108) | corner (384, 279): 159, 54 → 168 ✓ |
| highlight ring, slot 3 | alpha 0 | circle centre (330, 225), r 60, stroke 4, accent, alpha 1 | outermost point x = 392 → 167 from centre ✓ |

Moving the focus to slot 2: `h₃` 1 → 0 and `h₂` 0 → 1 over 250 ms. The ring cross-fades from
(330, 225) to (225, 330); it is never drawn in between. For setting "style" (index 0): slots are at
alpha 0.45 and scale 0.92 about their centres; hands and dial are at full strength.

#### Scenario 3: system claims the bottom third (`inset.bottom = 150`, strip y ≥ 300)

State `inset.bottom`, 250 ms. The largest circle inside the round face and above y = 300 − 8 = 292
has centre (225, c) and radius r with r ≤ c and c + r ≤ 292, so r = c = 146. The whole dial scales
to **0.649** about (225, 225) and moves up by 79.

| Node | Rest | Inset pose | Window |
| --- | --- | --- | --- |
| `dial-group` (dial, ticks, hands; the builder wraps them on first use) | (0, 0, 450, 450), scale 1 | scale 0.649, translate y −79 → covers (79, 0, 292, 292) | [0.15, 1.0] |
| slots 1–3 | alpha 1 | alpha 0 | [0, 0.4], accelerate |

Why the slots fade rather than scale: scaled with the dial, their values would be 30 × 0.649 =
19.5 px ✗. The validator flags this, and auto-arrange picks "hide" for priority-low content.

Checks:

- The dial circle's bottom is 292 < 300 ✓.
- The hour hand length is 120 × 0.649 = 78 ✓.
- At a partial inset of 100 (p = 0.667): dial stage (0.667 − 0.15) / 0.85 = 0.61, eased (smoothstep) ≈ 0.66,
  so scale = 1 − 0.66 × 0.351 = 0.768 and the circle bottom = (225 − 0.66 × 79) + 225 × 0.768 ≈ 345.
  The strip at 100 starts at 350 ✓, though with only 5 px to spare. A partial inset sits between
  validated poses; check 4 samples it.

```
      .-----------.                 .-----------.
    /    ·  12  ·   \             /   .-------.   \
   |  (1)   ·   (3)  |     →     |   (  ·/·   )   |      whole dial scales 0.649,
   |         \       |           |    '-------'    |      slots fade
    \       (2)     /             \▓▓▓▓ media ▓▓▓▓/
      '-----------'                 '▓▓▓▓▓▓▓▓▓▓▓'        strip y ≥ 300
```

### 7.2 Digital face, three complications

**Rest:**

| Node | Rest box | Text |
| --- | --- | --- |
| date | (125, 110, 200, 40) | 30 px |
| time | (40, 160, 370, 120) | 112 px |
| slot L | (85, 300, 90, 80) | value 30, title 24 |
| slot C (expandable) | (180, 300, 90, 80) | value 30, title 24 |
| slot R | (275, 300, 90, 80) | value 30, title 24 |

Rim checks: slot L's corner (85, 380): 140, 155 → 208.9 ✓. The time box's corner (40, 280):
185, 55 → 193 ✓.

#### Scenario 1: slot C expands (a timer ending)

`expanded.C`, 450 ms.

| Node | Rest | Pose | Window |
| --- | --- | --- | --- |
| slots L, R | alpha 1, in place | alpha 0, sliding 20 px towards C (L x 85 → 105, R x 275 → 255) | [0, 0.3], accelerate |
| date | (125, 110, 200, 40) @ 30 | (125, 72, 200, 36), scale 28/30 | [0.1, 0.6] |
| time | (40, 160, 370, 120) @ 112 | (70, 120, 310, 100), scale 92/112 = 0.82 | [0.1, 0.6] |
| slot C morph box | (180, 300, 90, 80), r 16 | (68, 250, 314, 108), r 28 | [0.35, 0.85] |
| C compact content | alpha 1 | 0 | [0.25, 0.45] |
| card content | alpha 0 | 1: "TIMER" 24, "0:00" 52, "Pasta" 24 | [0.75, 1.0] |

Checks:

- Card corner (68, 358): 157, 133 → 205.8 ✓.
- Time's bottom (220) to the card top (250) is 30 ✓.
- The date's corner (125, 72): 100, 153 → 182.8 ✓.
- Mid-frame at p = 0.5: time stage 0.8, eased (smoothstep) ≈ 0.90, so its bottom ≈ 226. Morph stage 0.3,
  decelerate ≈ 0.6, so its top ≈ 300 − 0.6 × 50 = 270 ✓.

```
     .---------------.                .---------------.
   /    WED 18         \            /     WED 18        \
  |     10:08           |    →     |      10:08          |
  |  [L]  [C]  [R]      |          |  ┌───────────────┐  |
   \                   /            \ │ TIMER  0:00   │ /
     '---------------'                '└───────────────┘'
```

#### Scenario 2: editing (setting "complications", focus on slot L)

| Node | Pose |
| --- | --- |
| time, date | alpha 0.35, positions unchanged |
| slots C, R | alpha 0.45 |
| slot L | scale 1.08 about (130, 340) → (81.4, 296.8, 97.2, 86.4); corner (81.4, 383.2): 143.6, 158.2 → 213.6. **Validator: 0.6 px outside the safe radius ✗.** The fix it offers is a smaller focus scale for rim slots: 1.05 gives (82.75, 298, 94.5, 84), corner (82.75, 382): 142.25, 157 → 211.9 ✓ |
| highlight, slot L | roundRect (77, 292, 106, 96), r 20, stroke 4 → the outer corner after radius (r 20 cuts the corner by ≈ 5.9 along the diagonal) ≈ 204 ✓ |

This example shows the round-screen rule doing its job on a perfectly ordinary "scale up the focused
slot" request.

For setting "style": the time at full strength and scale 1.0, the complications at alpha 0.45, the
date at 0.6.

#### Scenario 3: bottom inset 150 (strip y ≥ 300)

`inset.bottom`, 250 ms. The complications move up into a row; they are not scaled, so they stay
legible.

| Node | Rest | Pose | Window |
| --- | --- | --- | --- |
| date | (125, 110, 200, 40) @ 30 | (125, 72, 200, 32), scale 26/30 | [0, 0.7] |
| time | (40, 160, 370, 120) @ 112 | (90, 112, 270, 90), scale 84/112 = 0.75 | [0, 0.7] |
| slot L | (85, 300, 90, 80) | (80, 210, 90, 80): translate only, value and title unchanged | [0.2, 1.0] |
| slot C | (180, 300, 90, 80) | (180, 210, 90, 80) | [0.2, 1.0] |
| slot R | (275, 300, 90, 80) | (280, 210, 90, 80) | [0.2, 1.0] |

Checks:

- The date's corner (125, 72) → 182.8 ✓.
- Time's bottom (202) to the slots' top (210) is 8 ✓.
- The slots' bottom (290) is 10 above the strip ✓.
- Slot L's corner (80, 290): 145, 65 → 159 ✓; slot R's (370, 290) is the same ✓. The slots are 10 px
  apart (gap ≥ 8 ✓).
- The time at 84 px, the date at 26 px, the values at 30 px and the titles at 24 px are all ≥ 24 ✓.
- The pose uses only translate and scale, so it is the phase 1 fixture (§8.3).
- Ordering: time and date start first (they vacate y 210–280 before the slots arrive). At p = 0.4,
  time stage 0.57, eased (smoothstep) ≈ 0.60, so its bottom ≈ 280 − 0.60 × 78 = 233. Slot stage
  0.25, eased ≈ 0.16, so the slot top ≈ 300 − 0.16 × 90 = 286 ✓.

```
     .---------------.               .---------------.
   /    WED 18         \           /    WED 18         \
  |     10:08           |   →     |     10:08           |
  |                     |         |   [L]  [C]  [R]     |
   \  [L]  [C]  [R]    /           \▓▓▓▓▓ media ▓▓▓▓▓▓/
     '---------------'               '▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓'
```

---

## 8. Risks, open questions and phases

### 8.1 Risks

| Risk | Mitigation |
| --- | --- |
| The AndroidX on-watch player does not animate expressions in canvas transforms or paint alpha exactly like rc-player | Phase 1 exit criterion: a conformance golden. Record the same document in both players at t = 0, 125, 250 ms after a step, with zero-pixel tolerance |
| Restricted APIs (`cubicEasing`, `animateRemoteFloat`) | Use the public `RemoteTweenSpec.animate`; the smoothstep fallback for easing |
| Host misuse: ramping values, or setting several expanded slots | The contract says steps (§3.1). The gating makes several slots safe but unhelpful. The builder's simulate controls model correct hosts |
| Expression growth on big faces | About 8 ops per property per state. Report it in `watchFaceCost` like other memory costs |
| A designer authors a pose that is valid only at p = 1 | The validator samples every p and the combined-state grid |
| Interrupted tweens run the full duration again | Spring channel (phase 4); acceptable meanwhile |
| Editing semantics differ by platform (who sends `editing.*`?) | The host contract is explicit; `push-app` or the face host implements it in phase 3 |
| Partial-alpha `rc/` components | Done (#170): a group's fixed alpha joins the frame alpha that every `rc/` canvas applies as a layer; live alpha already reached them that way |

### 8.2 Open questions

1. Should `inset.*` carry a **shape** (strip vs. circular cut-out at the bottom) for future system
   surfaces? The proposal assumes a horizontal strip.
2. Which **policy owns expansion**? A face-host heuristic, a complication data flag in a future Wear
   API, or the face itself through a threshold on a ranged value (for example HR > 150 could set
   expanded *inside* the document, needing no host)? The last is attractive: it is a pure expression
   and also fits the "no host tween" rule. The proposal allows both, since a channel input can be an
   expression, not only a named value.
3. Should editing poses be allowed to **move** content, beyond fading and scaling? The
   recommendation is no, by default: show what is edited where it lives.
4. **Combined states** (expanded during inset): authored combinations, or always gate? Gate in
   phases 1–3, then decide from real faces.
5. Is **24 face px** the right minimum for every frame size? It should probably scale with
   `environment.widthDp` (24 at 227 dp).

### 8.3 Phased plan

**Phase 1 (small): one channel, end to end.**

- `watchface-remote`:
  - ~~`WatchFaceTransform.Translate` takes `RemoteFloat`~~: done in #140, with a `RemoteFloat`
    `WatchFaceGroup` overload for `x`, `y`, `scaleX` and `scaleY`.
  - Add `rememberWatchFaceState(insetBottom)` (clamp, then `RemoteTweenSpec(250, Linear).animate`,
    then the snap select).
  - Add `WatchFacePose(state, x, y, scale, window)`.
  - `WatchFaceGroup(poses = …)` with smoothstep easing.
  - Translate and scale only: no alpha, no box morph.
- `RemoteWatchFaceTree`: read `rc/state-variant` (state `inset.bottom` only) under `wff/group`.
- Catalog: `rc/layout-states` (one state kind) and `rc/state-variant` (x, y, scale, window). Publish
  the source calls.
- `ui-builder-export`: the WFF lane drops both with a note (the new "degrade" class); the Kotlin
  exporter emits `poses`; add goldens.
- Builder:
  - The state switcher with *Rest* and *Inset bottom*.
  - The *Media strip* simulate button, played by the real player through the named value.
  - Validation checks 2 (round), 3 (overlap, settled poses only) and 4 (inset clearance).
- Host: document `watchface.inset.bottom` in the README's "What a host supplies".
- Exit criteria:
  - Digital example §7.2 scenario 3 as a design fixture and golden.
  - The rc-player vs. AndroidX conformance check (§8.1 row 1).

**Phase 2: fades, staging and expansion.**

- Paint alpha as `RemoteFloat` (including `rc/` children); staging windows with
  `cubicEasing`-or-smoothstep.
- ~~`rc/expandable-slot` with the morph box (`drawRoundRect` and `clipRect` with expression
  geometry) and the content cross-fade~~: `WatchFaceExpandableSlot`.
- ~~The `complication.<slot>.expanded` channel and priority gating~~: done
  (`WatchFaceStates.expanded`, `WatchFaceStates.prioritized`; a design's states gate the inset
  above expanded slots). ~~`adaptive.json`~~: `WatchFaceAdaptive.of(design).toJson()`; the
  `editing` entry arrives with phase 3.
- ~~The validator's sampled mid-transition checks, minimum text size and ordering hints; the
  timeline lane; the scrub preview variant~~: compose-ui-builder's `WatchFaceAdaptiveValidation`
  and the rc-watchface Preview's timeline lane. The scrub needs no compiled variant: the Preview
  sets the state's value with `watchface.motion.reduced` on, so the channel lands at once.

**Phase 3: editing.**

- ~~The `watchface.editing*` channels, per-slot highlight floats, `rc/edit-highlight`, per-setting
  poses~~: `WatchFaceStates.editing`, `editingSetting(i)` and `editingHighlight(slot)`, ranked above
  insets and expanded slots; `rc/edit-highlight`; `adaptive.json`'s `editing` entry. The ring keeps
  its stroke width and fades in (rather than growing its stroke with the highlight).
- The *Edit face* simulation. The host implementation in the face host or `push-app` editor.

**Phase 4: polish.**

- Spring channels, reduced-motion verification, `inset.top`.
- Auto-arrange (the option (b) generator), combined states.
- Optional real text layout inside expanded cards via layout components (option (d)) once
  player semantics converge.
