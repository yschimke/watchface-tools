@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.ImageBitmap
import ee.schimke.composeai.rccreation.common.TextFromFloat
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteCornerRadius
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.shaders.RemoteShaderBrush
import ee.schimke.composeai.rccreation.compose.state.RemoteBitmapFont
import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteImageBitmap
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.createNamedRemoteImageBitmap
import ee.schimke.composeai.rccreation.compose.state.rb
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.round
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.text.RemoteTypeface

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
 * Remote-Compose-only counterpart. What Remote Compose cannot show (a `Launch`, a text function, a
 * source with no value) is reported through [onNote], never dropped silently.
 *
 * Expressions are played live: a `<Transform>` of any target, an attribute written as an
 * expression, a `<Gyro>`, a `<Condition>` and a template's parameters all become Remote Compose
 * expressions of the clock and of named values a host sets ([WatchFaceData]). User configurations
 * are named values too ([WatchFaceData.configuration]): a host switches a theme, a list option or a
 * boolean without capturing the face again, and each `[CONFIGURATION.<id>.<n>]` colour, in a
 * `wff/…` attribute or an `rc/…` component's colour, follows it.
 *
 * Bitmaps are named bitmaps ([WatchFaceData.resource], [WatchFaceData.photos]). [images] are the
 * ones the design ships with, by that name: each is written into the document as its named bitmap's
 * contents, where a bitmap with none shows a placeholder.
 */
@Composable
@RemoteComposable
public fun RemoteWatchFaceTree(
  root: WatchFaceNode,
  images: Map<String, ImageBitmap> = emptyMap(),
  onNote: (WatchFaceTreeNote) -> Unit = {},
) {
  require(root.component == "wff/scene") {
    "the root of a watch face is wff/scene, not ${root.component}"
  }
  val heard = mutableSetOf<WatchFaceTreeNote>()
  val context =
    TreeContext(
      Configurations.from(root),
      onNote = { if (heard.add(it)) onNote(it) },
      states = LayoutStates.from(root),
      bitmapFonts = bitmapFonts(root),
      images = images,
    )
  val props = context.props(root)
  RemoteWatchFace(
    width = props.int("width") ?: WatchFaceDefaults.SIZE,
    height = props.int("height") ?: WatchFaceDefaults.SIZE,
    // A configuration colour arrives as a token, which the background paints live.
    backgroundColor = props.color("backgroundColor") ?: 0xFF000000,
    clipCircle = (props["clipShape"] ?: "CIRCLE").equals("CIRCLE", ignoreCase = true),
  ) {
    for (child in root.slots["content"].orEmpty()) Node(child, context)
  }
}

/** The scene's `wff/bitmap-font`s by name. */
private fun bitmapFonts(scene: WatchFaceNode): Map<String, WatchFaceNode> = buildMap {
  fun visit(node: WatchFaceNode) {
    if (node.component == "wff/bitmap-font") node.properties["name"]?.let { put(it, node) }
    node.slots.values.flatten().forEach(::visit)
  }
  scene.slots.filterKeys { it != "content" }.values.flatten().forEach(::visit)
}

/**
 * The layout states a design declares (`rc/layout-states`) and the [WatchFaceState] each
 * `rc/state-variant` names: one per state for the whole tree, so every node moves on the same
 * animated progress.
 */
internal class LayoutStates(
  private val insetBottom: Float = WatchFaceStates.DEFAULT_INSET_BOTTOM,
  private val insetDurationMillis: Int = WatchFaceStates.DEFAULT_INSET_DURATION_MS,
  private val expandedDurationMillis: Int = WatchFaceStates.DEFAULT_EXPANDED_DURATION_MS,
  /** The ids the design's variants name: gated by priority (§5.1), highest first. */
  ids: Collection<String> = emptyList(),
  private val editingDurationMillis: Int = WatchFaceStates.DEFAULT_EDITING_DURATION_MS,
  /**
   * Whether the face takes part in editing: then every complication slot draws its editing
   * highlight ([highlight]).
   */
  val editable: Boolean = false,
) {
  private val highlights = mutableMapOf<Int, RemoteFloat>()

  /** Complication slot [slot]'s editing highlight, 0..1, one animated value per slot. */
  fun highlight(slot: Int) = highlights.getOrPut(slot) { WatchFaceStates.editingHighlight(slot) }

  private val states = mutableMapOf<String, WatchFaceState?>()

  init {
    val known =
      ids
        .distinct()
        .mapNotNull(::create)
        .sortedWith(
          compareBy({ WatchFaceStates.rank(it.id).first }, { WatchFaceStates.rank(it.id).second }),
        )
    WatchFaceStates.prioritized(*known.toTypedArray()).forEach { states[it.id] = it }
  }

  private fun create(id: String): WatchFaceState? =
    WatchFaceStates.byId(
      id,
      insetBottom,
      insetDurationMillis,
      expandedDurationMillis,
      editingDurationMillis,
    )

  operator fun get(id: String): WatchFaceState? = states.getOrPut(id) { create(id) }

  companion object {
    /**
     * The first `rc/layout-states` in [scene]'s content (or the defaults without one), for the
     * states the tree's `rc/state-variant`s name.
     */
    fun from(scene: WatchFaceNode): LayoutStates {
      val declared = DeclaredStates.of(scene)
      return LayoutStates(
        declared.insetBottom,
        declared.insetDurationMillis,
        declared.expandedDurationMillis,
        declared.ids,
        declared.editingDurationMillis,
        declared.editable,
      )
    }
  }
}

/**
 * What a design says about its layout states: the ids its `rc/state-variant`s name, in document
 * order, and the first `rc/layout-states` in its content's values (or the defaults without one).
 */
internal class DeclaredStates(
  val ids: List<String>,
  val insetBottom: Float,
  val insetDurationMillis: Int,
  val expandedDurationMillis: Int,
  val editingDurationMillis: Int = WatchFaceStates.DEFAULT_EDITING_DURATION_MS,
  /** The user-style settings the editor steps through, in the order of their indexes. */
  val editingSettings: List<String> = emptyList(),
) {
  /**
   * Whether the face takes part in editing: a pose names an editing state, or it lists settings.
   */
  val editable: Boolean
    get() =
      editingSettings.isNotEmpty() ||
        ids.any {
          it == WatchFaceStates.EDITING_ID || WatchFaceStates.editingSettingIndex(it) != null
        }

  companion object {
    fun of(scene: WatchFaceNode): DeclaredStates {
      fun all(node: WatchFaceNode): Sequence<WatchFaceNode> =
        sequenceOf(node) + node.slots.values.flatten().asSequence().flatMap(::all)
      val nodes = scene.slots["content"].orEmpty().asSequence().flatMap(::all)
      val ids =
        nodes
          .mapNotNull {
            when (it.component) {
              "rc/state-variant" -> it.properties["state"]?.trim()
              "rc/expandable-slot" -> expandableSlotId(it)?.let(WatchFaceStates::expandedId)
              else -> null
            }
          }
          .toList()
      val values = nodes.firstOrNull { it.component == "rc/layout-states" }?.properties.orEmpty()
      fun millis(name: String) = values[name]?.trim()?.toFloatOrNull()?.toInt()?.takeIf { it >= 0 }
      return DeclaredStates(
        ids,
        values["insetBottom"]?.trim()?.toFloatOrNull()?.takeIf { it > 0f }
          ?: WatchFaceStates.DEFAULT_INSET_BOTTOM,
        millis("insetDurationMs") ?: WatchFaceStates.DEFAULT_INSET_DURATION_MS,
        millis("expandedDurationMs") ?: WatchFaceStates.DEFAULT_EXPANDED_DURATION_MS,
        millis("editingDurationMs") ?: WatchFaceStates.DEFAULT_EDITING_DURATION_MS,
        // Names separated by commas (a name may hold spaces), in index order.
        values["editingSettings"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() },
      )
    }
  }
}

/** Where [node] is in each layout state its `rc/state-variant`s name, in document order. */
private fun poses(node: WatchFaceNode, context: TreeContext): List<WatchFacePose> =
  WatchFaceStates.editingPoses(
    node.slots.values
      .flatten()
      .filter { it.component == "rc/state-variant" }
      .mapNotNull { pose(it, context.props(it), context) },
  )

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
    // WFF's 0..255, as the group's own `alpha`.
    alpha = props.float("alpha")?.let { (it / 255f).coerceIn(0f, 1f) },
    windowStart = if (valid) start else 0f,
    windowEnd = if (valid) end else 1f,
  )
}

internal class TreeContext(
  val configurations: Configurations,
  val onNote: (WatchFaceTreeNote) -> Unit,
  val states: LayoutStates = LayoutStates(),
  /** The opacity (0..1) the enclosing groups are drawn at; WFF multiplies it into each child. */
  val inheritedAlpha: Float = 1f,
  /** The complication slot whose data `[COMPLICATION.*]` reads, inside a complication's drawing. */
  val complicationSlot: Int? = null,
  val bitmapFonts: Map<String, WatchFaceNode> = emptyMap(),
  /** The design's own bitmaps by named-bitmap name, drawn in place of placeholders. */
  val images: Map<String, ImageBitmap> = emptyMap(),
) {
  /** Named bitmap [name], holding the design's image of that name, else [placeholder]. */
  fun namedImage(name: String, placeholder: ImageBitmap): RemoteImageBitmap =
    RemoteImageBitmap.createNamedRemoteImageBitmap(name, images[name] ?: placeholder)

  /** A bitmap resource's named bitmap ([WatchFaceData.resource]). */
  fun resourceImage(name: String, placeholder: ImageBitmap): RemoteImageBitmap =
    namedImage(WatchFaceData.resource(name), placeholder)

  /** This context inside a container drawn at [alpha] (already including [inheritedAlpha]). */
  fun within(alpha: Float = inheritedAlpha, complicationSlot: Int? = this.complicationSlot) =
    TreeContext(configurations, onNote, states, alpha, complicationSlot, bitmapFonts, images)

  /** Compiles WFF expressions against this context's sources. */
  val compiler: WffExpressionCompiler by lazy {
    WffExpressionCompiler { wffSource(it, complicationSlot, configurations) }
  }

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

  /**
   * Colour [name] as ARGB. A `[CONFIGURATION.<id>.<n>]` colour is its default option's, carried as
   * a [ConfigurationColors] token so an `rc/…` component painting it follows the setting.
   */
  fun color(name: String): Long? = colorOf(values[name])

  /** A colour written as [text], as [color] reads it. */
  fun colorOf(text: String?): Long? {
    val raw = text?.trim() ?: return null
    CONFIGURATION_COLOR.matchEntire(raw)?.let { match ->
      val id = match.groupValues[1]
      val index = match.groupValues[2].toInt()
      val default = configurations.color(id, index) ?: return null
      val options = configurations[id]?.colors.orEmpty()
      // The registry is process-wide: the key holds everything the closure captures, the
      // configuration's options and its selected default, so a recapture never reuses another's.
      return ConfigurationColors.token(
        "${WatchFaceData.configurationColor(id, index)}=$options@${configurations.default(id)}",
        default,
      ) {
        configurations.remoteColor(id, index) ?: RemoteColor(default.toInt())
      }
    }
    return parseColor(raw)
  }

  /** Colour [name] as Remote Compose paints it: live when it names a configuration's colour. */
  fun remoteColor(name: String): RemoteColor? = remoteColorOf(values[name])

  /** A colour written as [raw] (`#rrggbb`, `#aarrggbb`, `[CONFIGURATION.<id>.<n>]`). */
  fun remoteColorOf(raw: String?): RemoteColor? {
    val text = raw?.trim() ?: return null
    CONFIGURATION_COLOR.matchEntire(text)?.let { match ->
      val id = match.groupValues[1]
      val index = match.groupValues[2].toInt()
      return configurations.remoteColor(id, index)
        ?: configurations.color(id, index)?.let { RemoteColor(it.toInt()) }
    }
    return parseColor(text)?.let { RemoteColor(it.toInt()) }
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

@Composable
private fun Children(node: WatchFaceNode, context: TreeContext, vararg slots: String) {
  for (slot in slots) for (child in node.slots[slot].orEmpty()) Node(child, context)
}

/**
 * Whether and how a node draws: WFF writes ambient-only content as `alpha="0"` with an ambient
 * variant raising it, and hides content in ambient with a variant of 0; a variant that dims, an
 * alpha expression, transform or gyro make the opacity [live] (0..1) instead. [alpha] is the static
 * opacity (0..1, the enclosing groups' included) the node's colours are faded by.
 */
private class Shown(
  val drawn: Boolean,
  val alpha: Float,
  val shownOnlyInAmbient: Boolean = false,
  val hiddenInAmbient: Boolean = false,
  val live: RemoteFloat? = null,
)

private fun shown(live: LiveNode, context: TreeContext): Shown {
  val inherited = context.inheritedAlpha
  val own = live.number("alpha", 255f, withVariant = false)!!
  val variant = live.variant("alpha")
  val variantValue = variant?.let { context.props(it).float("value") }
  val static = own.constantValueOrNull
  if (static == null || (variant != null && variantValue == null)) {
    // An expression, a transform or a gyro drives the opacity: drawn at it, live.
    return Shown(true, inherited, live = live.number("alpha", 255f)!! / 255f)
  }
  val fraction = (static / 255f).coerceIn(0f, 1f)
  val ambient = variantValue?.let { (it / 255f).coerceIn(0f, 1f) }
  return when {
    ambient == null -> Shown(fraction > 0f, fraction * inherited)
    fraction == 0f && ambient > 0f -> Shown(true, ambient * inherited, shownOnlyInAmbient = true)
    fraction == 0f -> Shown(false, 0f)
    ambient == 0f -> Shown(true, fraction * inherited, hiddenInAmbient = true)
    ambient == fraction -> Shown(true, fraction * inherited)
    // A variant that dims: the interactive opacity, blended to the ambient one.
    else -> Shown(true, inherited, live = ambientMix(fraction.rf, ambient.rf))
  }
}

/**
 * Draws [content] in [box] moved, turned, scaled and faded as [live] says, around its pivot
 * (fractions of the box). Without anything to apply, [content] draws in [box] itself; otherwise at
 * (0, 0) of a group placed at the box.
 */
@Composable
private fun Placed(
  live: LiveNode,
  shown: Shown,
  box: LiveBox,
  staticWidth: Float,
  staticHeight: Float,
  angle: RemoteFloat? = live.number("angle", 0f),
  scaled: Boolean = true,
  clip: Boolean = false,
  clipArea: WatchFaceClipArea? = null,
  content: @Composable (LiveBox) -> Unit,
) {
  val scaleX = if (scaled) live.float("scaleX", 1f) else 1f.rf
  val scaleY = if (scaled) live.float("scaleY", 1f) else 1f.rf
  val plain =
    (angle == null || angle.isConstant(0f)) &&
      scaleX.isConstant(1f) &&
      scaleY.isConstant(1f) &&
      shown.live == null &&
      !shown.hiddenInAmbient &&
      !shown.shownOnlyInAmbient &&
      !clip &&
      clipArea == null
  if (plain) {
    content(box)
    return
  }
  WatchFaceLiveGroup(
    x = box.x,
    y = box.y,
    width = box.width,
    height = box.height,
    boxWidth = staticWidth,
    boxHeight = staticHeight,
    angle = angle,
    pivotX = live.float("pivotX", 0.5f),
    pivotY = live.float("pivotY", 0.5f),
    scaleX = scaleX,
    scaleY = scaleY,
    alpha = shown.live,
    hiddenInAmbient = shown.hiddenInAmbient,
    shownOnlyInAmbient = shown.shownOnlyInAmbient,
    clip = clip,
    clipArea = clipArea,
  ) {
    content(LiveBox(0f.rf, 0f.rf, box.width, box.height))
  }
}

/** A part's box in its parent's coordinates; a missing width or height is the enclosing box's. */
@Composable
private fun partBox(live: LiveNode): Pair<LiveBox, Pair<Float, Float>> {
  val frame = LocalWatchFaceFrame.current!!
  val width = live.float("width", frame.boxWidth)
  val height = live.float("height", frame.boxHeight)
  return LiveBox(live.float("x", 0f), live.float("y", 0f), width, height) to
    ((width.constantValueOrNull ?: frame.boxWidth) to
      (height.constantValueOrNull ?: frame.boxHeight))
}

/**
 * A `<PartDraw>` / `<PartText>` / `<PartImage>` with its own transforms: its `angle`, `scaleX` /
 * `scaleY` and any `<Transform>` turn it around its own pivot (fractions of its box), as WFF does.
 * [content] draws the part in the box it is handed with the [Shown] it is drawn at.
 */
@Composable
private fun Part(
  live: LiveNode,
  context: TreeContext,
  content: @Composable (LiveBox, Shown) -> Unit,
) {
  if (poses(live.node, context).isNotEmpty()) {
    context.note(live.node, "state variants move groups; wrap this part in a group to move it")
  }
  val shown = shown(live, context)
  if (!shown.drawn) return
  val (box, static) = partBox(live)
  Placed(live, shown, box, static.first, static.second) { inner -> content(inner, shown) }
}

@Composable
private fun Node(node: WatchFaceNode, context: TreeContext) {
  if (node.component.startsWith("rc/") && context.inheritedAlpha < 1f) {
    // An rc/ component paints its own colours: the enclosing groups' opacity fades it as a layer.
    val frame = LocalWatchFaceFrame.current!!
    CompositionLocalProvider(
      LocalWatchFaceFrame provides frame.plus(emptyList(), alpha = context.inheritedAlpha.rf),
    ) {
      Node(node, context.within(alpha = 1f))
    }
    return
  }
  val p = context.props(node)
  when (node.component) {
    "wff/group",
    "wff/analog-clock",
    "wff/digital-clock" -> Group(node, LiveNode(node, p, context), context)
    "wff/part-draw" ->
      LiveNode(node, p, context, targets = mapOf("thickness" to "strokeWidth")).let { live ->
        Part(live, context) { box, shown -> PartDraw(live, shown, context, box) }
      }
    "wff/part-text" ->
      LiveNode(node, p, context).let { live ->
        Part(live, context) { box, shown -> PartText(live, shown, context, box) }
      }
    "wff/clock-hand" -> ClockHand(LiveNode(node, p, context), context)
    "wff/complication-slot" -> ComplicationSlot(node, p, context)
    "rc/expandable-slot" -> ExpandableSlot(node, p, context)
    "wff/part-image" -> PartImage(LiveNode(node, p, context), context)
    "wff/scene-boolean-configuration",
    "wff/scene-list-configuration" -> SceneConfiguration(node, p, context)
    "wff/condition" -> Condition(node, context)
    "wff/launch" -> {
      context.note(node, "Launch is not played; its parts are drawn")
      Children(node, context, "content")
    }
    "wff/transform",
    "wff/variant",
    "wff/gyro",
    "wff/animation",
    "rc/state-variant" -> Unit // read by the parent through LiveNode and poses()
    "rc/layout-states" -> Unit // read once for the tree by LayoutStates
    "rc/edit-highlight" -> Unit // read by its complication slot
    "wff/photos" -> Unit // read by its part-image
    "wff/raw" -> context.note(node, "raw WFF is not played by Remote Compose")
    else -> {
      val feature = WatchFaceFeatures[node.component]
      if (feature != null) {
        val ambient = ambientColors(node, p, context, feature)
        feature.draw(FeatureArgs(p.boundTo(context.complicationSlot), feature, ambient))
      } else if (WatchFaceComponents[node.component] == null) {
        context.note(node, "unknown component; skipped")
      }
    }
  }
}

@Composable
private fun Group(node: WatchFaceNode, live: LiveNode, context: TreeContext) {
  val shown = shown(live, context)
  if (!shown.drawn) return
  val frame = LocalWatchFaceFrame.current!!
  val (box, static) = partBox(live)
  // Its children are drawn at the group's opacity.
  val inner = context.within(alpha = shown.alpha)
  val poses = poses(node, context)
  WatchFaceLiveGroup(
    x = posed(box.x, poses) { it.x },
    y = posed(box.y, poses) { it.y },
    width = box.width,
    height = box.height,
    boxWidth = static.first,
    boxHeight = static.second,
    angle = live.number("angle", 0f),
    pivotX = live.float("pivotX", 0.5f),
    pivotY = live.float("pivotY", 0.5f),
    scaleX = posed(live.float("scaleX", 1f), poses) { it.scale },
    scaleY = posed(live.float("scaleY", 1f), poses) { it.scale },
    alpha = posedAlpha(shown.live, poses),
    hiddenInAmbient = shown.hiddenInAmbient,
    shownOnlyInAmbient = shown.shownOnlyInAmbient,
  ) {
    if (node.component == "wff/digital-clock") {
      // The clock's own box as the group resolved it, its parent's when it names none.
      val clock = LocalWatchFaceFrame.current ?: frame
      // The slot also holds the clock's own variants and launches, read through LiveNode.
      for (text in node.slots["texts"].orEmpty()) {
        if (text.component == "wff/time-text") {
          TimeText(text, inner, clock.boxWidth, clock.boxHeight)
        } else {
          Node(text, inner)
        }
      }
    }
    Children(node, inner, "content", "hands")
  }
}

/**
 * A `<Condition>`: each `<Compare>` drawn while its expression holds and no earlier one does, the
 * `<Default>` while none does. A compare whose expression cannot be played is noted and never
 * taken.
 */
@Composable
private fun Condition(node: WatchFaceNode, context: TreeContext) {
  val all = node.slots.values.flatten()
  // `<Compare expression="name">` names an `<Expression>` of the condition's `<Expressions>`,
  // which the design holds raw; a name with no definition is the expression itself.
  val named =
    all
      .filter { it.component == "wff/raw" }
      .flatMap { namedExpressions(it.properties["xml"].orEmpty()) }
      .toMap()
  var earlier: RemoteBoolean = false.rb
  for (branch in all) {
    when (branch.component) {
      "wff/compare" -> {
        val reference = context.props(branch)["expression"].orEmpty().trim()
        val condition =
          try {
            context.compiler.condition(named[reference] ?: reference)
          } catch (e: WffExpressionException) {
            context.note(branch, "the compare `$reference` is never taken: ${e.message}")
            continue
          }
        val taken = earlier.not().and(condition)
        ShownWhile(branch, taken, context)
        earlier = earlier.or(condition)
      }
      "wff/default" -> {
        ShownWhile(branch, earlier.not(), context)
        return
      }
    }
  }
}

/** [branch]'s parts, drawn only while [shown] holds (always, or never, when it is a constant). */
@Composable
private fun ShownWhile(branch: WatchFaceNode, shown: RemoteBoolean, context: TreeContext) {
  when (shown.constantValueOrNull) {
    false -> return
    true -> Children(branch, context, "content")
    null -> {
      val frame = LocalWatchFaceFrame.current!!
      WatchFaceLiveGroup(
        x = 0f.rf,
        y = 0f.rf,
        width = frame.boxWidth.rf,
        height = frame.boxHeight.rf,
        boxWidth = frame.boxWidth,
        boxHeight = frame.boxHeight,
        shown = shown,
      ) {
        Children(branch, context, "content")
      }
    }
  }
}

/** The `<Expression name="…">` definitions in a raw `<Expressions>` block. */
internal fun namedExpressions(xml: String): List<Pair<String, String>> =
  // `[\s\S]` spans lines on every platform; RegexOption.DOT_MATCHES_ALL is JVM-only.
  Regex(
      """<Expression\s+name\s*=\s*["']([^"']+)["']\s*>\s*(?:<!\[CDATA\[([\s\S]*?)]]>|([^<]*))\s*</Expression>""",
    )
    .findAll(xml)
    .map { it.groupValues[1] to decodeXml(it.groupValues[2].ifEmpty { it.groupValues[3] }).trim() }
    .toList()

private fun decodeXml(text: String) =
  text
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&quot;", "\"")
    .replace("&apos;", "'")
    .replace("&amp;", "&")

/**
 * A `<ListConfiguration>` / `<BooleanConfiguration>` scene container: each option's branch drawn
 * while the configuration's named value selects it, so a host switches layouts live. An undeclared
 * configuration draws its first branch.
 */
@Composable
private fun SceneConfiguration(node: WatchFaceNode, p: Props, context: TreeContext) {
  val options = node.slots["options"].orEmpty()
  val id = p["id"]
  if (id == null || context.configurations[id] == null) {
    context.note(node, "configuration `$id` is not declared; its first branch is drawn")
    options.firstOrNull()?.let { Children(it, context, "content") }
    return
  }
  for (option in options) {
    val optionId = option.properties["id"] ?: continue
    val selected = context.configurations.selected(id, optionId)
    if (selected == null) {
      context.note(option, "`$optionId` is not an option of `$id`; never drawn")
      continue
    }
    ShownWhile(option, selected, context)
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

/** The transform targets that drive a shape inside a part rather than the part itself. */
private val SHAPE_TARGETS = setOf("startAngle", "endAngle", "thickness")

@Composable
private fun PartDraw(live: LiveNode, shown: Shown, context: TreeContext, box: LiveBox) {
  val node = live.node
  val p = live.props
  val shapes = node.slots["content"].orEmpty().filter { it.component == "wff/shape" }
  if (shapes.isEmpty()) {
    // `none` draws nothing: paints left behind by a shape change in the editor stay unused.
    if (p["shape"] == "none") return
    // The shorthand: one inline shape from the part's own properties. An arc may carry its own
    // box, `shapeWidth` x `shapeHeight` around (`centerX`, `centerY`) inside the part.
    val shape = SHAPE_TYPES[p["shape"] ?: "ellipse"] ?: WatchFaceShape.ELLIPSE
    val arcW = live.number("shapeWidth", null)
    val arcH = live.number("shapeHeight", null)
    val drawn =
      if (shape == WatchFaceShape.ARC && arcW != null && arcH != null) {
        LiveBox(
          box.x + live.float("centerX", 0f) - arcW / 2f,
          box.y + live.float("centerY", 0f) - arcH / 2f,
          arcW,
          arcH,
        )
      } else {
        box
      }
    val fill = live.color("fillColor")?.let { LivePaint(fade(it, shown.alpha)) }
    val stroke =
      live.color("strokeColor")?.let {
        LivePaint(fade(it, shown.alpha), live.float("strokeWidth", 1f))
      }
    val start = live.float("startAngle", 0f)
    val sweep =
      liveArcSweep(start, live.float("endAngle", 360f), p["direction"] != "COUNTER_CLOCKWISE")
    val rx = live.float("cornerRadiusX", 0f)
    val ry = live.number("cornerRadiusY", null) ?: rx
    val lineStart = live.float("startX", 0f) to live.float("startY", 0f)
    val lineEnd =
      live.float("endX", Float.NaN).orIf(box.width) to
        live.float("endY", Float.NaN).orIf(box.height)
    WatchFaceCanvas {
      for (paint in listOfNotNull(fill, stroke)) {
        drawLiveShape(shape, drawn, paint, rx, ry, start, sweep, lineStart, lineEnd)
      }
    }
    return
  }
  // Transforms of an arc's angles or a stroke's thickness on the part reach its shapes.
  val inherited =
    LiveNode.ownModifiers(node).filter {
      it.component == "wff/transform" && LiveNode.targetOf(context.props(it)) in SHAPE_TARGETS
    }
  WatchFaceLiveGroup(
    x = box.x,
    y = box.y,
    width = box.width,
    height = box.height,
    boxWidth = box.width.constantValueOrNull ?: LocalWatchFaceFrame.current!!.boxWidth,
    boxHeight = box.height.constantValueOrNull ?: LocalWatchFaceFrame.current!!.boxHeight,
  ) {
    for (shapeNode in shapes) {
      Shape(shapeNode, inherited, shown, context, box.width, box.height)
    }
  }
}

/** NaN for "unset": [fallback] then. */
private fun RemoteFloat.orIf(fallback: RemoteFloat): RemoteFloat =
  if (constantValueOrNull?.isNaN() == true) fallback else this

@Composable
private fun Shape(
  shapeNode: WatchFaceNode,
  inherited: List<WatchFaceNode>,
  shown: Shown,
  context: TreeContext,
  w: RemoteFloat,
  h: RemoteFloat,
) {
  val s = context.props(shapeNode)
  // An unset shape is an ellipse, as for the shorthand form.
  val shape = SHAPE_TYPES[s["shape"] ?: "ellipse"] ?: return
  val own = LiveNode.ownModifiers(shapeNode)
  val live = LiveNode(shapeNode, s, context, inherited + own)
  val paints =
    shapeNode.slots["content"].orEmpty().filter {
      it.component == "wff/fill" || it.component == "wff/stroke"
    }
  for (other in shapeNode.slots.values.flatten()) {
    if (
      other.component !in
        setOf("wff/fill", "wff/stroke", "wff/transform", "wff/variant", "wff/gyro")
    ) {
      context.note(other, "a ${other.component} inside a shape is not played; drawn static")
    }
  }
  val thicknessTransforms =
    (inherited + own).filter { LiveNode.targetOf(context.props(it)) == "thickness" }
  fun paintOf(component: String): LivePaint? {
    val paintNode = paints.firstOrNull { it.component == component } ?: return null
    val pp = context.props(paintNode)
    val paintLive =
      LiveNode(paintNode, pp, context, thicknessTransforms + LiveNode.ownModifiers(paintNode))
    val brush = gradient(paintNode, shown.alpha, context)
    val color = paintLive.color("color")
    if (color == null && brush == null) return null
    for (other in paintNode.slots.values.flatten()) {
      if (other.component == "wff/raw") {
        context.note(
          other,
          "raw XML in a paint (a gradient, say) is not played; drawn with its flat colour",
        )
      }
    }
    return LivePaint(
      color = if (brush != null) RemoteColor(0xFFFFFFFF.toInt()) else fade(color!!, shown.alpha),
      strokeWidth = if (component == "wff/stroke") paintLive.float("thickness", 1f) else null,
      roundCap = pp["cap"] == "ROUND",
      brush = brush,
    )
  }
  val fill = paintOf("wff/fill")
  val stroke = paintOf("wff/stroke")
  val box =
    if (shape == WatchFaceShape.ARC) {
      val cw = live.number("width", null) ?: w
      val ch = live.number("height", null) ?: h
      LiveBox(
        (live.number("centerX", null) ?: (w / 2f)) - cw / 2f,
        (live.number("centerY", null) ?: (h / 2f)) - ch / 2f,
        cw,
        ch,
      )
    } else {
      LiveBox(
        live.float("x", 0f),
        live.float("y", 0f),
        live.number("width", null) ?: w,
        live.number("height", null) ?: h,
      )
    }
  val start = live.float("startAngle", 0f)
  val sweep =
    liveArcSweep(start, live.float("endAngle", 360f), s["direction"] != "COUNTER_CLOCKWISE")
  val rx = live.float("cornerRadiusX", 0f)
  val ry = live.number("cornerRadiusY", null) ?: rx
  val lineStart = live.float("startX", 0f) to live.float("startY", 0f)
  val lineEnd =
    (live.number("endX", null) ?: box.width) to (live.number("endY", null) ?: box.height)
  WatchFaceCanvas {
    for (paint in listOfNotNull(fill, stroke)) {
      drawLiveShape(shape, box, paint, rx, ry, start, sweep, lineStart, lineEnd)
    }
  }
}

/**
 * The `wff/linear-gradient`, `wff/radial-gradient` or `wff/sweep-gradient` a fill or stroke holds,
 * as a brush in the part's pixels with its colours faded by [alpha]; null without one.
 */
private fun gradient(paint: WatchFaceNode, alpha: Float, context: TreeContext): RemoteShaderBrush? {
  val node = paint.slots.values.flatten().firstOrNull { it.component in GRADIENTS } ?: return null
  val p = context.props(node)
  val live = LiveNode(node, p, context)
  val colors =
    p["colors"]
      ?.trim()
      ?.split(Regex("\\s+"))
      ?.filter { it.isNotEmpty() }
      ?.mapNotNull { raw ->
        p.remoteColorOf(raw).also {
          if (it == null) context.note(node, "colour `$raw` is not a colour")
        }
      }
      .orEmpty()
  if (colors.isEmpty()) {
    context.note(node, "a gradient without colours is drawn with its paint's flat colour")
    return null
  }
  val drawn = (if (colors.size == 1) colors + colors else colors).map { fade(it, alpha) }
  val stated =
    p["positions"]
      ?.trim()
      ?.split(Regex("\\s+"))
      ?.filter { it.isNotEmpty() }
      ?.map {
        it.toFloatOrNull()?.coerceIn(0f, 1f)
      }
  val positions =
    stated
      ?.takeIf { list ->
        list.size == drawn.size &&
          list.all { it != null } &&
          list.filterNotNull().zipWithNext().all { (a, b) -> a <= b }
      }
      ?.filterNotNull()
      ?: drawn.indices
        .map { it / (drawn.size - 1).toFloat() }
        .also {
          if (stated != null)
            context.note(
              node,
              "positions `${p["positions"]}` do not fit its colours; spread evenly",
            )
        }
  val stops = LiveStops(positions, drawn)
  return when (node.component) {
    "wff/linear-gradient" ->
      linearBrush(
        stops,
        live.float("startX", 0f),
        live.float("startY", 0f),
        live.float("endX", 0f),
        live.float("endY", 0f),
      )
    "wff/radial-gradient" ->
      radialBrush(
        stops,
        live.float("centerX", 0f),
        live.float("centerY", 0f),
        live.float("radius", 0f),
      )
    else -> {
      val start = live.float("startAngle", 0f)
      val end = live.float("endAngle", 360f)
      val clockwise = p["direction"] != "COUNTER_CLOCKWISE"
      val centerX = live.float("centerX", 0f)
      val centerY = live.float("centerY", 0f)
      val a = start.constantValueOrNull
      val b = end.constantValueOrNull
      if (a != null && b != null) sweepBrush(stops, centerX, centerY, a, b, clockwise)
      else liveSweepBrush(stops, centerX, centerY, start, end, clockwise)
    }
  }
}

private val GRADIENTS = setOf("wff/linear-gradient", "wff/radial-gradient", "wff/sweep-gradient")

private val ALIGN =
  mapOf(
    "START" to WatchFaceTextAlign.START,
    "CENTER" to WatchFaceTextAlign.CENTER,
    "END" to WatchFaceTextAlign.END,
  )

/** The typeface a text's `family` names; null for the device's own (`SYNC_TO_DEVICE`). */
private fun typeface(family: String?): RemoteTypeface? = namedTypeface(family)

@Composable
private fun PartText(live: LiveNode, shown: Shown, context: TreeContext, box: LiveBox) {
  val node = live.node
  val p = live.props
  // A part with parameters and no text shows its first parameter, as the canvas does.
  val raw = p["text"].orEmpty().ifEmpty { if (p["parameters"].isNullOrBlank()) "" else "%s" }
  val text =
    template(raw, p["parameters"], context.complicationSlot, context.compiler) {
      context.note(node, it)
    }
  if (!p["circleStartAngle"].isNullOrBlank()) {
    CircularText(live, shown, context, box, text)
  } else {
    TreeText(live, shown, context, box, text, 32f)
  }
}

/**
 * A part-text laid along a circle (`<TextCircular>`): centred in the part and as big as it unless
 * the circle says, between its start and end angles.
 */
@Composable
private fun CircularText(
  live: LiveNode,
  shown: Shown,
  context: TreeContext,
  box: LiveBox,
  text: RemoteString,
) {
  val p = live.props
  if (!p["bitmapFont"].isNullOrBlank()) {
    context.note(live.node, "a bitmap font along a circle is drawn with the default font")
  }
  val color = fade(live.color("color") ?: RemoteColor(0xFFFFFFFF.toInt()), shown.alpha)
  val align = ALIGN[p["align"]?.uppercase()] ?: WatchFaceTextAlign.CENTER
  // The path is a constant: a circle that moves is drawn where it starts.
  fun constant(attribute: String, fallback: () -> Float): Float {
    val value = live.number(attribute, null) ?: return fallback()
    return value.constantValueOrNull
      ?: fallback().also {
        context.note(live.node, "a live `$attribute` is drawn at its default; angles may move")
      }
  }
  fun boxValue(value: RemoteFloat, what: String): Float =
    value.constantValueOrNull
      ?: 0f.also { context.note(live.node, "a live part $what is not followed by its circle") }
  val boxX = boxValue(box.x, "x")
  val boxY = boxValue(box.y, "y")
  val boxWidth = boxValue(box.width, "width")
  val boxHeight = boxValue(box.height, "height")
  val centerX = boxX + constant("circleCenterX") { boxWidth / 2f }
  val centerY = boxY + constant("circleCenterY") { boxHeight / 2f }
  val radius =
    minOf(constant("circleWidth") { boxWidth }, constant("circleHeight") { boxHeight }) / 2f
  val start = live.float("circleStartAngle", 0f)
  val end =
    live.number("circleEndAngle", null)
      ?: start.also {
        context.note(live.node, "circleEndAngle is unset; the text is placed at circleStartAngle")
      }
  val clockwise = !p["circleDirection"].equals("COUNTER_CLOCKWISE", ignoreCase = true)
  val fontSize = live.float("fontSize", 32f)
  val size = fontSize.constantValueOrNull ?: 32f
  val face = typeface(p["family"])
  val anchor =
    when (align) {
      WatchFaceTextAlign.START -> start
      // Half way along the directed, wrapped sweep: 300 to 60 clockwise centres on 0, not 180.
      WatchFaceTextAlign.CENTER -> start + liveArcSweep(start, end, clockwise) / 2f
      WatchFaceTextAlign.END -> end
    }
  // Glyphs stand outward from the baseline on clockwise text, so it sits a cap height inside the
  // circle; on counter-clockwise text they hang inward, so it sits a descent inside.
  val baseline = radius - size * (if (clockwise) CAP_HEIGHT else DESCENT)
  val width = measuredTextWidth(text, fontSize, p["family"])
  WatchFaceCanvas {
    val paint = RemotePaint {
      this.color = color
      textSize = fontSize
      if (face != null) typeface = face
    }
    drawTextAlongCircle(text, centerX, centerY, baseline, anchor, width, align, clockwise, paint)
  }
}

/** Text drawn with its live size, colour and family, or with its bitmap font. */
@Composable
private fun TreeText(
  live: LiveNode,
  shown: Shown,
  context: TreeContext,
  box: LiveBox,
  text: RemoteString,
  defaultSize: Float,
) {
  val p = live.props
  val color = fade(live.color("color") ?: RemoteColor(0xFFFFFFFF.toInt()), shown.alpha)
  val align = ALIGN[p["align"]?.uppercase()] ?: WatchFaceTextAlign.CENTER
  val fontName = p["bitmapFont"]?.trim()?.takeIf { it.isNotEmpty() }
  if (fontName != null) {
    val font = context.bitmapFonts[fontName]?.let { bitmapFont(it, context) }
    if (font != null) {
      WatchFaceCanvas { drawBitmapFontText(text, font, box, color, align) }
      return
    }
    context.note(live.node, "bitmap font `$fontName` is not declared; drawn with the default font")
  }
  val fontSize = live.float("fontSize", defaultSize)
  val face = typeface(p["family"])
  WatchFaceCanvas { drawLiveBoxText(text, box, fontSize, color, align, face) }
}

/**
 * A `wff/bitmap-font` as Remote Compose draws one: each `<Character>` and `<Word>` a glyph whose
 * bitmap is the named bitmap of its resource, a faint box of the glyph's size until the host sets
 * it.
 */
private fun bitmapFont(node: WatchFaceNode, context: TreeContext): RemoteBitmapFont? {
  val glyphs =
    node.slots.values.flatten().mapNotNull { glyph ->
      if (glyph.component != "wff/bitmap-character" && glyph.component != "wff/bitmap-word") {
        return@mapNotNull null
      }
      val g = context.props(glyph)
      val name = g["name"]?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
      val resource = g["resource"]?.takeIf { it.isNotBlank() }
      val width = g.int("width") ?: 0
      val height = g.int("height") ?: 0
      if (resource == null || width <= 0 || height <= 0) {
        context.note(glyph, "a glyph needs a resource, a width and a height; left out")
        return@mapNotNull null
      }
      RemoteBitmapFont.Glyph(
        name,
        context.resourceImage(resource, Placeholders.frame(width, height)),
        (g.int("marginLeft") ?: 0).toShort(),
        (g.int("marginTop") ?: 0).toShort(),
        (g.int("marginRight") ?: 0).toShort(),
        (g.int("marginBottom") ?: 0).toShort(),
        width.toShort(),
        height.toShort(),
      )
    }
  if (glyphs.isEmpty()) return null
  return RemoteBitmapFont(glyphs, emptyMap())
}

@Composable
private fun TimeText(
  node: WatchFaceNode,
  context: TreeContext,
  clockWidth: Float,
  clockHeight: Float,
) {
  val live = LiveNode(node, context.props(node), context)
  val shown = shown(live, context)
  if (!shown.drawn) return
  val box =
    LiveBox(
      live.float("x", 0f),
      live.float("y", 0f),
      live.float("width", clockWidth),
      live.float("height", clockHeight),
    )
  val text =
    WatchFaceTime.format(
      WatchFaceTime.withHourFormat(live.props["format"] ?: "hh:mm", live.props["hourFormat"]),
    )
  Placed(live, shown, box, clockWidth, clockHeight, angle = null, scaled = false) { inner ->
    TreeText(live, shown, context, inner, text, 48f)
  }
}

@Composable
private fun ClockHand(live: LiveNode, context: TreeContext) {
  val p = live.props
  val hand =
    when (p["type"]) {
      "hour" -> WatchFaceHand.HOUR
      "minute" -> WatchFaceHand.MINUTE
      else -> WatchFaceHand.SECOND
    }
  val shown = shown(live, context)
  if (!shown.drawn) return
  val w = live.constant("width", 12f) ?: 12f
  val h = live.constant("height", 200f) ?: 200f
  val tint = live.color("tintColor")
  val resource = p["resource"]?.trim()?.takeIf { it.isNotEmpty() }
  val box =
    LiveBox(
      live.float("x", 0f),
      live.float("y", 0f),
      live.float("width", 12f),
      live.float("height", 200f),
    )
  // The hand turns with its clock value, plus its own angle.
  val angle = hand.angle() + live.float("angle", 0f)
  Placed(live, shown, box, w, h, angle = angle, scaled = false) { inner ->
    if (resource == null) {
      WatchFaceCanvas {
        drawLiveShape(
          WatchFaceShape.ROUND_RECTANGLE,
          inner,
          LivePaint(fade(tint ?: RemoteColor(0xFFFFFFFF.toInt()), shown.alpha)),
          (w / 2f).rf,
          (w / 2f).rf,
          0f.rf,
          0f.rf,
          0f.rf to 0f.rf,
          0f.rf to 0f.rf,
        )
      }
    } else {
      // The hand's bitmap from the host; a white bar, tinted, until it is set.
      val image = context.resourceImage(resource, Placeholders.hand(w, h))
      WatchFaceCanvas { drawLiveImage(image, inner, shown.alpha, tint) }
    }
  }
}

@Composable
private fun PartImage(live: LiveNode, context: TreeContext) {
  val node = live.node
  val p = live.props
  val kind = SLOT_IMAGES[p["resource"]?.trim()]
  val slot = context.complicationSlot
  if (kind != null) {
    if (slot == null) {
      context.note(node, "${p["resource"]} outside a complication is not drawn")
      return
    }
    // A complication's image, from the provider through the slot's named image, tinted as WFF
    // tints a monochromatic image by the part's `tintColor`.
    val tint = live.color("tintColor")
    Part(live, context) { box, shown ->
      val image = WatchFaceComplicationData.image(slot, kind.field)
      WatchFaceCanvas { drawLiveImage(image, box, shown.alpha, tint) }
    }
    return
  }
  val photos = node.slots.values.flatten().firstOrNull { it.component == "wff/photos" }
  val image: RemoteImageBitmap =
    if (photos != null) {
      val source = context.props(photos)["source"]?.trim().orEmpty()
      val id = Regex("""\[CONFIGURATION\.([^\]]+)]""").matchEntire(source)?.groupValues?.get(1)
      if (id == null) {
        context.note(
          photos,
          "photos with source `$source` name no configuration; drawn as the placeholder",
        )
      }
      val album = designPhotos(id ?: "photos", context)
      val change = context.props(photos)["change"]?.trim()?.takeIf { it.isNotEmpty() }
      if (change.equals("TAP", ignoreCase = true) && album.size >= 2) {
        // The design's own photos, stepped through by a tap the document handles itself.
        val tint = live.color("tintColor")
        Part(live, context) { box, shown ->
          TappedPhotos(
            album.map { context.namedImage(it, context.images.getValue(it)) },
            box,
            shown.alpha,
            tint,
          )
        }
        return
      }
      if (change != null) {
        val why =
          if (change.equals("TAP", ignoreCase = true)) {
            "played only over two or more design photos (`${WatchFaceData.photo(id ?: "photos", 0)}`, `.1`, …)"
          } else {
            "not played"
          }
        context.note(photos, "photos change on `$change` is $why; the host sets the photo shown")
      }
      // A design's single photo is what the named bitmap holds until the host sets one.
      val first = album.firstOrNull()?.let { context.images[it] }
      context.namedImage(WatchFaceData.photos(id ?: "photos"), first ?: Placeholders.frame())
    } else {
      val resource = p["resource"]?.trim()?.takeIf { it.isNotEmpty() }
      if (resource == null) {
        context.note(node, "a part image without a resource draws nothing")
        return
      }
      context.resourceImage(resource, Placeholders.frame())
    }
  val tint = live.color("tintColor")
  Part(live, context) { box, shown ->
    WatchFaceCanvas { drawLiveImage(image, box, shown.alpha, tint) }
  }
}

@Composable
private fun ComplicationSlot(node: WatchFaceNode, p: Props, context: TreeContext) {
  val slotId = p.int("slotId") ?: 0
  val live = LiveNode(node, p, context)
  // The slot's own alpha and ambient variants hide or fade everything it draws.
  val shown = shown(live, context)
  if (!shown.drawn) return
  val (box, static) = partBox(live)
  val (w, h) = static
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
  val poses = poses(node, context)
  // While the editor focuses this slot it grows a little and a ring draws round it (§5.3).
  val highlight = if (context.states.editable) context.states.highlight(slotId) else null
  val grow = highlight?.let { it * EDIT_HIGHLIGHT_GROWTH + 1f }
  val scale = posed(1f, poses) { it.scale }.let { base -> grow?.let { base * it } ?: base }
  val alpha = posedAlpha(shown.live, poses)
  WatchFaceLiveGroup(
    x = posed(box.x, poses) { it.x },
    y = posed(box.y, poses) { it.y },
    width = box.width,
    height = box.height,
    boxWidth = w,
    boxHeight = h,
    angle = live.number("angle", 0f),
    pivotX = live.float("pivotX", 0.5f),
    pivotY = live.float("pivotY", 0.5f),
    scaleX = scale,
    scaleY = scale,
    alpha = alpha,
    hiddenInAmbient = shown.hiddenInAmbient,
    shownOnlyInAmbient = shown.shownOnlyInAmbient,
    // A complication's drawing stays inside its slot, or the bounding box it states.
    clip = true,
    clipArea = boundingArea(p, w, h),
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
  if (highlight != null) {
    val ring = node.slots["variants"].orEmpty().firstOrNull { it.component == "rc/edit-highlight" }
    EditHighlight(ring?.let(context::props), box, w, h, poses, highlight, alpha, shown, live)
  }
}

/** How much a focused slot grows while the editor highlights it. */
private const val EDIT_HIGHLIGHT_GROWTH = 0.08f

/**
 * A complication slot's editing highlight: a ring round the slot as it grows, drawn at [highlight]
 * (times the slot's own opacity) outside the slot's clip. [ring] is the slot's `rc/edit-highlight`,
 * or null for the default: a white circle 4 px wide, 6 px out.
 */
@Composable
private fun EditHighlight(
  ring: Props?,
  box: LiveBox,
  w: Float,
  h: Float,
  poses: List<WatchFacePose>,
  highlight: RemoteFloat,
  alpha: RemoteFloat?,
  shown: Shown,
  live: LiveNode,
) {
  val stroke = ring?.float("stroke") ?: 4f
  val padding = ring?.float("padding") ?: 6f
  val color = ring?.color("color") ?: 0xFFFFFFFF
  val rounded = ring?.get("shape")?.trim().equals("roundRect", ignoreCase = true)
  // The ring sits round the grown slot, about the slot's centre, the stroke inside its padding.
  val growth = 1f + EDIT_HIGHLIGHT_GROWTH
  val half = stroke / 2f
  WatchFaceLiveGroup(
    x = posed(box.x, poses) { it.x },
    y = posed(box.y, poses) { it.y },
    width = box.width,
    height = box.height,
    boxWidth = w,
    boxHeight = h,
    angle = live.number("angle", 0f),
    pivotX = live.float("pivotX", 0.5f),
    pivotY = live.float("pivotY", 0.5f),
    scaleX = posed(1f, poses) { it.scale },
    scaleY = posed(1f, poses) { it.scale },
    alpha = alpha?.let { it * highlight } ?: highlight,
    hiddenInAmbient = shown.hiddenInAmbient,
    shownOnlyInAmbient = shown.shownOnlyInAmbient,
  ) {
    WatchFaceCanvas {
      val paint = stroke(color, stroke)
      if (rounded) {
        val left = w / 2f - (w / 2f * growth + padding) + half
        val top = h / 2f - (h / 2f * growth + padding) + half
        val right = w - left
        val bottom = h - top
        val corner = minOf(right - left, bottom - top) / 4f
        drawRoundRect(
          paint,
          RemoteOffset(left.rf, top.rf),
          RemoteSize((right - left).rf, (bottom - top).rf),
          RemoteCornerRadius(corner.rf, corner.rf),
        )
      } else {
        val radius = maxOf(w, h) / 2f * growth + padding - half
        drawCircle(paint, radius.rf, RemoteOffset((w / 2f).rf, (h / 2f).rf))
      }
    }
  }
}

/** The complication slot an `rc/expandable-slot` wraps: the first in its `compact` slot. */
private fun expandableSlotNode(node: WatchFaceNode): WatchFaceNode? =
  node.slots["compact"].orEmpty().firstOrNull { it.component == "wff/complication-slot" }

/** The slot id of the complication an `rc/expandable-slot` wraps, as its design writes it. */
internal fun expandableSlotId(node: WatchFaceNode): Int? =
  expandableSlotNode(node)?.let { it.properties["slotId"]?.trim()?.toFloatOrNull()?.toInt() ?: 0 }

/**
 * An `rc/expandable-slot`: its `compact` complication slot, which grows into the card its `card*`
 * properties place while the slot's expanded state is on, and its `expanded` content inside the
 * card. Its `cue` (the slot's shape, say) shrinks into a badge in the card rather than fading. WFF
 * keeps the compact slot and the cue as they are at rest.
 */
@Composable
private fun ExpandableSlot(node: WatchFaceNode, p: Props, context: TreeContext) {
  val compact = node.slots["compact"].orEmpty()
  val slot = expandableSlotNode(node)
  if (slot == null) {
    context.note(node, "an expandable slot wraps no complication slot; it is drawn as it is")
    for (child in compact) Node(child, context)
    return
  }
  val slotId = expandableSlotId(node) ?: 0
  val state = context.states[WatchFaceStates.expandedId(slotId)] ?: return
  val sp = context.props(slot)
  // The slot's live rect: its <Transform>s and ambient variants move it as they move the slot.
  val (box, _) = partBox(LiveNode(slot, sp, context))
  val x = sp.float("x") ?: 0f
  val y = sp.float("y") ?: 0f
  val width = sp.float("width") ?: 0f
  val height = sp.float("height") ?: 0f
  val card =
    WatchFaceClipArea(
      p.float("cardX") ?: x,
      p.float("cardY") ?: y,
      p.float("cardWidth") ?: width,
      p.float("cardHeight") ?: height,
    )
  WatchFaceLiveExpandableSlot(
    state,
    box.x,
    box.y,
    box.width,
    box.height,
    card,
    cornerRadius = p.float("cornerRadius") ?: WatchFaceExpandableDefaults.CORNER_RADIUS,
    compactCornerRadius = p.float("compactCornerRadius") ?: (minOf(width, height) / 2f),
    cardColor = p.color("cardColor") ?: WatchFaceExpandableDefaults.CARD_COLOR,
    poses = poses(slot, context),
    cueAt =
      WatchFaceExpandableCue(
        p.float("cueX") ?: WatchFaceExpandableDefaults.CUE_INSET,
        p.float("cueY") ?: WatchFaceExpandableDefaults.CUE_INSET,
        p.float("cueSize") ?: WatchFaceExpandableDefaults.CUE_SIZE,
      ),
    // The cue reads its slot's data too: a progress ring keeps showing progress as a badge.
    cue =
      node.slots["cue"]
        ?.takeIf { it.isNotEmpty() }
        ?.let { cue ->
          {
            val inner = context.within(complicationSlot = slotId)
            for (child in cue) Node(child, inner)
          }
        },
    compact = { for (child in compact) Node(child, context) },
    expanded = {
      // The card reads its slot's data, as the slot's own layouts do.
      val inner = context.within(complicationSlot = slotId)
      for (child in node.slots["expanded"].orEmpty()) Node(child, inner)
    },
  )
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

/** [color] with its alpha scaled by [alpha], 0..1: how a part's own `alpha` reaches its paint. */
internal fun fade(color: Long, alpha: Float): Long {
  if (alpha >= 1f) return color
  return ConfigurationColors.derived(color) { argb ->
    val a = ((argb ushr 24) and 0xFF).toFloat() * alpha
    (a.toLong().coerceIn(0L, 255L) shl 24) or (argb and 0xFFFFFFL)
  }
}

/**
 * A `<Template>`: [text] with each `%s` / `%d` / `%f` specifier replaced by the next parameter and
 * `%%` by a percent sign. Clock sources become expressions, zero-padded to a specifier's width
 * (`%02d`); a complication's `[COMPLICATION.TEXT]` / `[COMPLICATION.TITLE]` the named string the
 * host fills for [complicationSlot]; any other parameter is compiled by [compiler] as an
 * expression, a number printed whole for `%d` and with its precision for `%f`; what cannot be
 * played is reported and shown as `--`.
 */
internal fun template(
  text: String,
  parameters: String?,
  complicationSlot: Int?,
  compiler: WffExpressionCompiler? = null,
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
    add(source(params.getOrNull(next++), spec, complicationSlot, compiler, note))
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

/** The plain clock sources whose own text is zero-padded to two digits. */
private val PADDED_SOURCES =
  setOf(
    "[HOUR_0_11_Z]",
    "[HOUR_1_12_Z]",
    "[HOUR_0_23_Z]",
    "[HOUR_1_24_Z]",
    "[MINUTE_Z]",
    "[SECOND_Z]",
    "[DAY_Z]",
    "[MONTH_Z]",
    "[YEAR_S]",
  )

private fun source(
  expression: String?,
  spec: TemplateSpecifier,
  complicationSlot: Int?,
  compiler: WffExpressionCompiler?,
  note: (String) -> Unit,
): RemoteString {
  if (expression == null) return "".rs
  fun text(value: RemoteString): RemoteString {
    if (spec.width > 0 || spec.precision != null) {
      note("a width or precision on text source $expression is not played")
    }
    return value
  }
  if (expression.startsWith("[COMPLICATION.") && complicationSlot == null) {
    note("$expression outside a complication is shown as --")
    return "--".rs
  }
  val compile =
    compiler
      ?: WffExpressionCompiler { wffSource(it, complicationSlot, Configurations(emptyMap())) }
  val value =
    try {
      compile.value(expression)
    } catch (e: WffExpressionException) {
      note("parameter $expression is shown as --: ${e.message}")
      return "--".rs
    }
  return when (value) {
    is WffLive.Text -> text(value.value)
    else -> {
      val number = compile.number(value)
      if (spec.kind == 'f') {
        val decimals = spec.precision ?: 6
        number.toRemoteStringWithPadding(
          WatchFaceTime.UNPADDED_WIDTH.toShort(),
          decimals.toShort(),
          TextFromFloat.PAD_PRE_NONE or TextFromFloat.PAD_AFTER_ZERO,
        )
      } else {
        // A whole number: `%d` rounds, `%s` prints a clock value as its digits.
        val natural = if (expression.trim() in PADDED_SOURCES) 2 else 1
        WatchFaceTime.digits(
          if (spec.kind == 'd') round(number) else number,
          spec.pad(natural, note),
        )
      }
    }
  }
}
