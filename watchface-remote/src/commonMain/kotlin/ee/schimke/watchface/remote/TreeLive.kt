@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import ee.schimke.composeai.rccreation.compose.state.CUBIC_ACCELERATE
import ee.schimke.composeai.rccreation.compose.state.CUBIC_CUSTOM
import ee.schimke.composeai.rccreation.compose.state.CUBIC_DECELERATE
import ee.schimke.composeai.rccreation.compose.state.CUBIC_LINEAR
import ee.schimke.composeai.rccreation.compose.state.CUBIC_OVERSHOOT
import ee.schimke.composeai.rccreation.compose.state.CUBIC_STANDARD
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteTimeVariables
import ee.schimke.composeai.rccreation.compose.state.abs
import ee.schimke.composeai.rccreation.compose.state.animateRemoteFloat
import ee.schimke.composeai.rccreation.compose.state.clamp
import ee.schimke.composeai.rccreation.compose.state.cubicEasing
import ee.schimke.composeai.rccreation.compose.state.floor
import ee.schimke.composeai.rccreation.compose.state.interpolateRemoteFloat
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.selectIfGt
import ee.schimke.composeai.rccreation.compose.state.selectIfLe
import ee.schimke.composeai.rccreation.compose.state.selectIfLt

/**
 * A node's attributes as Remote Compose plays them: each numeric attribute its literal or its
 * expression, then its ambient `<Variant>` blended in on `watchface.ambient`, then its
 * `<Transform>`s in document order (`mode="TO"` replacing, `BY` adding, an `<Animation>` easing the
 * change), then a `<Gyro>`'s offset. [modifiers] are the transforms, variants and gyros that apply:
 * the node's own, and for an arc or a stroke the enclosing part's or shape's. [targets] maps a
 * transform target to the attribute it drives here (`thickness` is a part's `strokeWidth`).
 */
internal class LiveNode(
  val node: WatchFaceNode,
  val props: Props,
  val context: TreeContext,
  modifiers: List<WatchFaceNode> = ownModifiers(node),
  private val targets: Map<String, String> = emptyMap(),
) {
  private val transforms = modifiers.filter { it.component == "wff/transform" }
  private val variants = modifiers.filter {
    it.component == "wff/variant" &&
      (context.props(it)["mode"] ?: "AMBIENT").equals("AMBIENT", ignoreCase = true)
  }
  private val gyros = modifiers.filter { it.component == "wff/gyro" }
  private val numbers = mutableMapOf<String, RemoteFloat?>()

  init {
    for (variant in modifiers.filter { it.component == "wff/variant" } - variants.toSet()) {
      context.note(variant, "only an AMBIENT variant is played")
    }
  }

  /** The ambient `<Variant>` of [attribute], if any. */
  fun variant(attribute: String): WatchFaceNode? = variants.lastOrNull {
    context.props(it)["target"] == attribute
  }

  /** Whether anything but the literal decides [attribute]: an expression, a transform, a gyro. */
  fun moves(attribute: String): Boolean =
    number(attribute, null, withVariant = false)?.constantValueOrNull == null &&
      number(attribute, null, withVariant = false) != null

  /**
   * [attribute] as an expression, [default] when the node leaves it out; null when it is unset and
   * has no default. [withVariant] false leaves an ambient variant out, for an `alpha` the caller
   * hides or shows by itself.
   */
  fun number(attribute: String, default: Float?, withVariant: Boolean = true): RemoteFloat? =
    numbers.getOrPut("$attribute:$withVariant:$default") {
      var value = literal(attribute) ?: default?.rf
      if (withVariant) {
        variant(attribute)?.let { v ->
          val ambient = expression(v, context.props(v)["value"], "the ambient `$attribute`")
          if (ambient != null) value = ambientMix(value ?: 0f.rf, ambient)
        }
      }
      for (transform in transforms) {
        val p = context.props(transform)
        val target = targets[targetOf(p)] ?: targetOf(p)
        if (target != attribute) continue
        val before = value ?: unsetDefault(attribute)
        val change = transformValue(transform, p, before) ?: continue
        // A fillWith preset sets the angle; `custom` (or none) is the transform's own value.
        val preset = p["fillWith"]?.trim()?.takeIf { it.isNotEmpty() && it != "custom" }
        val to = if (p["mode"] == "BY" && preset == null) before + change else change
        value = animated(transform, to, before, attribute)
      }
      for (gyro in gyros) {
        val expression = context.props(gyro)[attribute]?.takeIf { it.isNotBlank() } ?: continue
        val offset = expression(gyro, expression, "the gyro's `$attribute`") ?: continue
        value =
          if (attribute == "alpha") clamp(offset, 0f, 255f)
          else (value ?: unsetDefault(attribute)) + offset
      }
      value
    }

  /** [attribute] as a number, [default] when unset. */
  fun float(attribute: String, default: Float): RemoteFloat = number(attribute, default)!!

  /** [attribute]'s value when it is a constant, else null. */
  fun constant(attribute: String, default: Float?): Float? =
    number(attribute, default)?.constantValueOrNull

  /**
   * Colour attribute [attribute], a user configuration's when it names one, blended with its
   * ambient variant's; null when unset.
   */
  fun color(attribute: String): RemoteColor? {
    val base = props.remoteColor(attribute)
    val v = variant(attribute) ?: return base
    val ambient = props.remoteColorOf(context.props(v)["value"]) ?: return base
    return ambientMix(base ?: RemoteColor(0), ambient)
  }

  /** The attribute's literal or expression, before variants and transforms. */
  private fun literal(attribute: String): RemoteFloat? {
    val raw = props[attribute]?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    raw.toFloatOrNull()?.let {
      return it.rf
    }
    return expression(node, raw, "`$attribute`")
  }

  /** [text] compiled, or null (and a note naming [what]) when Remote Compose cannot play it. */
  fun expression(at: WatchFaceNode, text: String?, what: String): RemoteFloat? {
    val t = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    t.toFloatOrNull()?.let {
      return it.rf
    }
    return try {
      context.compiler.number(t)
    } catch (e: WffExpressionException) {
      context.note(at, "$what is `$t`: ${e.message}; drawn at its static value")
      null
    }
  }

  private fun transformValue(
    transform: WatchFaceNode,
    p: Props,
    before: RemoteFloat,
  ): RemoteFloat? {
    val fill = p["fillWith"]?.trim()?.takeIf { it.isNotEmpty() && it != "custom" }
    if (fill != null) return fillWith(transform, fill)
    val preset = p["rotateWith"]?.trim()?.takeIf { it.isNotEmpty() && it != "custom" }
    if (preset != null) {
      return when (preset) {
        "hour" -> WatchFaceTime.hourAngle()
        "minute" -> WatchFaceTime.minuteAngle()
        "second-ticking" -> WatchFaceTime.secondAngleTicking()
        "second-sweep" -> WatchFaceTime.secondAngleSweep()
        else -> {
          context.note(transform, "rotateWith `$preset` is not a preset; drawn at its static value")
          null
        }
      }
    }
    val value = p["value"]
    if (value.isNullOrBlank()) {
      context.note(transform, "a transform with no value is drawn at its static value")
      return null
    }
    return expression(transform, value, "a `${targetOf(p)}` transform")
  }

  /**
   * A `fillWith` preset: the arc's `endAngle` swept from its `startAngle` towards its own static
   * `endAngle` by a fraction 0..1, the expression the WFF exporter writes for it.
   */
  private fun fillWith(transform: WatchFaceNode, preset: String): RemoteFloat? {
    val fraction =
      when (preset) {
        "ranged-value" ->
          "([COMPLICATION.RANGED_VALUE_VALUE] - [COMPLICATION.RANGED_VALUE_MIN]) / " +
            "([COMPLICATION.RANGED_VALUE_MAX] - [COMPLICATION.RANGED_VALUE_MIN])"
        "goal-progress" ->
          "[COMPLICATION.GOAL_PROGRESS_VALUE] / [COMPLICATION.GOAL_PROGRESS_TARGET_VALUE]"
        "battery" -> "[BATTERY_PERCENT] / 100"
        "steps-goal" -> "[STEP_PERCENT] / 100"
        else -> {
          context.note(transform, "fillWith `$preset` is not a preset; drawn at its static value")
          return null
        }
      }
    val f = expression(transform, fraction, "fillWith `$preset`") ?: return null
    val start = number("startAngle", 0f)!!
    val end = literal("endAngle") ?: 360f.rf
    return start + (end - start) * clamp(f, 0f, 1f)
  }

  /** [to], eased from [from] by the transform's `<Animation>` when it has one. */
  private fun animated(
    transform: WatchFaceNode,
    to: RemoteFloat,
    from: RemoteFloat,
    attribute: String,
  ): RemoteFloat {
    val animation =
      transform.slots.values.flatten().firstOrNull { it.component == "wff/animation" } ?: return to
    val a = context.props(animation)
    val duration = a.float("duration")?.takeIf { it > 0f }
    if (duration == null) {
      context.note(animation, "an animation without a positive duration is not played")
      return to
    }
    val (type, spec) =
      when (a["interpolation"]?.trim()?.uppercase()) {
        null,
        "",
        "LINEAR" -> CUBIC_LINEAR to null
        "EASE_IN" -> CUBIC_ACCELERATE to null
        "EASE_OUT" -> CUBIC_DECELERATE to null
        "EASE_IN_OUT" -> CUBIC_STANDARD to null
        "OVERSHOOT" -> CUBIC_OVERSHOOT to null
        "CUBIC_BEZIER" -> {
          val controls =
            a["controls"]
              ?.split(',', ' ', '<', '>', '(', ')')
              ?.mapNotNull { it.trim().toFloatOrNull() }
              ?.takeIf { it.size == 4 } ?: listOf(0.5f, 0.5f, 0.5f, 0.5f)
          CUBIC_CUSTOM to controls.toFloatArray()
        }
        else -> {
          context.note(animation, "interpolation `${a["interpolation"]}` is played as LINEAR")
          CUBIC_LINEAR to null
        }
      }
    val repeat = (a.int("repeat") ?: 0).coerceAtLeast(-1)
    val fps = a.int("fps")?.takeIf { it > 0 }
    val direction =
      a["angleDirection"]?.trim()?.uppercase()?.takeIf {
        attribute == "angle" && (it == "CLOCKWISE" || it == "COUNTER_CLOCKWISE")
      }
    if (repeat == 0 && fps == null && direction == null) {
      return animateRemoteFloat(
        to,
        duration,
        type,
        spec,
        initialValue = from.constantValueOrNull ?: Float.NaN,
      )
    }
    if (to.constantValueOrNull == null && (fps != null || direction != null)) {
      context.note(
        animation,
        "fps and angleDirection shape the play from load; a later change of the live value " +
          "eases directly at the player's frame rate",
      )
    }
    // Once the plays end, a later change of a live value eases as a transform without them does; a
    // constant target rests where the last play ended ([played]'s turned end).
    val settled =
      if (to.constantValueOrNull != null) null else animateRemoteFloat(to, duration, type, spec)
    return played(from, to, duration, type, spec, repeat, fps, direction, settled)
  }

  /**
   * An `<Animation>` played on the document's own clock from load, as the Watch Face Format plays
   * it: [repeat] more times after the first (`-1` for ever), each play starting again from [from];
   * time advancing in whole frames at [fps]; an angle turning the way [direction] says. Once the
   * last play ends it is [settled], the player's own ease of a live [to], which by then has reached
   * it and eases any later change; with none, where the play ended: an angle turned the way
   * [direction] says rests at that turned end (-10° after turning back from 10° to 350°), as the
   * reference renderer settles it, so a transform after it starts from there.
   */
  private fun played(
    from: RemoteFloat,
    to: RemoteFloat,
    duration: Float,
    type: Int,
    spec: FloatArray?,
    repeat: Int,
    fps: Int?,
    direction: String?,
    settled: RemoteFloat?,
  ): RemoteFloat {
    val end =
      when (direction) {
        "CLOCKWISE" -> from + turn(to - from)
        "COUNTER_CLOCKWISE" -> from - turn(from - to)
        else -> to
      }
    var time = RemoteTimeVariables.animationTime
    if (fps != null) time = floor(time * fps.toFloat()) / fps.toFloat()
    val plays = time / duration
    val progress = if (repeat == 0) clamp(plays, 0f, 1f) else plays - floor(plays)
    val value =
      if (spec != null) {
        from + (end - from) * cubicEasing(spec[0].rf, spec[1].rf, spec[2].rf, spec[3].rf, progress)
      } else {
        interpolateRemoteFloat(progress, from, end, type)
      }
    if (repeat < 0) return value
    return selectIfLt(time, (duration * (repeat + 1)).rf, value, settled ?: end)
  }

  /**
   * How far [delta] degrees turns going forward: into 0 until 360, a whole turn for a non-zero
   * multiple of 360, as the reference does.
   */
  private fun turn(delta: RemoteFloat): RemoteFloat {
    val forward = ((delta % 360f) + 360f) % 360f
    return forward +
      selectIfLe(forward, 0f.rf, selectIfGt(abs(delta), 0f.rf, 360f.rf, 0f.rf), 0f.rf)
  }

  companion object {
    /** The transforms, variants and gyros among [node]'s children, in every slot. */
    fun ownModifiers(node: WatchFaceNode): List<WatchFaceNode> =
      node.slots.values.flatten().filter { it.component in MODIFIERS }

    private val MODIFIERS = setOf("wff/transform", "wff/variant", "wff/gyro")

    /**
     * What a transform drives: `endAngle` for a fill preset, which wins over any `target` (as the
     * catalog says), else its `target`, else `angle`.
     */
    fun targetOf(p: Props): String {
      val fill = p["fillWith"]?.trim()
      if (!fill.isNullOrEmpty() && fill != "custom") return "endAngle"
      return p["target"]?.trim()?.takeIf { it.isNotEmpty() } ?: "angle"
    }

    /** What an unset attribute reads as under a `mode="BY"` transform. */
    fun unsetDefault(attribute: String): RemoteFloat =
      when (attribute) {
        "alpha" -> 255f.rf
        "scaleX",
        "scaleY" -> 1f.rf
        "pivotX",
        "pivotY" -> 0.5f.rf
        "endAngle" -> 360f.rf
        "thickness",
        "strokeWidth" -> 1f.rf
        else -> 0f.rf
      }
  }
}
