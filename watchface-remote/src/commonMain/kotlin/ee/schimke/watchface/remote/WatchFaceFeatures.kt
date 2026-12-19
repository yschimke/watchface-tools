package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable

/**
 * The watch face feature components: thirty `rc/…` components, each a feature surveyed across
 * digital, analog, realistic and brand-style faces (see `docs/design/watch-face-features.md`).
 *
 * This registry is the one place each is described. [WatchFaceComponents] lists them,
 * [RemoteWatchFaceTree] plays them from a design's nodes, and the `rc-watchface` UI Builder catalog
 * reads their properties from `ui-builder-catalog-remote/features.json`, which a JVM test writes
 * from here — so the catalog, the player and the composables cannot disagree on a property.
 */
public object WatchFaceFeatures {
  /** A property's type, as the UI Builder catalog writes it. */
  public enum class PropertyType(public val jsonType: String) {
    NUMBER("number"),
    INTEGER("integer"),
    STRING("string"),

    /** `#aarrggbb`, `[CONFIGURATION.<id>.<n>]`, or `none` where the property is optional. */
    COLOR("string"),
    BOOLEAN("boolean");

    internal val argument: ArgumentKind
      get() =
        when (this) {
          NUMBER -> ArgumentKind.FLOAT
          INTEGER -> ArgumentKind.INT
          STRING -> ArgumentKind.STRING
          COLOR -> ArgumentKind.COLOR
          BOOLEAN -> ArgumentKind.BOOLEAN
        }
  }

  /**
   * A component as a call: [function] with every property passed as its parameter. What a source
   * exporter writes for a design node; the catalog publishes it so the exporter is told, not
   * taught.
   */
  public class RemoteCall
  internal constructor(
    public val function: String,
    public val imports: List<String>,
    public val arguments: List<Property>,
  )

  /**
   * How a property's value is written as a Kotlin argument when a design is exported as source: the
   * vocabulary a code generator interprets, so it needs no knowledge of any one component.
   */
  public enum class ArgumentKind(public val wire: String) {
    /** `12f`. */
    FLOAT("float"),
    /** `12`, clamped to [Property.min]..[Property.max] when they are set. */
    INT("int"),
    /** `true` / `false`; with [Property.trueWhen], true when the value is that word. */
    BOOLEAN("boolean"),
    /** A string literal. */
    STRING("string"),
    /** A colour literal (`0xAARRGGBB`), configuration references resolved. */
    COLOR("color"),
    /** As [COLOR], or `null` for `none`. */
    OPTIONAL_COLOR("optionalColor"),
    /**
     * A constant of [Property.template]'s enum class: the value upper-cased with `-` as `_`; one
     * the enum does not have falls back to the default.
     */
    ENUM("enum"),
    /** `setOf(3, 6)` from `3,6`; `emptySet()` for none. */
    INT_SET("intSet"),
  }

  /**
   * One property of a feature: its name, type, default and meaning, and how it is passed to the
   * composable — [parameter], written as [argument], inside [template] (Kotlin with `%s` where the
   * value goes) when there is one, needing [imports].
   */
  public data class Property(
    val name: String,
    val type: PropertyType,
    val default: String?,
    val notes: String,
    val allowedValues: List<String> = emptyList(),
    val parameter: String = name,
    val argument: ArgumentKind = type.argument,
    val template: String? = null,
    val imports: List<String> = emptyList(),
    val min: Int? = null,
    val max: Int? = null,
    val trueWhen: String? = null,
  )

  /** A feature component. */
  public class Feature
  internal constructor(
    /** The `rc/…` component id. */
    public val id: String,
    public val displayName: String,
    /** The menu group: dial finishes, markers, hands, complications, movements, digital, data. */
    public val group: String,
    /** The composable's simple name, in `ee.schimke.watchface.remote`. */
    public val composable: String,
    public val description: String,
    /** The kinds of face the feature was surveyed on. */
    public val seenOn: List<String>,
    public val properties: List<Property>,
    internal val draw: @Composable (FeatureArgs) -> Unit,
  ) {
    /** This feature as a call, for source export. */
    public val call: RemoteCall
      get() =
        RemoteCall(
          composable,
          (listOf("$LIBRARY.$composable") + properties.flatMap { it.imports }).distinct(),
          properties,
        )
  }

  /** The package the composables are in. */
  public const val LIBRARY: String = "ee.schimke.watchface.remote"

  /** The menu group of the first Remote-Compose-only components. */
  public const val REMOTE: String = "Remote Compose"

  public const val DIAL: String = "Dial finishes"
  public const val MARKERS: String = "Markers"
  public const val HANDS: String = "Hands"
  public const val COMPLICATIONS: String = "Complications"
  public const val MOVEMENTS: String = "Movements"
  public const val DIGITAL: String = "Digital displays"
  public const val DATA: String = "Data dials"

  /** The menu group of the primitives every other drawing can be built from. */
  public const val PRIMITIVES: String = "Primitives"

  /** The groups, in menu order. */
  public val groups: List<String> =
    listOf(
      DIAL,
      MARKERS,
      HANDS,
      COMPLICATIONS,
      MOVEMENTS,
      DIGITAL,
      DATA,
    )

  /** The thirty surveyed features. */
  public val all: List<Feature> by lazy { featureList() }

  /** The first Remote-Compose-only components: rings, ticks, curved text, a world clock. */
  public val basics: List<Feature> by lazy { basicList() }

  /**
   * The primitives: an arc gauge, a weighted arc, a scale, scale labels, a pointer, a sector, a
   * value text and a slot image, each bound to any value [WatchFaceData.source] reads — the time
   * (in any zone), the wearer's data, the stopwatch or a complication slot — plus a polygon, a
   * shape repeater, the time in words and a stopwatch pusher. The other components are fixed
   * arrangements of what these draw.
   */
  public val primitives: List<Feature> by lazy { primitiveList() }

  /** Every `rc/…` component: [primitives], [basics], then [all]. */
  public val components: List<Feature> by lazy { primitives + basics + all }

  /** [PRIMITIVES], [REMOTE], then [groups]: every component's menu group, in menu order. */
  public val componentGroups: List<String> = listOf(PRIMITIVES, REMOTE) + groups

  private val byId by lazy { components.associateBy { it.id } }

  public operator fun get(id: String): Feature? = byId[id]
}

/** A node's properties read against a feature's declared defaults. */
internal class FeatureArgs(
  private val props: Props,
  private val feature: WatchFaceFeatures.Feature,
  /** Each colour property's ambient colour, from its AMBIENT `<Variant>` ([ambientColors]). */
  private val ambient: Map<String, Long> = emptyMap(),
) {
  private fun default(name: String): String? =
    feature.properties.firstOrNull { it.name == name }?.default

  fun float(name: String): Float = props.float(name) ?: default(name)?.toFloatOrNull() ?: 0f

  fun int(name: String): Int = props.int(name) ?: default(name)?.toFloatOrNull()?.toInt() ?: 0

  fun bool(name: String): Boolean =
    (props[name]?.trim()?.lowercase() ?: default(name))?.let { it == "true" } ?: false

  fun string(name: String): String = props[name] ?: default(name).orEmpty()

  fun color(name: String): Long = optionalColor(name) ?: 0xFFFFFFFF

  /** A colour that may be `none`: null then. */
  fun optionalColor(name: String): Long? {
    val raw = props[name]?.trim()
    val night = ambient[name]
    // `none` is transparent when its ambient variant gives a colour, else nothing is drawn.
    if (raw.equals("none", ignoreCase = true)) return night?.let { ambientColor(0L, it) }
    val base = props.color(name) ?: default(name)?.let(::parseColor)
    if (night == null) return base
    return ambientColor(base ?: 0L, night)
  }

  inline fun <reified E : Enum<E>> choice(name: String): E {
    val raw = string(name).trim().uppercase().replace('-', '_')
    return enumValues<E>().firstOrNull { it.name == raw }
      ?: enumValueOf(default(name)!!.uppercase().replace('-', '_'))
  }

  /** Hours a design leaves out, `3,6`. */
  fun hours(name: String): Set<Int> =
    string(name).split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
}

/**
 * The colours an `rc/…` component's AMBIENT `<Variant>`s blend its colour properties to on
 * `watchface.ambient`, by property, as `wff/…` attributes' variants do. A variant of anything but a
 * colour is noted: an `rc/…` component's other properties are constants.
 */
internal fun ambientColors(
  node: WatchFaceNode,
  props: Props,
  context: TreeContext,
  feature: WatchFaceFeatures.Feature,
): Map<String, Long> {
  val variants = LiveNode.ownModifiers(node).filter { it.component == "wff/variant" }
  if (variants.isEmpty()) return emptyMap()
  // LiveNode notes the variants of another mode.
  val live = LiveNode(node, props, context)
  val colours =
    feature.properties
      .filter { it.type == WatchFaceFeatures.PropertyType.COLOR }
      .map { it.name }
      .toSet()
  val out = mutableMapOf<String, Long>()
  for (target in variants.mapNotNull { context.props(it)["target"]?.trim() }.distinct()) {
    val variant = live.variant(target) ?: continue
    if (target !in colours) {
      context.note(
        variant,
        "an ambient `$target` is not played on rc/ components, only their colours'",
      )
      continue
    }
    val value = context.props(variant)["value"]
    val colour = props.colorOf(value)
    if (colour == null) {
      context.note(variant, "the ambient `$target` `$value` is not a colour; not played")
      continue
    }
    out[target] = colour
  }
  return out
}

/**
 * [interactive] blended to [ambient] on `watchface.ambient`, as a [ConfigurationColors] token that
 * paint resolves; either may itself be a token (a configuration's colour).
 */
internal fun ambientColor(interactive: Long, ambient: Long): Long =
  // Tokens are process-wide and stable, so the pair names the blend.
  ConfigurationColors.token(
    "ambient:$interactive>$ambient",
    interactive,
    // A shade or an alpha of the blend is the blend of each side's.
    derive = { op ->
      ambientColor(
        ConfigurationColors.derived(interactive, op),
        ConfigurationColors.derived(ambient, op),
      )
    },
  ) {
    ambientMix(ConfigurationColors.remote(interactive), ConfigurationColors.remote(ambient))
  }

private typealias P = WatchFaceFeatures.Property

private typealias T = WatchFaceFeatures.PropertyType

private fun num(name: String, default: Float, notes: String) =
  P(name, T.NUMBER, default.toString().removeSuffix(".0"), notes)

private fun int(name: String, default: Int, notes: String) =
  P(name, T.INTEGER, default.toString(), notes)

private fun color(
  name: String,
  default: Long?,
  notes: String,
  optional: Boolean = default == null,
) =
  P(
    name,
    T.COLOR,
    default?.let { "#" + it.toString(16).uppercase().padStart(8, '0') } ?: "none",
    notes,
    argument = if (optional) WatchFaceFeatures.ArgumentKind.OPTIONAL_COLOR else T.COLOR.argument,
  )

/** Hours left out of a ring, `3` or `3,6`. */
private fun hours(name: String, notes: String) =
  P(name, T.STRING, "", notes, argument = WatchFaceFeatures.ArgumentKind.INT_SET)

/** A fraction from [WatchFaceData.source]: `day`, `battery`, a constant, or a named value. */
private fun source(name: String, default: String, notes: String) =
  P(
    name,
    T.STRING,
    default,
    notes,
    template = "WatchFaceData.source(%s)",
    imports = listOf("${WatchFaceFeatures.LIBRARY}.WatchFaceData"),
  )

/** As [source], but optional: blank means no value (`null`), not the day. */
private fun optionalSource(name: String, notes: String) =
  P(
    name,
    T.STRING,
    "",
    notes,
    template = "WatchFaceData.sourceOrNull(%s)",
    imports = listOf("${WatchFaceFeatures.LIBRARY}.WatchFaceData"),
  )

/** A ring's optional turning value and its sweep. */
private fun turning() =
  listOf(
    optionalSource(
      "rotation",
      "A value that turns the whole ring (blank for none): `minute`, `seconds`, `hour@+1`, " +
        "`complication.<slot>`, any source.",
    ),
    num(
      "rotationSweep",
      360f,
      "Degrees the ring turns per whole value; negative turns anticlockwise.",
    ),
  )

/** Passed as the composable's [parameter], not as a parameter of the property's own name. */
private fun P.passedAs(parameter: String) = copy(parameter = parameter)

private fun P.clamped(min: Int, max: Int) = copy(min = min, max = max)

private fun bool(name: String, default: Boolean, notes: String) =
  P(name, T.BOOLEAN, default.toString(), notes)

private fun text(name: String, default: String, notes: String) = P(name, T.STRING, default, notes)

private inline fun <reified E : Enum<E>> choice(name: String, default: E, notes: String) =
  P(
    name,
    T.STRING,
    default.name.lowercase().replace('_', '-'),
    notes,
    enumValues<E>().map { it.name.lowercase().replace('_', '-') },
    argument = WatchFaceFeatures.ArgumentKind.ENUM,
    template = "${E::class.simpleName}.%s",
    imports = listOf("${WatchFaceFeatures.LIBRARY}.${E::class.simpleName}"),
  )

private fun center(x: Float = 225f, y: Float = 225f) =
  listOf(num("centerX", x, "Centre x, face px."), num("centerY", y, "Centre y, face px."))

/** The notes of a text component's `family`. */
private const val FAMILY_NOTES =
  "Font family: empty for the player's default, or a typeface name, such as a font asset the " +
    "host loads (`res/font/<name>`)."

private const val COLOR_NOTES = "`#aarrggbb` or `[CONFIGURATION.<id>.<n>]`."

private fun feature(
  id: String,
  displayName: String,
  group: String,
  composable: String,
  description: String,
  seenOn: List<String>,
  vararg properties: P,
  draw: @Composable (FeatureArgs) -> Unit,
) =
  WatchFaceFeatures.Feature(
    "${WatchFaceComponents.REMOTE_PREFIX}$id",
    displayName,
    group,
    composable,
    description,
    seenOn,
    properties.toList(),
    draw,
  )

// The archetypes a feature was found on (see the survey).
private const val DRESS = "dress"
private const val DIVE = "dive"
private const val PILOT = "pilot"
private const val CHRONO = "chronograph"
private const val FIELD = "field"
private const val HAUTE = "haute horlogerie"
private const val TRAVEL = "travel"
private const val LCD = "digital LCD"
private const val MINIMAL = "minimal"
private const val SMART = "smartwatch"
private const val NOVELTY = "novelty digital"

private fun featureList(): List<WatchFaceFeatures.Feature> =
  listOf(
    // Dial finishes.
    feature(
      "sunburst-dial",
      "Sunburst dial",
      WatchFaceFeatures.DIAL,
      "RemoteSunburstDial",
      "Brushed rays whose sheen turns with the light.",
      listOf(DRESS, DIVE, HAUTE),
      *center().toTypedArray(),
      num("radius", 225f, "Dial radius."),
      color("color", 0xFF1F3A5F, COLOR_NOTES),
      color("highlight", 0xFF5D86B8, "The sheen's colour."),
      int("rays", 90, "Brushing rays.").clamped(0, 720),
    ) {
      RemoteSunburstDial(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.color("color"),
        it.color("highlight"),
        it.int("rays").coerceIn(0, 720),
      )
    },
    feature(
      "guilloche-dial",
      "Guilloché dial",
      WatchFaceFeatures.DIAL,
      "RemoteGuillocheDial",
      "Engine-turned engraving: concentric, wave or clous de Paris.",
      listOf(DRESS, HAUTE),
      choice("pattern", GuillochePattern.WAVE, "The engraving."),
      *center().toTypedArray(),
      num("radius", 225f, "Dial radius."),
      color("color", 0xFFE9E4D8, COLOR_NOTES),
      color("lineColor", 0x40000000, "The engraved lines."),
      int("density", 30, "Lines from centre to rim.").clamped(1, 200),
    ) {
      RemoteGuillocheDial(
        it.choice("pattern"),
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.color("color"),
        it.color("lineColor"),
        it.int("density").coerceIn(1, 200),
      )
    },
    feature(
      "dial-vignette",
      "Fumé dial",
      WatchFaceFeatures.DIAL,
      "RemoteDialVignette",
      "A smoked dial, light in the middle and dark at the rim.",
      listOf(DRESS, HAUTE, DIVE),
      *center().toTypedArray(),
      num("radius", 225f, "Dial radius."),
      color("centerColor", 0xFF2F5240, COLOR_NOTES),
      color("edgeColor", 0xFF08120D, COLOR_NOTES),
    ) {
      RemoteDialVignette(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.color("centerColor"),
        it.color("edgeColor"),
      )
    },
    feature(
      "sector-dial",
      "Sector dial",
      WatchFaceFeatures.DIAL,
      "RemoteSectorDial",
      "Two-tone zones for minutes, hours and centre, with a crosshair.",
      listOf(FIELD, DRESS),
      *center().toTypedArray(),
      num("radius", 218f, "Dial radius."),
      color("color", 0xFFE6E1D3, COLOR_NOTES),
      color("accent", 0xFFCBC3AE, "The hour ring."),
      color("lineColor", 0xFF6D6656, "Dividing lines."),
    ) {
      RemoteSectorDial(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.color("color"),
        it.color("accent"),
        it.color("lineColor"),
      )
    },
    feature(
      "crystal-glare",
      "Crystal glare",
      WatchFaceFeatures.DIAL,
      "RemoteCrystalGlare",
      "A domed crystal's reflection; hidden in ambient.",
      listOf(HAUTE, DRESS, DIVE),
      *center().toTypedArray(),
      num("radius", 225f, "Crystal radius."),
      num("intensity", 0.35f, "0–1."),
    ) {
      RemoteCrystalGlare(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("intensity"),
      )
    },
    // Markers.
    feature(
      "hour-indices",
      "Hour indices",
      WatchFaceFeatures.MARKERS,
      "RemoteHourIndices",
      "Twelve indices: painted, applied with a bevel, dots, triangles or diamonds.",
      listOf(DRESS, DIVE, PILOT, MINIMAL),
      choice("style", HourIndexStyle.APPLIED, "The index shape."),
      *center().toTypedArray(),
      num("radius", 196f, "Where the indices start, from the centre."),
      num("length", 38f, "Index length."),
      num("indexWidth", 11f, "Index width.").passedAs("width"),
      color("color", 0xFFD9D9D9, COLOR_NOTES),
      bool("doubleAtTwelve", true, "Double the twelve o'clock index."),
      hours("skip", "Hours left out, `3` or `3,6`."),
    ) {
      RemoteHourIndices(
        it.choice("style"),
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("length"),
        it.float("indexWidth"),
        it.color("color"),
        it.bool("doubleAtTwelve"),
        it.hours("skip"),
      )
    },
    feature(
      "numeral-ring",
      "Numerals",
      WatchFaceFeatures.MARKERS,
      "RemoteNumeralRing",
      "Arabic or Roman hour numerals, upright or along the rim.",
      listOf(DRESS, PILOT, FIELD),
      choice("numerals", NumeralStyle.ARABIC, "Arabic or Roman.").passedAs("style"),
      choice("set", NumeralSet.ALL, "Every hour or only 12, 3, 6 and 9."),
      *center().toTypedArray(),
      num("radius", 165f, "Radius of the numerals' centres."),
      num("fontSize", 34f, "Font size."),
      color("color", 0xFFF2F2F2, COLOR_NOTES),
      bool("radial", false, "Turn each numeral to the rim."),
      bool("fourAsIIII", true, "Write Roman four as IIII."),
      hours("skip", "Hours left out, `3` or `3,6`."),
      text("family", "", FAMILY_NOTES),
    ) {
      RemoteNumeralRing(
        it.choice("numerals"),
        it.choice("set"),
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("fontSize"),
        it.color("color"),
        it.bool("radial"),
        it.bool("fourAsIIII"),
        it.hours("skip"),
        family = it.string("family"),
      )
    },
    feature(
      "railroad-track",
      "Railroad track",
      WatchFaceFeatures.MARKERS,
      "RemoteRailroadTrack",
      "Two rails with sixty minute sleepers.",
      listOf(PILOT, FIELD, DRESS),
      *center().toTypedArray(),
      num("radius", 214f, "Outer rail radius."),
      num("trackWidth", 12f, "Distance between the rails.").passedAs("width"),
      color("color", 0xFFE0E0E0, COLOR_NOTES),
    ) {
      RemoteRailroadTrack(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("trackWidth"),
        it.color("color"),
      )
    },
    feature(
      "lume-plots",
      "Lume plots",
      WatchFaceFeatures.MARKERS,
      "RemoteLumePlots",
      "Luminous hour plots that glow in ambient.",
      listOf(DIVE, PILOT, FIELD),
      *center().toTypedArray(),
      num("radius", 200f, "Radius of the plots."),
      num("size", 9f, "Plot radius."),
      color("dayColor", 0xFFEDE6D0, "Interactive colour."),
      color("glowColor", 0xFF8CFFC1, "Ambient glow."),
    ) {
      RemoteLumePlots(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("size"),
        it.color("dayColor"),
        it.color("glowColor"),
      )
    },
    // Hands.
    feature(
      "styled-hands",
      "Styled hands",
      WatchFaceFeatures.HANDS,
      "RemoteStyledHands",
      "Hour and minute hands: dauphine, sword, baton, leaf, arrow or skeleton, with a shadow.",
      listOf(DRESS, DIVE, PILOT, FIELD, HAUTE),
      choice("style", HandStyle.DAUPHINE, "The hand shape."),
      *center().toTypedArray(),
      num("hourLength", 118f, "Hour hand length."),
      num("minuteLength", 178f, "Minute hand length."),
      num("handWidth", 16f, "Hand width.").passedAs("width"),
      color("color", 0xFFE6E6E6, COLOR_NOTES),
      color("lumeColor", 0xFFDCEFD4, "Lume inlay (arrow and skeleton)."),
      bool("shadow", true, "Cast a shadow on the dial."),
    ) {
      RemoteStyledHands(
        it.choice("style"),
        it.float("centerX"),
        it.float("centerY"),
        it.float("hourLength"),
        it.float("minuteLength"),
        it.float("handWidth"),
        it.color("color"),
        it.color("lumeColor"),
        it.bool("shadow"),
      )
    },
    feature(
      "styled-seconds-hand",
      "Seconds hand",
      WatchFaceFeatures.HANDS,
      "RemoteStyledSecondsHand",
      "Needle, lollipop, counterweight or arrow; sweeping or ticking; hidden in ambient.",
      listOf(DRESS, DIVE, MINIMAL, CHRONO),
      choice("style", SecondHandStyle.NEEDLE, "The hand shape."),
      *center().toTypedArray(),
      num("length", 196f, "Length from the pivot."),
      num("tail", 48f, "Tail behind the pivot."),
      num("handWidth", 3f, "Hand width.").passedAs("width"),
      color("color", 0xFFE53935, COLOR_NOTES),
      bool("sweep", true, "Sweep at frame rate instead of ticking."),
    ) {
      RemoteStyledSecondsHand(
        it.choice("style"),
        it.float("centerX"),
        it.float("centerY"),
        it.float("length"),
        it.float("tail"),
        it.float("handWidth"),
        it.color("color"),
        it.bool("sweep"),
      )
    },
    feature(
      "hand-cap",
      "Hand cap",
      WatchFaceFeatures.HANDS,
      "RemoteHandCap",
      "The polished boss over the pivot, with a jewel.",
      listOf(DRESS, HAUTE, CHRONO),
      *center().toTypedArray(),
      num("radius", 10f, "Cap radius."),
      color("color", 0xFFCFCFCF, COLOR_NOTES),
      color("jewel", 0xFF9E1B1B, "The jewel; `none` for none.", optional = true),
    ) {
      RemoteHandCap(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.color("color"),
        it.optionalColor("jewel"),
      )
    },
    // Complications.
    feature(
      "date-window",
      "Date window",
      WatchFaceFeatures.COMPLICATIONS,
      "RemoteDateWindow",
      "The date in a framed aperture, with the weekday and a cyclops lens if asked.",
      listOf(DRESS, DIVE, FIELD, PILOT),
      num("x", 330f, "Left edge."),
      num("y", 205f, "Top edge."),
      num("width", 52f, "Width of the date (doubled with the day)."),
      num("height", 40f, "Height."),
      bool("showDay", false, "Show the weekday too."),
      bool("magnified", false, "Under a cyclops lens."),
      num("fontSize", 26f, "Font size."),
      color("textColor", 0xFF111111, COLOR_NOTES),
      color("windowColor", 0xFFF4F1E8, COLOR_NOTES),
      color("frameColor", 0xFFB8B8B8, COLOR_NOTES),
    ) {
      RemoteDateWindow(
        it.float("x"),
        it.float("y"),
        it.float("width"),
        it.float("height"),
        it.bool("showDay"),
        it.bool("magnified"),
        it.float("fontSize"),
        it.color("textColor"),
        it.color("windowColor"),
        it.color("frameColor"),
      )
    },
    feature(
      "pointer-date",
      "Pointer date",
      WatchFaceFeatures.COMPLICATIONS,
      "RemotePointerDate",
      "Days 1–31 round the dial and a crescent-tipped hand.",
      listOf(FIELD, HAUTE),
      *center().toTypedArray(),
      num("radius", 190f, "Radius of the day numerals."),
      num("fontSize", 12f, "Font size."),
      color("color", 0xFFBDBDBD, COLOR_NOTES),
      color("handColor", 0xFFD32F2F, COLOR_NOTES),
    ) {
      RemotePointerDate(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("fontSize"),
        it.color("color"),
        it.color("handColor"),
      )
    },
    feature(
      "moon-phase",
      "Moon phase",
      WatchFaceFeatures.COMPLICATIONS,
      "RemoteMoonPhase",
      "The moon's phase, computed from the date, in a starry aperture.",
      listOf(HAUTE, DRESS),
      *center(y = 310f).toTypedArray(),
      num("radius", 30f, "Moon radius."),
      color("skyColor", 0xFF0C1A3A, COLOR_NOTES),
      color("moonColor", 0xFFF2E3AE, COLOR_NOTES),
      color("shadowColor", 0xFF1D2B4C, "The unlit moon."),
      color("frameColor", 0xFFB8B8B8, COLOR_NOTES),
    ) {
      RemoteMoonPhase(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.color("skyColor"),
        it.color("moonColor"),
        it.color("shadowColor"),
        it.color("frameColor"),
      )
    },
    feature(
      "power-reserve",
      "Power reserve",
      WatchFaceFeatures.COMPLICATIONS,
      "RemotePowerReserve",
      "A fan gauge with a hand at the battery level (or any fraction).",
      listOf(HAUTE, PILOT),
      *center(x = 150f).toTypedArray(),
      num("radius", 46f, "Gauge radius."),
      source(
        "level",
        "battery",
        "What the hand shows, 0–1: `battery`, `steps`, a constant, or a value the host sets.",
      ),
      num("startAngle", -60f, "Where the fan starts, degrees from twelve."),
      num("sweepAngle", 120f, "The fan's sweep."),
      color("color", 0xFFD0D0D0, COLOR_NOTES),
      color("lowColor", 0xFFE53935, "The low end."),
      color("handColor", 0xFFFFFFFF, COLOR_NOTES),
      text("label", "RESERVE", "Caption."),
    ) {
      RemotePowerReserve(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        WatchFaceData.source(it.string("level")),
        it.float("startAngle"),
        it.float("sweepAngle"),
        it.color("color"),
        it.color("lowColor"),
        it.color("handColor"),
        it.string("label"),
      )
    },
    feature(
      "retrograde-day",
      "Retrograde day",
      WatchFaceFeatures.COMPLICATIONS,
      "RemoteRetrogradeDay",
      "The weekday on a fan whose hand flies back each week.",
      listOf(HAUTE),
      *center(y = 150f).toTypedArray(),
      num("radius", 62f, "Fan radius."),
      num("startAngle", -60f, "Sunday's angle."),
      num("sweepAngle", 120f, "Sunday to Saturday."),
      color("color", 0xFFD0D0D0, COLOR_NOTES),
      color("handColor", 0xFF4FC3F7, COLOR_NOTES),
    ) {
      RemoteRetrogradeDay(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("startAngle"),
        it.float("sweepAngle"),
        it.color("color"),
        it.color("handColor"),
      )
    },
    feature(
      "subdial",
      "Sub-dial",
      WatchFaceFeatures.COMPLICATIONS,
      "RemoteSubdial",
      "A recessed register: small seconds, minutes, hours or 24 hours.",
      listOf(CHRONO, DRESS, HAUTE),
      choice("kind", SubdialKind.SMALL_SECONDS, "What it counts."),
      *center(y = 310f).toTypedArray(),
      num("radius", 52f, "Radius."),
      color("color", 0xFF1B1B1B, COLOR_NOTES),
      color("scaleColor", 0xFFD6D6D6, COLOR_NOTES),
      color("handColor", 0xFFFFFFFF, COLOR_NOTES),
      bool("snailed", true, "Engrave concentric rings."),
    ) {
      RemoteSubdial(
        it.choice("kind"),
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.color("color"),
        it.color("scaleColor"),
        it.color("handColor"),
        it.bool("snailed"),
      )
    },
    feature(
      "tachymeter",
      "Tachymeter",
      WatchFaceFeatures.COMPLICATIONS,
      "RemoteTachymeterScale",
      "Speed over a measured kilometre round the rim.",
      listOf(CHRONO),
      *center().toTypedArray(),
      num("radius", 222f, "Outer radius."),
      num("scaleWidth", 28f, "Band width.").passedAs("width"),
      color("color", 0xFFEDEDED, COLOR_NOTES),
      color("ringColor", 0xFF161616, "The band; `none` for none.", optional = true),
    ) {
      RemoteTachymeterScale(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("scaleWidth"),
        it.color("color"),
        it.optionalColor("ringColor"),
      )
    },
    feature(
      "dive-bezel",
      "Dive bezel",
      WatchFaceFeatures.COMPLICATIONS,
      "RemoteDiveBezel",
      "Sixty-minute bezel with a lumed zero, the first quarter graduated.",
      listOf(DIVE),
      *center().toTypedArray(),
      num("radius", 225f, "Outer radius."),
      num("bezelWidth", 34f, "Band width.").passedAs("width"),
      color("bezelColor", 0xFF14202B, COLOR_NOTES),
      color("markColor", 0xFFF2F2F2, COLOR_NOTES),
      color("lumeColor", 0xFFA6F0C6, COLOR_NOTES),
      num("rotation", 0f, "Degrees the bezel is turned."),
    ) {
      RemoteDiveBezel(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("bezelWidth"),
        it.color("bezelColor"),
        it.color("markColor"),
        it.color("lumeColor"),
        it.float("rotation"),
      )
    },
    feature(
      "gmt-bezel",
      "GMT bezel",
      WatchFaceFeatures.COMPLICATIONS,
      "RemoteGmtBezel",
      "Two-tone 24-hour bezel and a hand for a second time zone.",
      listOf(TRAVEL, PILOT, DIVE),
      *center().toTypedArray(),
      num("radius", 225f, "Outer radius."),
      num("bezelWidth", 34f, "Band width.").passedAs("width"),
      color("dayColor", 0xFF56789E, COLOR_NOTES),
      color("nightColor", 0xFF1B2433, COLOR_NOTES),
      color("markColor", 0xFFF2F2F2, COLOR_NOTES),
      num("offsetHours", 0f, "The hand's zone, hours from local."),
      bool("showHand", true, "Draw the GMT hand."),
      color("handColor", 0xFFFFB300, COLOR_NOTES),
    ) {
      RemoteGmtBezel(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("bezelWidth"),
        it.color("dayColor"),
        it.color("nightColor"),
        it.color("markColor"),
        it.float("offsetHours"),
        it.bool("showHand"),
        it.color("handColor"),
      )
    },
    feature(
      "world-time-ring",
      "World time",
      WatchFaceFeatures.COMPLICATIONS,
      "RemoteWorldTimeRing",
      "24 cities round the rim over a 24-hour ring that turns with UTC.",
      listOf(TRAVEL, HAUTE),
      *center().toTypedArray(),
      num("radius", 225f, "Outer radius."),
      num("cityWidth", 26f, "City band width."),
      num("hourWidth", 24f, "Hour ring width."),
      color("cityColor", 0xFFE8E8E8, COLOR_NOTES),
      color("dayColor", 0xFFE9DFC4, COLOR_NOTES),
      color("nightColor", 0xFF22324A, COLOR_NOTES),
      color("hourColor", 0xFF5A5A5A, "Hours on the day half."),
    ) {
      RemoteWorldTimeRing(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("cityWidth"),
        it.float("hourWidth"),
        DefaultWorldTimeCities,
        it.color("cityColor"),
        it.color("dayColor"),
        it.color("nightColor"),
        it.color("hourColor"),
      )
    },
    feature(
      "jumping-hour",
      "Jumping hour",
      WatchFaceFeatures.COMPLICATIONS,
      "RemoteJumpingHour",
      "The hour in a window, the minutes on a track.",
      listOf(HAUTE, MINIMAL),
      num("x", 180f, "Window left."),
      num("y", 90f, "Window top."),
      num("width", 90f, "Window width."),
      num("height", 66f, "Window height."),
      num("fontSize", 50f, "Hour font size."),
      color("textColor", 0xFFF5F5F5, COLOR_NOTES),
      color("windowColor", 0xFF101010, COLOR_NOTES),
      color("frameColor", 0xFFB8B8B8, COLOR_NOTES),
      *center().toTypedArray(),
      num("minuteRadius", 200f, "Minute track radius."),
      color("minuteColor", 0xFFD0D0D0, COLOR_NOTES),
      color("pointerColor", 0xFFFF7043, COLOR_NOTES),
    ) {
      RemoteJumpingHour(
        it.float("x"),
        it.float("y"),
        it.float("width"),
        it.float("height"),
        it.float("fontSize"),
        it.color("textColor"),
        it.color("windowColor"),
        it.color("frameColor"),
        it.float("centerX"),
        it.float("centerY"),
        it.float("minuteRadius"),
        it.color("minuteColor"),
        it.color("pointerColor"),
      )
    },
    // Movements.
    feature(
      "balance-wheel",
      "Open heart",
      WatchFaceFeatures.MOVEMENTS,
      "RemoteBalanceWheel",
      "A balance wheel swinging at the movement's beat, seen through the dial.",
      listOf(HAUTE, DRESS),
      *center(x = 150f, y = 290f).toTypedArray(),
      num("radius", 40f, "Wheel radius."),
      num("frequencyHz", 4f, "Oscillations a second (4 = 28,800 vph)."),
      num("amplitude", 200f, "Degrees either way."),
      color("apertureColor", 0xFF0E0E0E, COLOR_NOTES),
      color("wheelColor", 0xFFD4A84A, COLOR_NOTES),
      color("steelColor", 0xFFB0BEC5, COLOR_NOTES),
      color("frameColor", 0xFFB8B8B8, COLOR_NOTES),
    ) {
      RemoteBalanceWheel(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("frequencyHz"),
        it.float("amplitude"),
        it.color("apertureColor"),
        it.color("wheelColor"),
        it.color("steelColor"),
        it.color("frameColor"),
      )
    },
    feature(
      "tourbillon",
      "Tourbillon",
      WatchFaceFeatures.MOVEMENTS,
      "RemoteTourbillon",
      "A cage turning once a minute with its balance swinging inside.",
      listOf(HAUTE),
      *center(y = 320f).toTypedArray(),
      num("radius", 52f, "Cage radius."),
      color("apertureColor", 0xFF0E0E0E, COLOR_NOTES),
      color("cageColor", 0xFFC9CFD4, COLOR_NOTES),
      color("wheelColor", 0xFFD4A84A, COLOR_NOTES),
      color("frameColor", 0xFFB8B8B8, COLOR_NOTES),
    ) {
      RemoteTourbillon(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.color("apertureColor"),
        it.color("cageColor"),
        it.color("wheelColor"),
        it.color("frameColor"),
      )
    },
    // Digital displays.
    feature(
      "segment-time",
      "Seven-segment time",
      WatchFaceFeatures.DIGITAL,
      "RemoteSegmentTime",
      "LCD digits with ghosted unlit segments and a blinking colon.",
      listOf(LCD, NOVELTY),
      num("x", 75f, "Left edge."),
      num("y", 165f, "Top edge."),
      num("height", 120f, "Display height; with seconds the digits shrink to keep the width."),
      color("onColor", 0xFF121A12, "Lit segments."),
      color("ghostColor", 0x1C121A12, "Unlit segments."),
      color("panelColor", 0xFF9BAE8A, "The LCD panel; `none` for none.", optional = true),
      P("hourFormat", T.STRING, "24", "`24` or `12`.", listOf("24", "12")),
      bool("showSeconds", false, "Small seconds after the minutes."),
      bool("blinkColon", true, "Flash the colon each second."),
    ) {
      RemoteSegmentTime(
        it.float("x"),
        it.float("y"),
        it.float("height"),
        it.color("onColor"),
        it.color("ghostColor"),
        it.optionalColor("panelColor"),
        it.string("hourFormat"),
        it.bool("showSeconds"),
        it.bool("blinkColon"),
      )
    },
    feature(
      "binary-clock",
      "Binary clock",
      WatchFaceFeatures.DIGITAL,
      "RemoteBinaryClock",
      "Binary-coded decimal columns for each digit.",
      listOf(NOVELTY),
      num("x", 105f, "Left edge."),
      num("y", 125f, "Top edge."),
      num("cell", 26f, "Dot diameter."),
      num("gap", 14f, "Gap between dots."),
      color("onColor", 0xFF40C4FF, COLOR_NOTES),
      color("offColor", 0xFF1E2A33, COLOR_NOTES),
      bool("showSeconds", true, "Seconds columns (hidden in ambient)."),
    ) {
      RemoteBinaryClock(
        it.float("x"),
        it.float("y"),
        it.float("cell"),
        it.float("gap"),
        it.color("onColor"),
        it.color("offColor"),
        it.bool("showSeconds"),
      )
    },
    feature(
      "word-clock",
      "Word clock",
      WatchFaceFeatures.DIGITAL,
      "RemoteWordClock",
      "The time to five minutes in lit words on a letter grid.",
      listOf(NOVELTY, MINIMAL),
      num("x", 45f, "Left edge."),
      num("y", 90f, "Top edge."),
      num("cell", 30f, "Letter cell."),
      num("fontSize", 20f, "Font size."),
      color("onColor", 0xFFFFFFFF, COLOR_NOTES),
      color("offColor", 0x33FFFFFF, COLOR_NOTES),
    ) {
      RemoteWordClock(
        it.float("x"),
        it.float("y"),
        it.float("cell"),
        it.float("fontSize"),
        it.color("onColor"),
        it.color("offColor"),
      )
    },
    // Data dials.
    feature(
      "activity-rings",
      "Activity rings",
      WatchFaceFeatures.DATA,
      "RemoteActivityRings",
      "Calories, active minutes and steps against their goals.",
      listOf(SMART),
      *center().toTypedArray(),
      num("radius", 80f, "Outer ring radius."),
      num("strokeWidth", 16f, "Ring width."),
      num("gap", 4f, "Between rings."),
    ) {
      RemoteActivityRings(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("strokeWidth"),
        it.float("gap"),
      )
    },
    feature(
      "daylight-dial",
      "Daylight",
      WatchFaceFeatures.DATA,
      "RemoteDaylightDial",
      "A 24-hour disc of the day's light from sunrise to sunset, and the sun now.",
      listOf(SMART, TRAVEL),
      *center(y = 300f).toTypedArray(),
      num("radius", 56f, "Radius."),
      color("dayColor", 0xFF5EA8E0, COLOR_NOTES),
      color("nightColor", 0xFF16204A, COLOR_NOTES),
      color("sunColor", 0xFFFFD54F, COLOR_NOTES),
      color("markColor", 0xFFE0E0E0, COLOR_NOTES),
    ) {
      RemoteDaylightDial(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        WatchFaceData.sunrise(),
        WatchFaceData.sunset(),
        it.color("dayColor"),
        it.color("nightColor"),
        it.color("sunColor"),
        it.color("markColor"),
      )
    },
  )

private const val PROGRESS_NOTES =
  "What fills the ring, 0..1: `day`, `minute`, `battery`, `steps`, a constant, or the name of a " +
    "value the host sets."

private fun basicList(): List<WatchFaceFeatures.Feature> =
  listOf(
    feature(
      "progress-ring",
      "Progress ring",
      WatchFaceFeatures.REMOTE,
      "RemoteProgressRing",
      "A ring filled by any expression, with a round moving cap.",
      listOf(SMART, MINIMAL),
      source("progress", "day", PROGRESS_NOTES),
      *center().toTypedArray(),
      num("radius", 200f, "Radius in px."),
      num("strokeWidth", 12f, "Ring width in px."),
      color("color", 0xFF4FC3F7, COLOR_NOTES),
      color("trackColor", null, "The unfilled track; `none` for none."),
      num("startAngle", 0f, "Where the fill starts, degrees from twelve o'clock."),
    ) {
      RemoteProgressRing(
        WatchFaceData.source(it.string("progress")),
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("strokeWidth"),
        it.color("color"),
        it.optionalColor("trackColor"),
        it.float("startAngle"),
      )
    },
    feature(
      "day-progress-ring",
      "Day progress",
      WatchFaceFeatures.REMOTE,
      "RemoteDayProgressRing",
      "A ring of how much of the day has passed.",
      listOf(SMART, MINIMAL),
      *center().toTypedArray(),
      num("radius", 200f, "Radius in px."),
      num("strokeWidth", 8f, "Ring width in px."),
      color("color", 0xFFFFA726, COLOR_NOTES),
      color("trackColor", null, "The unfilled track; `none` for none."),
    ) {
      RemoteDayProgressRing(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("strokeWidth"),
        it.color("color"),
        it.optionalColor("trackColor"),
      )
    },
    feature(
      "seconds-trail",
      "Seconds trail",
      WatchFaceFeatures.REMOTE,
      "RemoteSecondsTrail",
      "An arc that sweeps through the minute at frame rate; hidden in ambient.",
      listOf(SMART, MINIMAL),
      *center().toTypedArray(),
      num("radius", 214f, "Radius in px."),
      num("strokeWidth", 6f, "Arc width in px."),
      color("color", 0xFFFF5252, COLOR_NOTES),
    ) {
      RemoteSecondsTrail(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("strokeWidth"),
        it.color("color"),
      )
    },
    feature(
      "tick-ring",
      "Tick ring",
      WatchFaceFeatures.REMOTE,
      "RemoteTickRing",
      "Any number of ticks from one loop, with major ticks.",
      listOf(MINIMAL, SMART, DIVE),
      int("count", 60, "Number of ticks, at least one.").clamped(1, 720),
      *center().toTypedArray(),
      num("radius", 215f, "Outer radius in px."),
      num("length", 10f, "Minor tick length in px."),
      num("tickWidth", 3f, "Minor tick width in px.").passedAs("width"),
      color("color", 0x99FFFFFF, COLOR_NOTES),
      int("majorEvery", 5, "Every n-th tick is major; 0 for none.").clamped(0, 720),
      num("majorLength", 24f, "Major tick length in px."),
      num("majorWidth", 6f, "Major tick width in px."),
      color("majorColor", 0xFFFFFFFF, COLOR_NOTES),
    ) {
      RemoteTickRing(
        it.int("count").coerceIn(1, 720),
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("length"),
        it.float("tickWidth"),
        it.color("color"),
        it.int("majorEvery").coerceIn(0, 720),
        it.float("majorLength"),
        it.float("majorWidth"),
        it.color("majorColor"),
      )
    },
    feature(
      "curved-text",
      "Curved text",
      WatchFaceFeatures.REMOTE,
      "RemoteCurvedText",
      "Text bent round a circle.",
      listOf(SMART, NOVELTY),
      text("text", "", "The text."),
      *center().toTypedArray(),
      num("radius", 190f, "Radius in px."),
      num("angle", 0f, "Where the text is centred, degrees from twelve o'clock."),
      num("fontSize", 24f, "Font size in px."),
      color("color", 0xFFFFFFFF, COLOR_NOTES),
      P(
        "placement",
        T.STRING,
        "inside",
        "Read from inside or outside the ring.",
        listOf("inside", "outside"),
        parameter = "outside",
        argument = WatchFaceFeatures.ArgumentKind.BOOLEAN,
        trueWhen = "outside",
      ),
      text(
        "source",
        "",
        "Shows a live string instead of `text`: `complication.<slot>.text` or `.title`, or " +
          "any `rc/value-text` value (`words`, `steps`, `hour24@+5:30`, a value the host " +
          "sets). Empty draws `text`.",
      ),
      text("family", "", FAMILY_NOTES),
    ) {
      RemoteCurvedText(
        it.string("text"),
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("angle"),
        it.float("fontSize"),
        it.color("color"),
        it.string("placement") == "outside",
        source = it.string("source"),
        family = it.string("family"),
      )
    },
    feature(
      "world-clock",
      "World clock",
      WatchFaceFeatures.REMOTE,
      "RemoteWorldClock",
      "The time in another zone.",
      listOf(TRAVEL, SMART),
      text("label", "UTC", "Shown before the time."),
      num("offsetHours", 0f, "Hours from the device's zone."),
      num("x", 0f, "Left edge in px."),
      num("y", 0f, "Top edge in px."),
      num("width", 200f, "Width in px."),
      num("height", 40f, "Height in px."),
      num("fontSize", 28f, "Font size in px."),
      color("color", 0xFFFFFFFF, COLOR_NOTES),
    ) {
      RemoteWorldClock(
        it.string("label"),
        it.float("offsetHours"),
        it.float("x"),
        it.float("y"),
        it.float("width"),
        it.float("height"),
        it.float("fontSize"),
        it.color("color"),
      )
    },
  )

private const val VALUE_NOTES =
  "What drives it, 0..1: `hour`, `minuteOfHour`, `minute`, `day`, `week`, `month`, `battery`, " +
    "`steps`, `activeMinutes`, `calories`, `complication.<slot>` (a ranged value), " +
    "`complication.<slot>.goal`, a clock name in another zone (`hour@+5:30`), " +
    "`stopwatch.seconds` / `.minutes` / `.hours`, a constant, or a value the host sets."

private const val SLOT_NOTES = "The complication slot id whose data it reads."

private fun arcSpan(sweep: Float = 360f) =
  listOf(
    num("startAngle", 0f, "Where it starts, degrees clockwise from twelve o'clock."),
    num("sweepAngle", sweep, "How far it runs, degrees; negative runs anticlockwise."),
  )

private fun primitiveList(): List<WatchFaceFeatures.Feature> =
  listOf(
    feature(
      "arc",
      "Arc gauge",
      WatchFaceFeatures.PRIMITIVES,
      "RemoteArc",
      "An arc filled by any value over any span, optionally in segments: rings, gauges, " +
        "ranged and goal complications.",
      listOf(SMART, MINIMAL, CHRONO),
      source("value", "steps", VALUE_NOTES),
      *center().toTypedArray(),
      num("radius", 200f, "Radius in px."),
      num("strokeWidth", 12f, "Width in px."),
      *arcSpan().toTypedArray(),
      color("color", 0xFF4FC3F7, COLOR_NOTES),
      color("trackColor", 0x33FFFFFF, "The unfilled track; `none` for none.", optional = true),
      bool("roundCap", true, "Round ends; square when false."),
      int("segments", 1, "Pieces the arc is split into, filling in turn.").clamped(1, 360),
      num("gap", 4f, "Degrees between segments."),
    ) {
      RemoteArc(
        WatchFaceData.source(it.string("value")),
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("strokeWidth"),
        it.float("startAngle"),
        it.float("sweepAngle"),
        it.color("color"),
        it.optionalColor("trackColor"),
        it.bool("roundCap"),
        it.int("segments").coerceIn(1, 360),
        it.float("gap"),
      )
    },
    feature(
      "weighted-arc",
      "Weighted arc",
      WatchFaceFeatures.PRIMITIVES,
      "RemoteWeightedArc",
      "A complication slot's weighted elements as one arc split by weight, in the provider's " +
        "colours.",
      listOf(SMART),
      int("slot", 0, SLOT_NOTES).clamped(0, 999),
      *center().toTypedArray(),
      num("radius", 200f, "Radius in px."),
      num("strokeWidth", 12f, "Width in px."),
      *arcSpan().toTypedArray(),
      num("gap", 3f, "Degrees between elements."),
      color("trackColor", 0x22FFFFFF, "The track behind; `none` for none.", optional = true),
    ) {
      RemoteWeightedArc(
        it.int("slot").coerceIn(0, 999),
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("strokeWidth"),
        it.float("startAngle"),
        it.float("sweepAngle"),
        it.float("gap"),
        it.optionalColor("trackColor"),
      )
    },
    feature(
      "scale",
      "Scale",
      WatchFaceFeatures.PRIMITIVES,
      "RemoteScale",
      "Marks at equal divisions of any arc, with majors: minute tracks, indices, bezel and " +
        "gauge scales.",
      listOf(DRESS, DIVE, PILOT, CHRONO, FIELD),
      int("divisions", 60, "Equal divisions of the span.").clamped(1, 720),
      *center().toTypedArray(),
      num("radius", 215f, "Outer radius of the marks, px."),
      *arcSpan().toTypedArray(),
      choice("mark", ScaleMark.LINE, "The mark at each division."),
      num("length", 10f, "Minor mark length, px."),
      num("width", 3f, "Minor mark width, px."),
      color("color", 0x99FFFFFF, COLOR_NOTES),
      int("majorEvery", 5, "Every n-th mark is major; 0 for none.").clamped(0, 720),
      num("majorLength", 22f, "Major mark length, px."),
      num("majorWidth", 6f, "Major mark width, px."),
      color("majorColor", 0xFFFFFFFF, COLOR_NOTES),
      hours("skip", "Mark numbers left out, `0,15`."),
      *turning().toTypedArray(),
    ) {
      RemoteScale(
        it.int("divisions").coerceIn(1, 720),
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("startAngle"),
        it.float("sweepAngle"),
        it.choice<ScaleMark>("mark"),
        it.float("length"),
        it.float("width"),
        it.color("color"),
        it.int("majorEvery").coerceIn(0, 720),
        it.float("majorLength"),
        it.float("majorWidth"),
        it.color("majorColor"),
        it.hours("skip"),
        WatchFaceData.sourceOrNull(it.string("rotation")),
        it.float("rotationSweep"),
      )
    },
    feature(
      "scale-labels",
      "Scale labels",
      WatchFaceFeatures.PRIMITIVES,
      "RemoteScaleLabels",
      "Labels spread over any arc, upright or turned: numerals, bezel digits, gauge figures, " +
        "cities.",
      listOf(DRESS, DIVE, PILOT, TRAVEL),
      text("labels", "12,1,2,3,4,5,6,7,8,9,10,11", "Comma-separated; an empty entry is a gap."),
      *center().toTypedArray(),
      num("radius", 180f, "Radius of the labels' centres, px."),
      *arcSpan().toTypedArray(),
      num("fontSize", 28f, "Text size, px."),
      color("color", 0xFFFFFFFF, COLOR_NOTES),
      choice(
        "orientation",
        LabelOrientation.UPRIGHT,
        "Level (kept level as the ring turns), or turned with the angle.",
      ),
      *turning().toTypedArray(),
      text("family", "", FAMILY_NOTES),
    ) {
      RemoteScaleLabels(
        it.string("labels"),
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("startAngle"),
        it.float("sweepAngle"),
        it.float("fontSize"),
        it.color("color"),
        it.choice<LabelOrientation>("orientation"),
        WatchFaceData.sourceOrNull(it.string("rotation")),
        it.float("rotationSweep"),
        family = it.string("family"),
      )
    },
    feature(
      "pointer",
      "Pointer",
      WatchFaceFeatures.PRIMITIVES,
      "RemotePointer",
      "A hand turned by any value over any span: time hands, retrograde, power reserve, GMT, " +
        "subdial and complication pointers.",
      listOf(DRESS, DIVE, CHRONO, TRAVEL),
      source("value", "hour", VALUE_NOTES),
      choice("style", HandStyle.BATON, "The hand's shape."),
      *center().toTypedArray(),
      num("length", 170f, "Pivot to tip, px."),
      num("tail", 0f, "Back past the pivot, px."),
      num("width", 10f, "Width, px."),
      color("color", 0xFFE6E6E6, COLOR_NOTES),
      *arcSpan().toTypedArray(),
    ) {
      RemotePointer(
        WatchFaceData.source(it.string("value")),
        it.choice<HandStyle>("style"),
        it.float("centerX"),
        it.float("centerY"),
        it.float("length"),
        it.float("tail"),
        it.float("width"),
        it.color("color"),
        it.float("startAngle"),
        it.float("sweepAngle"),
      )
    },
    feature(
      "sector",
      "Sector",
      WatchFaceFeatures.PRIMITIVES,
      "RemoteSector",
      "A band or pie slice over any arc: bezel halves, day/night, a gauge's red zone.",
      listOf(TRAVEL, DIVE, PILOT),
      *center().toTypedArray(),
      num("innerRadius", 190f, "Inner radius, px; 0 for a pie slice."),
      num("outerRadius", 222f, "Outer radius, px."),
      *arcSpan(180f).toTypedArray(),
      color("color", 0xFF1E3A5F, COLOR_NOTES),
    ) {
      RemoteSector(
        it.float("centerX"),
        it.float("centerY"),
        it.float("innerRadius"),
        it.float("outerRadius"),
        it.float("startAngle"),
        it.float("sweepAngle"),
        it.color("color"),
      )
    },
    feature(
      "value-text",
      "Value text",
      WatchFaceFeatures.PRIMITIVES,
      "RemoteValueText",
      "A number or a complication's text in a box, with a prefix and suffix.",
      listOf(SMART, LCD),
      text(
        "value",
        "steps",
        "`hour24`, `hour12`, `minute`, `second`, `dayOfMonth`, `dayOfWeek`, `battery`, `steps`, " +
          "`activeMinutes`, `calories`, `complication.<slot>` (its value), " +
          "`complication.<slot>.text` or `.title`, `words` / `words.exact` (the time in " +
          "words), `stopwatch.elapsed` and the other stopwatch values, a clock name in " +
          "another zone (`hour24@+5:30`, `words@-8`), a constant, or a value the host sets.",
      ),
      num("x", 145f, "Box left, px."),
      num("y", 290f, "Box top, px."),
      num("width", 160f, "Box width, px."),
      num("height", 40f, "Box height, px."),
      num("fontSize", 28f, "Text size, px."),
      color("color", 0xFFFFFFFF, COLOR_NOTES),
      choice("align", WatchFaceTextAlign.CENTER, "Where the text sits in its box."),
      text("prefix", "", "Text before the value."),
      text("suffix", "", "Text after the value."),
      int("decimals", 0, "Decimal places.").clamped(0, 4),
      text("family", "", FAMILY_NOTES),
    ) {
      RemoteValueText(
        it.string("value"),
        it.float("x"),
        it.float("y"),
        it.float("width"),
        it.float("height"),
        it.float("fontSize"),
        it.color("color"),
        it.choice<WatchFaceTextAlign>("align"),
        it.string("prefix"),
        it.string("suffix"),
        it.int("decimals").coerceIn(0, 4),
        family = it.string("family"),
      )
    },
    feature(
      "slot-image",
      "Slot image",
      WatchFaceFeatures.PRIMITIVES,
      "RemoteSlotImage",
      "A complication slot's icon, small image or photo, fitted to a box.",
      listOf(SMART),
      int("slot", 0, SLOT_NOTES).clamped(0, 999),
      choice("kind", SlotImageKind.MONOCHROMATIC, "Which of the slot's images."),
      num("x", 205f, "Box left, px."),
      num("y", 120f, "Box top, px."),
      num("width", 40f, "Box width, px."),
      num("height", 40f, "Box height, px."),
    ) {
      RemoteSlotImage(
        it.int("slot").coerceIn(0, 999),
        it.choice<SlotImageKind>("kind"),
        it.float("x"),
        it.float("y"),
        it.float("width"),
        it.float("height"),
      )
    },
    feature(
      "polygon",
      "Polygon",
      WatchFaceFeatures.PRIMITIVES,
      "RemotePolygon",
      "A rounded regular polygon or star: hexagons, squircles, stars, scalloped cookie shapes.",
      listOf(SMART, MINIMAL),
      *center().toTypedArray(),
      num("radius", 120f, "Corner radius from the centre, px."),
      int("sides", 6, "Corners (points, for a star).").clamped(3, 128),
      num("innerRadius", 1f, "A star's valleys as a fraction of the radius; 1 for a polygon."),
      num("rounding", 0f, "Corner rounding, 0 sharp to 1 (curves meeting mid-edge)."),
      num("rotation", 0f, "Degrees turned; 0 puts a corner at twelve o'clock."),
      color("color", 0xFF3F51B5, "The fill; `none` for an outline only.", optional = true),
      color("strokeColor", null, "The outline; `none` for none."),
      num("strokeWidth", 4f, "Outline width, px."),
    ) {
      RemotePolygon(
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.int("sides").coerceIn(3, 128),
        it.float("innerRadius"),
        it.float("rounding"),
        it.float("rotation"),
        it.optionalColor("color"),
        it.optionalColor("strokeColor"),
        it.float("strokeWidth"),
      )
    },
    feature(
      "repeat",
      "Repeat",
      WatchFaceFeatures.PRIMITIVES,
      "RemoteRepeat",
      "One small shape repeated round a ring or over a grid, optionally turned by a value: " +
        "radial bursts, dotted tracks, meshes and weaves.",
      listOf(SMART, MINIMAL, NOVELTY),
      choice("shape", RepeatShape.CAPSULE, "The shape each copy is."),
      choice("layout", RepeatLayout.RING, "Round a ring, or over a grid."),
      int("count", 24, "Copies round the ring.").clamped(1, 720),
      *center().toTypedArray(),
      num("radius", 180f, "The ring's radius, px."),
      num("startAngle", 0f, "The first copy's angle on the ring."),
      num("angleStep", 0f, "Degrees between copies on the ring; 0 spreads them evenly."),
      int("columns", 8, "Grid columns.").clamped(1, 720),
      int("rows", 8, "Grid rows.").clamped(1, 720),
      num("x", 85f, "The first grid copy's centre x, px."),
      num("y", 85f, "The first grid copy's centre y, px."),
      num("spacingX", 40f, "Grid column spacing, px."),
      num("spacingY", 40f, "Grid row spacing, px."),
      num("shapeWidth", 8f, "Each copy's width (a dot's diameter), px."),
      num("shapeLength", 28f, "Each copy's length, px."),
      num("tilt", 0f, "Degrees each copy is turned (on a ring, from pointing at the centre)."),
      num("tiltStep", 0f, "Degrees more for each copy after the first."),
      bool("alternate", false, "Turn every other copy (a checkerboard on a grid) 90° more."),
      color("color", 0xFF90A4AE, COLOR_NOTES),
      *turning().toTypedArray(),
    ) {
      RemoteRepeat(
        it.choice<RepeatShape>("shape"),
        it.choice<RepeatLayout>("layout"),
        it.int("count").coerceIn(1, 720),
        it.float("centerX"),
        it.float("centerY"),
        it.float("radius"),
        it.float("startAngle"),
        it.float("angleStep"),
        it.int("columns").coerceIn(1, 720),
        it.int("rows").coerceIn(1, 720),
        it.float("x"),
        it.float("y"),
        it.float("spacingX"),
        it.float("spacingY"),
        it.float("shapeWidth"),
        it.float("shapeLength"),
        it.float("tilt"),
        it.float("tiltStep"),
        it.bool("alternate"),
        it.color("color"),
        WatchFaceData.sourceOrNull(it.string("rotation")),
        it.float("rotationSweep"),
      )
    },
    feature(
      "time-words",
      "Time in words",
      WatchFaceFeatures.PRIMITIVES,
      "RemoteTimeWords",
      "The time as English words — ten past four, quarter to five — on one line or three.",
      listOf(NOVELTY, MINIMAL),
      num("x", 45f, "Box left, px."),
      num("y", 165f, "Box top, px."),
      num("width", 360f, "Box width, px."),
      num("height", 120f, "Box height, px."),
      num("fontSize", 34f, "Text size, px."),
      color("color", 0xFFFFFFFF, COLOR_NOTES),
      choice("align", WatchFaceTextAlign.CENTER, "Where the text sits in its box."),
      bool("exact", false, "To the minute (twenty-two minutes past); else five-minute steps."),
      bool("stacked", true, "Three lines (ten / past / four); else one line."),
      choice("case", WordCase.LOWER, "Lower, sentence or upper case."),
      text("zone", "", "A UTC offset such as `+5:30` or `-8` for another zone; blank for local."),
      text("family", "", FAMILY_NOTES),
    ) {
      RemoteTimeWords(
        it.float("x"),
        it.float("y"),
        it.float("width"),
        it.float("height"),
        it.float("fontSize"),
        it.color("color"),
        it.choice<WatchFaceTextAlign>("align"),
        it.bool("exact"),
        it.bool("stacked"),
        it.choice<WordCase>("case"),
        it.string("zone"),
        family = it.string("family"),
      )
    },
    feature(
      "stopwatch-control",
      "Stopwatch pusher",
      WatchFaceFeatures.PRIMITIVES,
      "RemoteStopwatchControl",
      "A tap region that starts and stops (or resets) the face's stopwatch, read as " +
        "`stopwatch.*` values.",
      listOf(CHRONO, SMART),
      choice("action", StopwatchAction.TOGGLE, "Start/stop, or reset."),
      num("x", 195f, "Box left, px."),
      num("y", 330f, "Box top, px."),
      num("width", 60f, "Box width, px."),
      num("height", 60f, "Box height, px."),
      color(
        "color",
        0x33FFFFFF,
        "The pusher disc; `none` for an invisible region.",
        optional = true,
      ),
      color(
        "runningColor",
        0xFFFF5252,
        "A ring shown while running; `none` for none.",
        optional = true,
      ),
    ) {
      RemoteStopwatchControl(
        it.choice<StopwatchAction>("action"),
        it.float("x"),
        it.float("y"),
        it.float("width"),
        it.float("height"),
        it.optionalColor("color"),
        it.optionalColor("runningColor"),
      )
    },
  )
