@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import ee.schimke.composeai.rccreation.compose.state.RemoteEasing
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteTweenSpec
import ee.schimke.composeai.rccreation.compose.state.abs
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

  /** 1 while the watch face editor has an editing session open on this face, 0 when it closes. */
  public const val EDITING: String = "watchface.editing"

  /** The complication slot the editor's user is focused on, or -1 when none is. */
  public const val EDITING_SLOT: String = "watchface.editing.slot"

  /**
   * The user-style setting the editor is on, as the index the face publishes in `adaptive.json`'s
   * `editing.settings`, or -1 when none is.
   */
  public const val EDITING_SETTING: String = "watchface.editing.setting"

  /** The id of the [editing] state: the whole editing session, whatever setting is on. */
  public const val EDITING_ID: String = "editing"

  /** The id of the [editingSetting] state for the face's setting [index]. */
  public fun editingSettingId(index: Int): String = "editing.setting.$index"

  /** The default move into or out of an editing pose. */
  public const val DEFAULT_EDITING_DURATION_MS: Int = 300

  /**
   * The default cross-fade of a slot's editing highlight: fast enough to follow a rotary scroll.
   */
  public const val DEFAULT_HIGHLIGHT_DURATION_MS: Int = 250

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
   * The editing state: on while the editor has a session open ([EDITING] is 1), whatever setting is
   * on. Poses in it hold for the whole session. The move takes [durationMillis], and lands at once
   * under reduced motion or in ambient.
   */
  public fun editing(durationMillis: Int = DEFAULT_EDITING_DURATION_MS): WatchFaceState =
    WatchFaceState(EDITING_ID, channel(editingOn(), durationMillis))

  /**
   * The face's user-style setting [index] being edited: on while a session is open with
   * [EDITING_SETTING] at [index]. Moving from one setting to the next cross-fades their poses.
   */
  public fun editingSetting(
    index: Int,
    durationMillis: Int = DEFAULT_EDITING_DURATION_MS,
  ): WatchFaceState {
    require(index >= 0) { "an editing setting's index is 0 or more, not $index" }
    val raw = editingOn() * isIndex(EDITING_SETTING, index)
    return WatchFaceState(editingSettingId(index), channel(raw, durationMillis))
  }

  /**
   * How far complication slot [slot] is highlighted for editing, 0..1: 1 while a session is open
   * with the user focused on it ([EDITING_SLOT]). Moving the focus fades one slot's highlight out
   * as the next fades in, over [durationMillis]; it lands at once under reduced motion or in
   * ambient.
   */
  public fun editingHighlight(
    slot: Int,
    durationMillis: Int = DEFAULT_HIGHLIGHT_DURATION_MS,
  ): RemoteFloat = channel(editingOn() * isIndex(EDITING_SLOT, slot), durationMillis)

  private fun editingOn(): RemoteFloat =
    clamp(RemoteFloat.createNamedRemoteFloat(EDITING, 0f), 0f, 1f)

  /** 1 when the host's [name] holds [index], 0 when it holds another whole number (-1 included). */
  private fun isIndex(name: String, index: Int): RemoteFloat =
    clamp(abs(RemoteFloat.createNamedRemoteFloat(name, -1f) - index.toFloat()) * -1f + 1f, 0f, 1f)

  /** The setting index of an [editingSettingId], or null for another id. */
  internal fun editingSettingIndex(id: String): Int? =
    id.removePrefix("editing.setting.").takeIf { it != id }?.toIntOrNull()?.takeIf { it >= 0 }

  /**
   * [states], highest priority first, gated so at most one pose dominates: while a state is active,
   * every node yields it before moving into a lower one, even a node with no pose in it. An inset
   * arriving while a slot is expanded draws the slot's content back as the inset's comes in, so the
   * face only ever blends its validated poses with its rest pose. Poses use the returned states.
   */
  public fun prioritized(vararg states: WatchFaceState): List<WatchFaceState> {
    val gated = mutableListOf<WatchFaceState>()
    for (state in states) {
      // The editing states are one tier: the session and each setting are on together, so none
      // holds another back (a node with both poses lets its setting's win, see [editingPoses]).
      // Every state below them yields to them all.
      val above = if (isEditing(state.id)) gated.filter { !isEditing(it.id) } else gated.toList()
      gated += WatchFaceState(state.id, state.progress, above)
    }
    return gated
  }

  /** Whether [id] is the editing session or one of its settings. */
  internal fun isEditing(id: String): Boolean = id == EDITING_ID || editingSettingIndex(id) != null

  /**
   * [poses] as a node holding both a session pose and setting poses moves: its setting's pose
   * replaces the session's while one of the node's own settings is on, rather than adding to it.
   */
  internal fun editingPoses(poses: List<WatchFacePose>): List<WatchFacePose> {
    val settings = poses.map { it.state }.filter { editingSettingIndex(it.id) != null }
    if (settings.isEmpty() || poses.none { it.state.id == EDITING_ID }) return poses
    return poses.map { pose ->
      if (pose.state.id != EDITING_ID) pose
      else
        WatchFacePose(
          WatchFaceState(pose.state.id, pose.state.progress, pose.state.above + settings),
          pose.x,
          pose.y,
          pose.scale,
          pose.windowStart,
          pose.windowEnd,
          pose.alpha,
        )
    }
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
    editingDurationMillis: Int = DEFAULT_EDITING_DURATION_MS,
  ): WatchFaceState? =
    when (id) {
      INSET_BOTTOM_ID -> insetBottom(insetBottom, insetDurationMillis)
      EDITING_ID -> editing(editingDurationMillis)
      else ->
        editingSettingIndex(id)?.let { editingSetting(it, editingDurationMillis) }
          ?: expandedSlot(id)?.let { expanded(it, expandedDurationMillis) }
    }

  /**
   * Where [id] ranks among a face's states, highest priority first: editing (the session, then its
   * settings by index), which the host keeps clear of every other state; then insets (the system's
   * strip must stay clear); then expanded slots by slot id.
   */
  internal fun rank(id: String): Pair<Int, Int> =
    when (id) {
      EDITING_ID -> 0 to 0
      INSET_BOTTOM_ID -> 1 to 0
      else ->
        editingSettingIndex(id)?.let { 0 to it + 1 }
          ?: expandedSlot(id)?.let { 2 to it }
          ?: (3 to 0)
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
