@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.rs

/**
 * A watch face as a tree of [WatchFaceComponents] nodes: the shape of a UI Builder design in the
 * `wff-watchface` catalog (or its Remote Compose superset), with each property the WFF attribute
 * name and its value as text (`"450"`, `"#ff4285f4"`, `"round-rectangle"`). [slots] are the
 * design's named slots (`content`, `variants`, `hands`, `texts`, `options`, `face`, …), each in
 * document order.
 */
public data class WatchFaceNode(
  val id: String,
  val component: String,
  val properties: Map<String, String> = emptyMap(),
  val slots: Map<String, List<WatchFaceNode>> = emptyMap(),
)

/** Why a node in a [WatchFaceNode] tree could not be drawn faithfully. */
public data class WatchFaceTreeNote(val nodeId: String, val component: String, val message: String)

/**
 * Plays a [WatchFaceNode] tree as Remote Compose, directly: no WFF XML is written or parsed. Every
 * `wff/…` component is drawn with this library's composables, every `rc/…` component with its
 * Remote-Compose-only counterpart. What Remote Compose cannot show (a bitmap resource, a gyro, a
 * `Launch`) is skipped and reported through [onNote], never silently.
 *
 * Colours written as `[CONFIGURATION.<id>.<n>]` take colour `n` of the configuration's default
 * option, and a configuration-driven container draws its default branch, as the editor's canvas
 * does before the user picks.
 */
@Composable
@RemoteComposable
public fun RemoteWatchFaceTree(
  root: WatchFaceNode,
  onNote: (WatchFaceTreeNote) -> Unit = {},
) {
  require(root.component == "wff/scene") {
    "the root of a watch face is wff/scene, not ${root.component}"
  }
  val context = TreeContext(Configurations.from(root), onNote, LayoutStates.from(root))
  val props = context.props(root)
  RemoteWatchFace(
    width = props.int("width") ?: WatchFaceDefaults.SIZE,
    height = props.int("height") ?: WatchFaceDefaults.SIZE,
    backgroundColor = props.color("backgroundColor") ?: 0xFF000000,
    clipCircle = (props["clipShape"] ?: "CIRCLE").equals("CIRCLE", ignoreCase = true),
  ) {
    for (child in root.slots["content"].orEmpty()) Node(child, context)
  }
}

/** The configuration defaults a tree's colours and switches read. */
internal class Configurations(
  private val colors: Map<String, List<Long>>,
  private val defaults: Map<String, String>,
) {
  fun color(configuration: String, index: Int): Long? = colors[configuration]?.getOrNull(index)

  fun default(configuration: String): String? = defaults[configuration]

  companion object {
    fun from(scene: WatchFaceNode): Configurations {
      val colors = mutableMapOf<String, List<Long>>()
      val defaults = mutableMapOf<String, String>()
      fun visit(node: WatchFaceNode) {
        val id = node.properties["id"]
        // An omitted default is TRUE for a boolean and the first option for a list.
        val default =
          node.properties["defaultValue"]?.takeIf { it.isNotBlank() }
            ?: when (node.component) {
              "wff/boolean-configuration" -> "TRUE"
              "wff/list-configuration" ->
                node.slots["options"]
                  .orEmpty()
                  .firstOrNull { it.component == "wff/list-option" }
                  ?.properties
                  ?.get("id")
              else -> null
            }
        if (id != null && default != null) defaults[id] = default
        if (node.component == "wff/color-configuration" && id != null) {
          val options = node.slots["options"].orEmpty()
          val chosen =
            options.firstOrNull { it.properties["id"] == default } ?: options.firstOrNull()
          colors[id] =
            chosen?.properties?.get("colors")?.split(' ')?.mapNotNull(::parseColor).orEmpty()
        }
        node.slots.values.flatten().forEach(::visit)
      }
      scene.slots.filterKeys { it != "content" }.values.flatten().forEach(::visit)
      return Configurations(colors, defaults)
    }
  }
}

/**
 * The layout states a design declares (`rc/layout-states`) and the [WatchFaceState] each
 * `rc/state-variant` names: one per state for the whole tree, so every node moves on the same
 * animated progress.
 */
internal class LayoutStates(
  private val insetBottom: Float = WatchFaceStates.DEFAULT_INSET_BOTTOM,
  private val insetDurationMillis: Int = WatchFaceStates.DEFAULT_INSET_DURATION_MS,
) {
  private val states = mutableMapOf<String, WatchFaceState?>()

  operator fun get(id: String): WatchFaceState? =
    states.getOrPut(id) { WatchFaceStates.byId(id, insetBottom, insetDurationMillis) }

  companion object {
    /** The first `rc/layout-states` in [scene]'s content, or the defaults without one. */
    fun from(scene: WatchFaceNode): LayoutStates {
      fun find(node: WatchFaceNode): WatchFaceNode? =
        if (node.component == "rc/layout-states") node
        else node.slots.values.flatten().firstNotNullOfOrNull(::find)
      val declaration =
        scene.slots["content"].orEmpty().firstNotNullOfOrNull(::find) ?: return LayoutStates()
      val values = declaration.properties
      return LayoutStates(
        values["insetBottom"]?.trim()?.toFloatOrNull()?.takeIf { it > 0f }
          ?: WatchFaceStates.DEFAULT_INSET_BOTTOM,
        values["insetDurationMs"]?.trim()?.toFloatOrNull()?.toInt()?.takeIf { it >= 0 }
          ?: WatchFaceStates.DEFAULT_INSET_DURATION_MS,
      )
    }
  }
}

internal class TreeContext(
  val configurations: Configurations,
  val onNote: (WatchFaceTreeNote) -> Unit,
  val states: LayoutStates = LayoutStates(),
  /** The opacity (0..1) the enclosing groups are drawn at; WFF multiplies it into each child. */
  val inheritedAlpha: Float = 1f,
  /** The complication slot whose data `[COMPLICATION.*]` reads, inside a complication's drawing. */
  val complicationSlot: Int? = null,
) {
  /** This context inside a container drawn at [alpha] (already including [inheritedAlpha]). */
  fun within(alpha: Float = inheritedAlpha, complicationSlot: Int? = this.complicationSlot) =
    TreeContext(configurations, onNote, states, alpha, complicationSlot)

  fun props(node: WatchFaceNode): Props =
    // Imported extras are fallbacks: a property the design sets wins.
    Props(extras(node.properties["wffExtras"]) + node.properties, configurations)

  fun note(node: WatchFaceNode, message: String) =
    onNote(WatchFaceTreeNote(node.id, node.component, message))
}

internal class Props(
  private val values: Map<String, String>,
  private val configurations: Configurations,
) {
  operator fun get(name: String): String? = values[name]

  fun float(name: String): Float? = values[name]?.trim()?.toFloatOrNull()

  fun int(name: String): Int? = float(name)?.toInt()

  /**
   * These props with every value naming the enclosing complication (`complication`,
   * `complication.text`, …) bound to [slot]: a primitive in a complication's layout reads its own
   * slot without knowing its id.
   */
  fun boundTo(slot: Int?): Props {
    if (slot == null) return this
    return Props(
      values.mapValues { (_, v) -> boundToSlot(v, slot) },
      configurations,
    )
  }

  /** These props with `alpha` set to [fraction] (0..1) of opaque. */
  fun withAlpha(fraction: Float): Props =
    Props(values + ("alpha" to (fraction * 255f).toString()), configurations)

  /** WFF's `alpha`, 0..255, as a fraction; opaque when unset. */
  fun alpha(): Float = ((float("alpha") ?: 255f) / 255f).coerceIn(0f, 1f)

  fun color(name: String): Long? {
    val raw = values[name]?.trim() ?: return null
    CONFIGURATION_COLOR.matchEntire(raw)?.let { match ->
      return configurations.color(match.groupValues[1], match.groupValues[2].toInt())
    }
    return parseColor(raw)
  }
}

private val CONFIGURATION_COLOR = Regex("""\[CONFIGURATION\.([^.\]]+)\.(\d+)]""")

/** `#rrggbb` or `#aarrggbb`, as WFF writes colours. */
internal fun parseColor(text: String): Long? {
  val hex = text.trim().removePrefix("#")
  val value = hex.toLongOrNull(16) ?: return null
  return when (hex.length) {
    6 -> 0xFF000000 or value
    8 -> value
    else -> null
  }
}

/** The flat `{"name":"value",…}` object a builtin keeps in `wffExtras`. */
internal fun extras(json: String?): Map<String, String> {
  if (json.isNullOrBlank()) return emptyMap()
  return Regex(""""([^"\\]+)"\s*:\s*"((?:[^"\\]|\\.)*)"""").findAll(json).associate {
    it.groupValues[1] to it.groupValues[2].replace("\\\"", "\"").replace("\\\\", "\\")
  }
}

/** The WFF attributes read as numbers; a design may author any of them as an expression. */
private val NUMERIC_ATTRIBUTES =
  listOf(
    "x",
    "y",
    "width",
    "height",
    "angle",
    "pivotX",
    "pivotY",
    "scaleX",
    "scaleY",
    "alpha",
    "centerX",
    "centerY",
    "startAngle",
    "endAngle",
    "startX",
    "startY",
    "endX",
    "endY",
    "cornerRadiusX",
    "cornerRadiusY",
    "thickness",
    "fontSize",
  )

/** Notes each numeric attribute of [node] written as an expression, which is not evaluated. */
private fun expressions(node: WatchFaceNode, p: Props, context: TreeContext) {
  if (!node.component.startsWith("wff/")) return
  for (name in NUMERIC_ATTRIBUTES) {
    val value = p[name]?.trim()?.takeIf { it.isNotEmpty() } ?: continue
    if (value.toDoubleOrNull() == null) {
      context.note(node, "`$name` is the expression `$value`, drawn at its default")
    }
  }
}

@Composable
private fun Children(node: WatchFaceNode, context: TreeContext, vararg slots: String) {
  for (slot in slots) for (child in node.slots[slot].orEmpty()) Node(child, context)
}

/** How a node's `variants` and `wff/transform` children change the group it is drawn in. */
/**
 * How a node moves and shows: its `<Transform>` rotation, and its opacity in ambient mode from an
 * AMBIENT alpha `<Variant>`, 0..1 ([ambientAlpha], null without one).
 */
private class Motion(
  val rotation: RemoteFloat?,
  val ambientAlpha: Float?,
  /**
   * Every transform has `mode="BY"`, adding to the static angle; any TO (the default) replaces it.
   */
  val rotationAddsToAngle: Boolean = false,
  /** Where the node is in each layout state its `rc/state-variant`s name, in document order. */
  val poses: List<WatchFacePose> = emptyList(),
) {
  val hiddenInAmbient: Boolean
    get() = ambientAlpha == 0f

  /** The static angle drawn under [rotation]: kept with `mode="BY"`, replaced otherwise. */
  fun angle(static: Float): Float = if (rotation != null && !rotationAddsToAngle) 0f else static
}

/**
 * Whether a node with [staticAlpha] (0..1) and [motion] draws at all, only in ambient mode, and at
 * what opacity: WFF writes ambient-only content as `alpha="0"` with an ambient variant raising it.
 */
private class Visibility(val drawn: Boolean, val shownOnlyInAmbient: Boolean, val alpha: Float)

private fun visibility(staticAlpha: Float, motion: Motion, context: TreeContext): Visibility {
  val ambient = motion.ambientAlpha
  val inherited = context.inheritedAlpha
  return when {
    staticAlpha == 0f && ambient != null && ambient > 0f ->
      Visibility(true, true, ambient * inherited)
    staticAlpha == 0f -> Visibility(false, false, 0f)
    else -> Visibility(true, false, staticAlpha * inherited)
  }
}

private fun motion(node: WatchFaceNode, context: TreeContext): Motion {
  var rotation: RemoteFloat? = null
  var replacesAngle = false
  var ambientAlpha: Float? = null
  val poses = mutableListOf<WatchFacePose>()
  val staticAlpha = context.props(node).alpha()
  for (child in node.slots.values.flatten()) {
    val props = context.props(child)
    when (child.component) {
      "wff/transform" ->
        if ((props["target"] ?: "angle") == "angle") {
          val turn =
            when (props["rotateWith"]) {
              "hour" -> WatchFaceTime.hourAngle()
              "minute" -> WatchFaceTime.minuteAngle()
              "second-ticking" -> WatchFaceTime.secondAngleTicking()
              "second-sweep" -> WatchFaceTime.secondAngleSweep()
              else -> {
                context.note(child, "a custom transform expression is drawn at its static value")
                null
              }
            }
          // In document order: BY adds to the rotation so far, TO replaces it and the angle.
          if (turn != null) {
            val by = props["mode"] == "BY"
            rotation = if (by) rotation?.let { it + turn } ?: turn else turn
            if (!by) replacesAngle = true
          }
        } else {
          context.note(child, "a transform of `${props["target"]}` is drawn at its static value")
        }
      "wff/variant" -> {
        val value = props.float("value")
        if (
          (props["mode"] ?: "AMBIENT") == "AMBIENT" && props["target"] == "alpha" && value != null
        ) {
          val fraction = (value / 255f).coerceIn(0f, 1f)
          // Played when it hides (0) or reveals an element hidden otherwise (alpha 0);
          // a variant that only dims is drawn at the interactive alpha.
          if (fraction == 0f || staticAlpha == 0f) ambientAlpha = fraction
          else context.note(child, "an ambient alpha of $value is drawn at the interactive alpha")
        } else {
          context.note(child, "only an ambient alpha variant is played")
        }
      }
      "wff/gyro" -> context.note(child, "Remote Compose has no wrist tilt; drawn untilted")
      "rc/state-variant" -> pose(child, props, context)?.let(poses::add)
    }
  }
  return Motion(rotation, ambientAlpha, rotationAddsToAngle = !replacesAngle, poses = poses)
}

/** The pose an `rc/state-variant` describes, or null (with a note) when it names no known state. */
private fun pose(variant: WatchFaceNode, props: Props, context: TreeContext): WatchFacePose? {
  val id = props["state"]?.trim()
  val state = id?.let(context.states::get)
  if (state == null) {
    context.note(
      variant,
      if (id == null) "a state variant names no state" else "no layout state `$id`",
    )
    return null
  }
  val start = props.float("windowStart") ?: 0f
  val end = props.float("windowEnd") ?: 1f
  val valid = start in 0f..1f && end in 0f..1f && start < end
  if (!valid) {
    context.note(
      variant,
      "the window $start..$end is not a range within 0..1; moved over the whole state",
    )
  }
  return WatchFacePose(
    state,
    x = props.float("x"),
    y = props.float("y"),
    scale = props.float("scale"),
    windowStart = if (valid) start else 0f,
    windowEnd = if (valid) end else 1f,
  )
}

/** A part's box in its parent's coordinates; a missing width or height is the enclosing box's. */
private data class PartBox(val x: Float, val y: Float, val width: Float, val height: Float)

@Composable
private fun partBox(p: Props): PartBox {
  val frame = LocalWatchFaceFrame.current!!
  return PartBox(
    p.float("x") ?: 0f,
    p.float("y") ?: 0f,
    p.float("width") ?: frame.boxWidth,
    p.float("height") ?: frame.boxHeight,
  )
}

/**
 * A `<PartDraw>` / `<PartText>` with its own transforms: its static `angle`, `scaleX` / `scaleY`
 * and any `<Transform>` turn it around its own pivot (fractions of its box), as WFF does. [content]
 * draws the part in the box it is handed: the part's own when nothing transforms it, else (0, 0) of
 * a group placed at the part.
 */
@Composable
private fun Part(
  node: WatchFaceNode,
  p: Props,
  context: TreeContext,
  content: @Composable (PartBox, Props) -> Unit,
) {
  // A part at alpha 0 draws nothing unless an ambient variant shows it; partial alpha is applied
  // to its colours (see [fade]) through the props [content] is handed.
  val motion = motion(node, context)
  if (motion.poses.isNotEmpty()) {
    context.note(node, "state variants move groups; wrap this part in a group to move it")
  }
  val shown = visibility(p.alpha(), motion, context)
  if (!shown.drawn) return
  val drawn = p.withAlpha(shown.alpha)
  val box = partBox(p)
  val angle = motion.angle(p.float("angle") ?: 0f)
  val scaleX = p.float("scaleX") ?: 1f
  val scaleY = p.float("scaleY") ?: 1f
  if (
    motion.rotation == null &&
      !motion.hiddenInAmbient &&
      !shown.shownOnlyInAmbient &&
      angle == 0f &&
      scaleX == 1f &&
      scaleY == 1f
  ) {
    content(box, drawn)
  } else {
    WatchFaceGroup(
      x = box.x,
      y = box.y,
      width = box.width,
      height = box.height,
      angle = angle,
      rotation = motion.rotation,
      pivotX = p.float("pivotX") ?: 0.5f,
      pivotY = p.float("pivotY") ?: 0.5f,
      scaleX = scaleX,
      scaleY = scaleY,
      hiddenInAmbient = motion.hiddenInAmbient,
      shownOnlyInAmbient = shown.shownOnlyInAmbient,
    ) {
      content(PartBox(0f, 0f, box.width, box.height), drawn)
    }
  }
}

@Composable
private fun Node(node: WatchFaceNode, context: TreeContext) {
  val p = context.props(node)
  expressions(node, p, context)
  if (node.component.startsWith("rc/") && context.inheritedAlpha < 1f) {
    context.note(node, "an enclosing group's partial alpha is not applied to rc/ components")
  }
  when (node.component) {
    "wff/group",
    "wff/analog-clock",
    "wff/digital-clock" -> {
      val motion = motion(node, context)
      val shown = visibility(p.alpha(), motion, context)
      if (!shown.drawn) return
      // Its children are drawn at the group's opacity.
      val inner = context.within(alpha = shown.alpha)
      WatchFaceGroup(
        x = p.float("x") ?: 0f,
        y = p.float("y") ?: 0f,
        width = p.float("width") ?: Float.NaN,
        height = p.float("height") ?: Float.NaN,
        angle = motion.angle(p.float("angle") ?: 0f),
        rotation = motion.rotation,
        pivotX = p.float("pivotX") ?: 0.5f,
        pivotY = p.float("pivotY") ?: 0.5f,
        scaleX = p.float("scaleX") ?: 1f,
        scaleY = p.float("scaleY") ?: 1f,
        hiddenInAmbient = motion.hiddenInAmbient,
        shownOnlyInAmbient = shown.shownOnlyInAmbient,
        poses = motion.poses,
      ) {
        if (node.component == "wff/digital-clock") {
          // The clock's own box as the group resolved it, its parent's when it names none.
          val frame = LocalWatchFaceFrame.current!!
          // The slot also holds the clock's own variants and launches, read through motion().
          for (text in node.slots["texts"].orEmpty()) {
            if (text.component == "wff/time-text") {
              TimeText(text, inner, frame.boxWidth, frame.boxHeight)
            } else {
              Node(text, inner)
            }
          }
        }
        Children(node, inner, "content", "hands")
      }
    }
    "wff/part-draw" -> Part(node, p, context) { box, drawn -> PartDraw(node, drawn, context, box) }
    "wff/part-text" ->
      Part(node, p, context) { box, drawn ->
        PartText(node, drawn, context, box, context.complicationSlot)
      }
    "wff/clock-hand" -> {
      val hand =
        when (p["type"]) {
          "hour" -> WatchFaceHand.HOUR
          "minute" -> WatchFaceHand.MINUTE
          else -> WatchFaceHand.SECOND
        }
      val motion = motion(node, context)
      val shown = visibility(p.alpha(), motion, context)
      if (!shown.drawn) return
      val w = p.float("width") ?: 12f
      WatchFaceGroup(shownOnlyInAmbient = shown.shownOnlyInAmbient) {
        WatchFaceClockHand(
          hand,
          p.float("x") ?: 0f,
          p.float("y") ?: 0f,
          w,
          p.float("height") ?: 200f,
          color = fade(p.color("tintColor") ?: 0xFFFFFFFF, shown.alpha),
          cornerRadius = w / 2f,
          pivotX = p.float("pivotX") ?: 0.5f,
          pivotY = p.float("pivotY") ?: 0.5f,
          hiddenInAmbient = motion.hiddenInAmbient,
        )
      }
      context.note(node, "the hand's bitmap `${p["resource"]}` is drawn as a rounded bar")
    }
    "wff/complication-slot" -> ComplicationSlot(node, p, context)
    "wff/part-image" -> {
      val kind = SLOT_IMAGES[p["resource"]?.trim()]
      val slot = context.complicationSlot
      if (kind != null && slot != null) {
        // A complication's image, from the provider through the slot's named image.
        Part(node, p, context) { (x, y, w, h), drawn ->
          RemoteSlotImage(slot, kind, x, y, w, h, alpha = drawn.alpha())
        }
        return
      }
      context.note(node, "bitmap `${p["resource"]}` is not carried; its bounds are outlined")
      Part(node, p, context) { (x, y, w, h), _ ->
        WatchFacePartDraw(
          WatchFaceShape.RECTANGLE,
          x,
          y,
          w,
          h,
          stroke = WatchFacePaint.stroke(0x66FFFFFF, 2f),
        )
      }
    }
    "wff/scene-boolean-configuration",
    "wff/scene-list-configuration" -> {
      val options = node.slots["options"].orEmpty()
      val default = p["id"]?.let(context.configurations::default)
      // The declared configuration's default branch (an omitted default resolved from its
      // declaration); for an undeclared one, the first. A default with no branch draws nothing.
      val chosen =
        if (default != null) options.firstOrNull { it.properties["id"] == default }
        else options.firstOrNull()
      if (chosen != null) Children(chosen, context, "content")
    }
    "wff/condition" -> {
      context.note(node, "a condition draws its default branch")
      val branch =
        node.slots.values.flatten().firstOrNull { it.component == "wff/default" }
          ?: node.slots.values.flatten().firstOrNull { it.component == "wff/compare" }
      if (branch != null) Children(branch, context, "content")
    }
    "wff/launch" -> {
      context.note(node, "Launch is not played; its parts are drawn")
      Children(node, context, "content")
    }
    "wff/transform",
    "wff/variant",
    "wff/gyro",
    "rc/state-variant" -> Unit // read by the parent through motion()
    "rc/layout-states" -> Unit // read once for the tree by LayoutStates
    "wff/raw" -> context.note(node, "raw WFF is not played by Remote Compose")
    else -> {
      val feature = WatchFaceFeatures[node.component]
      if (feature != null) {
        feature.draw(FeatureArgs(p.boundTo(context.complicationSlot), feature))
      } else if (WatchFaceComponents[node.component] == null) {
        context.note(node, "unknown component; skipped")
      }
    }
  }
}

/**
 * [value] with `complication` (the enclosing slot) or `complication.<field>` bound to [slot];
 * anything else, a numbered slot included, as it is.
 */
internal fun boundToSlot(value: String, slot: Int?): String {
  val t = value.trim()
  if (slot == null || !t.startsWith("complication")) return value
  val rest = t.removePrefix("complication")
  return when {
    rest.isEmpty() -> "complication.$slot"
    rest.startsWith(".") && rest.length > 1 && !rest[1].isDigit() -> "complication.$slot$rest"
    else -> value
  }
}

/** WFF's numeric complication sources, as the slot field each reads. */
private val COMPLICATION_NUMBERS =
  mapOf(
    "[COMPLICATION.RANGED_VALUE_VALUE]" to WatchFaceComplicationData.VALUE,
    "[COMPLICATION.RANGED_VALUE_MIN]" to WatchFaceComplicationData.MIN,
    "[COMPLICATION.RANGED_VALUE_MAX]" to WatchFaceComplicationData.MAX,
    "[COMPLICATION.GOAL_PROGRESS_VALUE]" to WatchFaceComplicationData.VALUE,
    "[COMPLICATION.GOAL_PROGRESS_TARGET_VALUE]" to WatchFaceComplicationData.TARGET,
  )

/** WFF's complication image sources, as the slot image each names. */
private val SLOT_IMAGES =
  mapOf(
    "[COMPLICATION.MONOCHROMATIC_IMAGE]" to SlotImageKind.MONOCHROMATIC,
    "[COMPLICATION.MONOCHROMATIC_IMAGE_AMBIENT]" to SlotImageKind.MONOCHROMATIC,
    "[COMPLICATION.SMALL_IMAGE]" to SlotImageKind.SMALL,
    "[COMPLICATION.PHOTO_IMAGE]" to SlotImageKind.PHOTO,
  )

private val SHAPE_TYPES =
  mapOf(
    "ellipse" to WatchFaceShape.ELLIPSE,
    "rectangle" to WatchFaceShape.RECTANGLE,
    "round-rectangle" to WatchFaceShape.ROUND_RECTANGLE,
    "arc" to WatchFaceShape.ARC,
    "line" to WatchFaceShape.LINE,
  )

@Composable
private fun PartDraw(node: WatchFaceNode, p: Props, context: TreeContext, box: PartBox) {
  val (x, y, w, h) = box
  val shapes = node.slots["content"].orEmpty().filter { it.component == "wff/shape" }
  if (shapes.isEmpty()) {
    // `none` draws nothing: paints left behind by a shape change in the editor stay unused.
    if (p["shape"] == "none") return
    // The shorthand: one inline shape from the part's own properties. An arc may carry its own
    // box, `shapeWidth` x `shapeHeight` around (`centerX`, `centerY`) inside the part.
    val shape = SHAPE_TYPES[p["shape"] ?: "ellipse"] ?: WatchFaceShape.ELLIPSE
    val arcW = p.float("shapeWidth")
    val arcH = p.float("shapeHeight")
    val (sx, sy, sw, sh) =
      if (shape == WatchFaceShape.ARC && arcW != null && arcH != null) {
        listOf(
          x + (p.float("centerX") ?: 0f) - arcW / 2f,
          y + (p.float("centerY") ?: 0f) - arcH / 2f,
          arcW,
          arcH,
        )
      } else {
        listOf(x, y, w, h)
      }
    WatchFacePartDraw(
      shape,
      sx,
      sy,
      sw,
      sh,
      fill = p.color("fillColor")?.let { WatchFacePaint.fill(fade(it, p.alpha())) },
      stroke =
        p.color("strokeColor")?.let {
          WatchFacePaint.stroke(fade(it, p.alpha()), p.float("strokeWidth") ?: 1f)
        },
      cornerRadiusX = p.float("cornerRadiusX") ?: 0f,
      cornerRadiusY = p.float("cornerRadiusY") ?: p.float("cornerRadiusX") ?: 0f,
      startAngle = p.float("startAngle") ?: 0f,
      endAngle = p.float("endAngle") ?: 360f,
      startX = p.float("startX") ?: 0f,
      startY = p.float("startY") ?: 0f,
      endX = p.float("endX") ?: w,
      endY = p.float("endY") ?: h,
      clockwise = p["direction"] != "COUNTER_CLOCKWISE",
    )
    return
  }
  WatchFaceGroup(x = x, y = y, width = w, height = h) {
    for (shapeNode in shapes) {
      val s = context.props(shapeNode)
      // An unset shape is an ellipse, as for the shorthand form.
      val shape = SHAPE_TYPES[s["shape"] ?: "ellipse"] ?: continue
      val paints = shapeNode.slots["content"].orEmpty()
      expressions(shapeNode, s, context)
      paints.forEach { expressions(it, context.props(it), context) }
      // A shape's own transforms (an arc's `endAngle` following the time, say) are not played.
      for (other in shapeNode.slots.values.flatten()) {
        if (other.component != "wff/fill" && other.component != "wff/stroke") {
          context.note(other, "a ${other.component} inside a shape is not played; drawn static")
        }
      }
      for (paint in paints) {
        if (paint.slots.values.any { it.isNotEmpty() }) {
          context.note(paint, "a gradient in this paint is not played; drawn with its flat colour")
        }
      }
      val fill =
        paints.firstOrNull { it.component == "wff/fill" }?.let { context.props(it).color("color") }
      val strokeNode = paints.firstOrNull { it.component == "wff/stroke" }?.let(context::props)
      val (sx, sy, sw, sh) =
        if (shape == WatchFaceShape.ARC) {
          val cw = s.float("width") ?: w
          val ch = s.float("height") ?: h
          listOf(
            (s.float("centerX") ?: (w / 2f)) - cw / 2f,
            (s.float("centerY") ?: (h / 2f)) - ch / 2f,
            cw,
            ch,
          )
        } else {
          listOf(
            s.float("x") ?: 0f,
            s.float("y") ?: 0f,
            s.float("width") ?: w,
            s.float("height") ?: h,
          )
        }
      WatchFacePartDraw(
        shape,
        sx,
        sy,
        sw,
        sh,
        fill = fill?.let { WatchFacePaint.fill(fade(it, p.alpha())) },
        stroke =
          strokeNode?.color("color")?.let {
            WatchFacePaint.stroke(
              fade(it, p.alpha()),
              strokeNode.float("thickness") ?: 1f,
              strokeNode["cap"] == "ROUND",
            )
          },
        cornerRadiusX = s.float("cornerRadiusX") ?: 0f,
        cornerRadiusY = s.float("cornerRadiusY") ?: s.float("cornerRadiusX") ?: 0f,
        startAngle = s.float("startAngle") ?: 0f,
        endAngle = s.float("endAngle") ?: 360f,
        startX = s.float("startX") ?: 0f,
        startY = s.float("startY") ?: 0f,
        endX = s.float("endX") ?: sw,
        endY = s.float("endY") ?: sh,
        clockwise = s["direction"] != "COUNTER_CLOCKWISE",
      )
    }
  }
}

private val ALIGN =
  mapOf(
    "START" to WatchFaceTextAlign.START,
    "CENTER" to WatchFaceTextAlign.CENTER,
    "END" to WatchFaceTextAlign.END,
  )

@Composable
private fun PartText(
  node: WatchFaceNode,
  p: Props,
  context: TreeContext,
  box: PartBox,
  complicationSlot: Int?,
) {
  // A part with parameters and no text shows its first parameter, as the canvas does.
  val raw = p["text"].orEmpty().ifEmpty { if (p["parameters"].isNullOrBlank()) "" else "%s" }
  val text = template(raw, p["parameters"], complicationSlot) { context.note(node, it) }
  WatchFaceText(
    text,
    box.x,
    box.y,
    box.width,
    box.height,
    fontSize = p.float("fontSize") ?: 32f,
    color = fade(p.color("color") ?: 0xFFFFFFFF, p.alpha()),
    align = ALIGN[p["align"]?.uppercase()] ?: WatchFaceTextAlign.CENTER,
  )
}

/** [color] with its alpha scaled by [alpha], 0..1: how a part's own `alpha` reaches its paint. */
internal fun fade(color: Long, alpha: Float): Long {
  if (alpha >= 1f) return color
  val a = ((color ushr 24) and 0xFF).toFloat() * alpha
  return (a.toLong().coerceIn(0L, 255L) shl 24) or (color and 0xFFFFFFL)
}

@Composable
private fun TimeText(
  node: WatchFaceNode,
  context: TreeContext,
  clockWidth: Float,
  clockHeight: Float,
) {
  val p = context.props(node)
  val motion = motion(node, context)
  val shown = visibility(p.alpha(), motion, context)
  if (!shown.drawn) return
  WatchFaceGroup(
    hiddenInAmbient = motion.hiddenInAmbient,
    shownOnlyInAmbient = shown.shownOnlyInAmbient,
  ) {
    WatchFaceTimeText(
      format = WatchFaceTime.withHourFormat(p["format"] ?: "hh:mm", p["hourFormat"]),
      x = p.float("x") ?: 0f,
      y = p.float("y") ?: 0f,
      width = p.float("width") ?: clockWidth,
      height = p.float("height") ?: clockHeight,
      fontSize = p.float("fontSize") ?: 48f,
      color = fade(p.color("color") ?: 0xFFFFFFFF, shown.alpha),
      align = ALIGN[p["align"]?.uppercase()] ?: WatchFaceTextAlign.CENTER,
    )
  }
}

@Composable
private fun ComplicationSlot(node: WatchFaceNode, p: Props, context: TreeContext) {
  val slotId = p.int("slotId") ?: 0
  val (x, y, w, h) = partBox(p)
  // The slot's own alpha and ambient variants hide or fade everything it draws.
  val motion = motion(node, context)
  val shown = visibility(p.alpha(), motion, context)
  if (!shown.drawn) return
  // The layout for the slot's default data type, as the watch shows it before the user picks.
  val type =
    p["defaultSystemProviderType"]?.takeIf { it.isNotBlank() }
      ?: p["supportedTypes"]?.split(' ')?.firstOrNull { it.isNotBlank() }
      ?: "SHORT_TEXT"
  val layouts = node.slots["variants"].orEmpty().filter { it.component == "wff/complication" }
  val body =
    layouts.firstOrNull { context.props(it)["type"] == type }
      ?: layouts.firstOrNull { context.props(it)["type"].isNullOrBlank() }
  if (body == null && layouts.isNotEmpty()) {
    context.note(node, "no layout for the default type $type; the host-filled slot is drawn")
  }
  WatchFaceGroup(
    x = x,
    y = y,
    width = w,
    height = h,
    angle = motion.angle(p.float("angle") ?: 0f),
    rotation = motion.rotation,
    pivotX = p.float("pivotX") ?: 0.5f,
    pivotY = p.float("pivotY") ?: 0.5f,
    hiddenInAmbient = motion.hiddenInAmbient,
    shownOnlyInAmbient = shown.shownOnlyInAmbient,
    // A complication's drawing stays inside its slot, or the bounding box it states.
    clip = true,
    clipArea = boundingArea(p, w, h),
    poses = motion.poses,
  ) {
    if (body == null && type == "EMPTY") {
      // No provider chosen and no EMPTY layout: the watch draws nothing.
    } else if (body == null) {
      WatchFaceComplicationSlot(
        slotId,
        0f,
        0f,
        w,
        h,
        backgroundColor = fade(0x26FFFFFF, shown.alpha),
        textColor = fade(0xFFFFFFFF, shown.alpha),
      )
    } else {
      // The first complication type's own drawing, with its [COMPLICATION.*] text from the host.
      // Nested groups and conditions keep the slot, so wrapped text still reads its data.
      val inner = context.within(alpha = shown.alpha, complicationSlot = slotId)
      for (child in body.slots["content"].orEmpty()) Node(child, inner)
    }
  }
}

/**
 * A slot's `<BoundingBox>` in its own coordinates when the design states one (`bounds:*` with
 * `boundsAttrOrder`, as an import keeps them), else null for the slot's whole box.
 */
private fun boundingArea(p: Props, width: Float, height: Float): WatchFaceClipArea? {
  val listed = p["boundsAttrOrder"]?.split(' ')?.filter { it.isNotEmpty() }?.toSet().orEmpty()
  if (listed.isEmpty()) return null
  fun stated(name: String, computed: Float) =
    if (name in listed) p.float("bounds:$name") ?: computed else computed
  val area =
    WatchFaceClipArea(
      stated("x", 0f),
      stated("y", 0f),
      stated("width", width),
      stated("height", height),
    )
  return area.takeIf { it != WatchFaceClipArea(0f, 0f, width, height) }
}

/**
 * A `<Template>`: [text] with each `%s` / `%d` / `%f` specifier replaced by the next parameter and
 * `%%` by a percent sign. Clock sources become expressions, zero-padded to a specifier's width
 * (`%02d`); a complication's `[COMPLICATION.TEXT]` / `[COMPLICATION.TITLE]` the named string the
 * host fills for [complicationSlot]; anything else is reported and shown as `--`.
 */
internal fun template(
  text: String,
  parameters: String?,
  complicationSlot: Int?,
  note: (String) -> Unit,
): RemoteString {
  val params = parameters?.split('\n')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
  var result: RemoteString? = null
  fun add(piece: RemoteString) {
    result = result?.let { it + piece } ?: piece
  }
  var literal = StringBuilder()
  var next = 0
  var last = 0
  for (match in TEMPLATE_SPECIFIER.findAll(text)) {
    literal.append(text, last, match.range.first)
    last = match.range.last + 1
    val spec = TemplateSpecifier.from(match)
    if (spec.kind == '%') {
      literal.append('%')
      continue
    }
    if (literal.isNotEmpty()) add(literal.toString().rs)
    literal = StringBuilder()
    add(source(params.getOrNull(next++), spec, complicationSlot, note))
  }
  literal.append(text, last, text.length)
  if (literal.isNotEmpty() || result == null) add(literal.toString().rs)
  return result!!
}

/** A `%[0][width][.precision](s|d|f|%)` template specifier, as the UI-builder canvas reads it. */
internal val TEMPLATE_SPECIFIER = Regex("%(0?)(\\d*)(?:\\.(\\d+))?([sdf%])")

internal class TemplateSpecifier(
  val zeroPad: Boolean,
  val width: Int,
  val precision: Int?,
  val kind: Char,
) {
  /** The zero-padded digit count for a clock value whose own padding is [natural]. */
  fun pad(natural: Int, note: (String) -> Unit): Int {
    if (precision != null) note("a template precision (.$precision) is drawn as a whole number")
    if (width > 0 && !zeroPad) note("space padding to $width is not played; drawn unpadded")
    return if (zeroPad) maxOf(width, natural) else natural
  }

  companion object {
    fun from(match: MatchResult): TemplateSpecifier {
      val (zero, width, precision, kind) = match.destructured
      return TemplateSpecifier(
        zero.isNotEmpty(),
        width.toIntOrNull() ?: 0,
        precision.toIntOrNull(),
        kind.single(),
      )
    }
  }
}

private fun source(
  expression: String?,
  spec: TemplateSpecifier,
  complicationSlot: Int?,
  note: (String) -> Unit,
): RemoteString {
  fun number(value: RemoteFloat, natural: Int) =
    WatchFaceTime.digits(value, spec.pad(natural, note))
  fun text(value: RemoteString): RemoteString {
    if (spec.width > 0 || spec.precision != null) {
      note("a width or precision on text source $expression is not played")
    }
    return value
  }
  return when (expression) {
    // Plain sources are unpadded numbers; the _Z sources are two digits, as the canvas reads them.
    "[HOUR_0_23]" -> number(WatchFaceTime.hour24(), 1)
    "[HOUR_0_23_Z]" -> number(WatchFaceTime.hour24(), 2)
    "[HOUR_1_12]" -> number(WatchFaceTime.hour12(), 1)
    "[HOUR_1_12_Z]" -> number(WatchFaceTime.hour12(), 2)
    "[MINUTE]" -> number(WatchFaceTime.minute(), 1)
    "[MINUTE_Z]" -> number(WatchFaceTime.minute(), 2)
    "[SECOND]" -> number(WatchFaceTime.second(), 1)
    "[SECOND_Z]" -> number(WatchFaceTime.second(), 2)
    "[DAY]" -> number(WatchFaceTime.dayOfMonth(), 1)
    "[DAY_OF_WEEK_S]" -> text(WatchFaceTime.dayOfWeekShort())
    in COMPLICATION_NUMBERS ->
      if (complicationSlot != null) {
        number(
          WatchFaceComplicationData.number(
            complicationSlot,
            COMPLICATION_NUMBERS.getValue(expression!!),
          ),
          1,
        )
      } else {
        note("$expression outside a complication is shown as --")
        "--".rs
      }
    "[COMPLICATION.TEXT]",
    "[COMPLICATION.TITLE]" ->
      if (complicationSlot != null) {
        val suffix = if (expression == "[COMPLICATION.TEXT]") "text" else "title"
        text(
          RemoteString.createNamedRemoteString(
            "watchface.complication.$complicationSlot.$suffix",
            "--",
          ),
        )
      } else {
        note("$expression outside a complication is shown as --")
        "--".rs
      }
    null -> "".rs
    else -> {
      note("source $expression is not played by Remote Compose; shown as --")
      "--".rs
    }
  }
}
