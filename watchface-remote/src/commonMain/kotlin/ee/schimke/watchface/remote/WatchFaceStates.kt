@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import ee.schimke.composeai.rccreation.compose.state.RemoteEasing
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteTweenSpec
import ee.schimke.composeai.rccreation.compose.state.clamp
import ee.schimke.composeai.rccreation.compose.state.max
import ee.schimke.composeai.rccreation.compose.state.rf

/**
 * A layout state of the face: one the host switches on by setting a named value, such as a system
 * strip claiming the bottom of the screen. [progress] runs 0 (the face at rest) to 1 (the state's
 * pose) and is animated in the document itself, so the host sets the value once and never tweens
 * it. Nodes move into the state through [WatchFacePose]s.
 *
 * See `docs/design/adaptive-layout.md`.
 */
public class WatchFaceState
internal constructor(
  /** The state's id, as a design's `rc/state-variant` names it. */
  public val id: String,
  /** 0 at rest, 1 in the state's pose; animated whenever the host's value changes. */
  public val progress: RemoteFloat,
  /**
   * The states that outrank this one, highest first ([WatchFaceStates.prioritized]): while one is
   * active, a node yields it before it moves into this one.
   */
  internal val above: List<WatchFaceState> = emptyList(),
) {
  /** The eased stage of [progress] over [start]..[end]: 0 before it, 1 after, smoothstep across. */
  internal fun stage(start: Float = 0f, end: Float = 1f): RemoteFloat {
    val t = clamp((progress - start) / (end - start), 0f, 1f)
    // smoothstep, t * t * (3 - 2t): close to the standard curve, from public operations alone.
    return t * t * (t * -2f + 3f)
  }
}

/** The layout states a host can drive, and the named values it sets for them. */
public object WatchFaceStates {
  /**
   * The height, in face pixels, of a strip the system claims at the bottom of the screen (media
   * controls, a notification peek): 0 when nothing does. The host sets the strip's final height
   * when its own enter animation starts and 0 when its exit starts, never values in between.
   */
  public const val INSET_BOTTOM: String = "watchface.inset.bottom"

  /** 1 when the system asks for no animation ("remove animations"): every state lands at once. */
  public const val MOTION_REDUCED: String = "watchface.motion.reduced"

  /** The id of the [insetBottom] state. */
  public const val INSET_BOTTOM_ID: String = "inset.bottom"

  /** The id of the [expanded] state for complication slot [slot]. */
  public fun expandedId(slot: Int): String = "complication.$slot.expanded"

  /**
   * The named value a host sets to 1 while complication slot [slot] shows an important update (a
   * timer ending, a ride's ETA), and back to 0 when it resolves.
   */
  public fun expandedName(slot: Int): String = "watchface.${expandedId(slot)}"

  /** The default move into or out of an expanded slot: long enough to stage a card's arrival. */
  public const val DEFAULT_EXPANDED_DURATION_MS: Int = 450

  /** The default strip height a bottom-inset pose is authored for: the bottom third of 450. */
  public const val DEFAULT_INSET_BOTTOM: Float = 150f

  /**
   * The default bottom-inset transition, short enough to clear content before a system strip lands.
   */
  public const val DEFAULT_INSET_DURATION_MS: Int = 250

  /**
   * The bottom-inset state: its pose is authored for a strip [authored] face pixels high, and a
   * smaller inset moves content that share of the way. The move takes [durationMillis], and lands
   * at once under reduced motion or in ambient.
   */
  public fun insetBottom(
    authored: Float = DEFAULT_INSET_BOTTOM,
    durationMillis: Int = DEFAULT_INSET_DURATION_MS,
  ): WatchFaceState {
    require(authored > 0f) { "a bottom inset is authored for a positive height, not $authored" }
    val raw = clamp(RemoteFloat.createNamedRemoteFloat(INSET_BOTTOM, 0f) / authored, 0f, 1f)
    return WatchFaceState(INSET_BOTTOM_ID, channel(raw, durationMillis))
  }

  /**
   * Complication slot [slot]'s expanded state: on while the host's [expandedName] value is 1. The
   * move takes [durationMillis], and lands at once under reduced motion or in ambient.
   */
  public fun expanded(
    slot: Int,
    durationMillis: Int = DEFAULT_EXPANDED_DURATION_MS,
  ): WatchFaceState {
    val raw = clamp(RemoteFloat.createNamedRemoteFloat(expandedName(slot), 0f), 0f, 1f)
    return WatchFaceState(expandedId(slot), channel(raw, durationMillis))
  }

  /**
   * [states], highest priority first, gated so at most one pose dominates: while a state is active,
   * every node yields it before moving into a lower one, even a node with no pose in it. An inset
   * arriving while a slot is expanded draws the slot's content back as the inset's comes in, so the
   * face only ever blends its validated poses with its rest pose. Poses use the returned states.
   */
  public fun prioritized(vararg states: WatchFaceState): List<WatchFaceState> {
    val gated = mutableListOf<WatchFaceState>()
    for (state in states) gated += WatchFaceState(state.id, state.progress, gated.toList())
    return gated
  }

  /** Complication slot of an [expandedId], or null for another id. */
  internal fun expandedSlot(id: String): Int? =
    id
      .removePrefix("complication.")
      .removeSuffix(".expanded")
      .takeIf {
        it.length + "complication.".length + ".expanded".length == id.length
      }
      ?.toIntOrNull()

  /**
   * States by the id a design's `rc/state-variant` names, or null for one this build has none for.
   */
  internal fun byId(
    id: String,
    insetBottom: Float = DEFAULT_INSET_BOTTOM,
    insetDurationMillis: Int = DEFAULT_INSET_DURATION_MS,
    expandedDurationMillis: Int = DEFAULT_EXPANDED_DURATION_MS,
  ): WatchFaceState? =
    when (id) {
      INSET_BOTTOM_ID -> insetBottom(insetBottom, insetDurationMillis)
      else -> expandedSlot(id)?.let { expanded(it, expandedDurationMillis) }
    }

  /**
   * Where [id] ranks among a face's states, highest priority first: insets (the system's strip must
   * stay clear), then expanded slots by slot id.
   */
  internal fun rank(id: String): Pair<Int, Int> =
    when (id) {
      INSET_BOTTOM_ID -> 0 to 0
      else -> expandedSlot(id)?.let { 1 to it } ?: (2 to 0)
    }

  /**
   * [raw], 0..1, as an animated progress: a linear tween, so every node's own staging window and
   * easing shape the motion. Under reduced motion or in ambient it takes [raw] as it is.
   */
  private fun channel(raw: RemoteFloat, durationMillis: Int): RemoteFloat {
    val animated = RemoteTweenSpec(durationMillis, RemoteEasing.Linear).animate(raw)
    val snap =
      clamp(
        max(RemoteFloat.createNamedRemoteFloat(MOTION_REDUCED, 0f), WatchFaceAmbient.isAmbient()),
        0f,
        1f,
      )
    return animated + snap * (raw - animated)
  }
}

/**
 * Where a node is in [state]: its offset ([x], [y], face pixels in its parent, as the node's own
 * `x` and `y`) and [scale], each null to keep the node's rest value. The node moves over the part
 * of the state's progress between [windowStart] and [windowEnd], eased in and out, so nodes that
 * make room can move before the node that takes it.
 */
public class WatchFacePose(
  public val state: WatchFaceState,
  public val x: Float? = null,
  public val y: Float? = null,
  public val scale: Float? = null,
  public val windowStart: Float = 0f,
  public val windowEnd: Float = 1f,
  /** The node's opacity in this state, 0..1; null keeps it opaque. */
  public val alpha: Float? = null,
) {
  init {
    require(windowStart in 0f..1f && windowEnd in 0f..1f && windowStart < windowEnd) {
      "a pose's window is a range within 0..1, not $windowStart..$windowEnd"
    }
    require(alpha == null || alpha in 0f..1f) { "a pose's alpha is within 0..1, not $alpha" }
  }

  /** This pose's eased stage: 0 before its window, 1 after it, smoothstep across it. */
  internal fun stage(): RemoteFloat = state.stage(windowStart, windowEnd)
}

/**
 * Each state [poses] name, with the states that outrank them, highest priority first; each with its
 * pose, or null where the node has none in it (it still yields that state). States from no
 * [WatchFaceStates.prioritized] set keep the poses' order.
 */
private fun ranked(poses: List<WatchFacePose>): List<Pair<WatchFaceState, WatchFacePose?>> {
  val order = LinkedHashMap<WatchFaceState, WatchFacePose?>()
  for (pose in poses) {
    for (above in pose.state.above) if (above !in order) order[above] = null
    if (order[pose.state] == null) order[pose.state] = pose
  }
  return order.toList()
}

/**
 * The value a property takes across [poses], from its [rest] value: each pose's eased stage weights
 * its value, and a higher-priority state (an earlier pose, or one [WatchFaceStates.prioritized]
 * ranks above, posed here or not) holds a later one back while it is active, so the weights never
 * sum past 1 and the property stays a blend of its rest value and its poses. [value] picks the
 * property from a pose, null where the pose leaves it at rest.
 */
internal fun posed(
  rest: RemoteFloat,
  poses: List<WatchFacePose>,
  value: (WatchFacePose) -> Float?,
): RemoteFloat {
  rest.constantValueOrNull?.let {
    return posed(it, poses, value)
  }
  if (poses.none { value(it) != null }) return rest
  var result = rest
  var heldBack: RemoteFloat? = null
  for ((state, pose) in ranked(poses)) {
    val stage = pose?.stage() ?: state.stage()
    val weight = heldBack?.let { stage * it } ?: stage
    pose?.let(value)?.let { target -> result = result + weight * (rest * -1f + target) }
    val free = stage * -1f + 1f
    heldBack = heldBack?.let { it * free } ?: free
  }
  return result
}

/** [posed] from a constant [rest] value. */
internal fun posed(
  rest: Float,
  poses: List<WatchFacePose>,
  value: (WatchFacePose) -> Float?,
): RemoteFloat {
  if (poses.none { value(it) != null }) return rest.rf
  var result = rest.rf
  var heldBack: RemoteFloat? = null
  for ((state, pose) in ranked(poses)) {
    val stage = pose?.stage() ?: state.stage()
    val weight = heldBack?.let { stage * it } ?: stage
    pose?.let(value)?.let { target ->
      if (target != rest) result = result + weight * (target - rest)
    }
    val free = stage * -1f + 1f
    heldBack = heldBack?.let { it * free } ?: free
  }
  return result
}

/**
 * [base] (the node's own opacity, null when opaque) faded by [poses]' alpha: unchanged when no pose
 * sets one.
 */
internal fun posedAlpha(base: RemoteFloat?, poses: List<WatchFacePose>): RemoteFloat? {
  if (poses.none { it.alpha != null }) return base
  val posed = posed(1f, poses) { it.alpha }
  return base?.let { it * posed } ?: posed
}
