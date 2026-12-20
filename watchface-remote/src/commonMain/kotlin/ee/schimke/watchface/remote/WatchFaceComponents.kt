package ee.schimke.watchface.remote

/**
 * The watch face component catalog: a superset of the Watch Face Format's. Every WFF element the UI
 * Builder's `wff-watchface` catalog models has an entry with its `wff/…` id, and the components
 * only Remote Compose can draw have `rc/…` ids. A design made only of WFF components exports to
 * both WFF XML and Remote Compose; one that uses an `rc/…` component runs on Remote Compose only.
 *
 * The ids are the UI Builder component ids, and the properties of [WatchFaceNode]s are the WFF
 * attribute names those components carry, so a design document maps onto [RemoteWatchFaceTree] node
 * for node.
 */
public object WatchFaceComponents {
  /** Where a component can run. */
  public enum class Support {
    /** A WFF element, drawn faithfully by Remote Compose too. */
    WFF_AND_REMOTE,

    /**
     * A WFF element Remote Compose draws as an approximation (a complication's data, a bitmap
     * resource) or that has no visual effect there (a configuration declaration).
     */
    WFF_APPROXIMATE_IN_REMOTE,

    /** Only Remote Compose can draw it; the WFF exporter refuses it. */
    REMOTE_ONLY,

    /**
     * Only Remote Compose plays it, and a face without it is still a whole face: the WFF lane drops
     * it, with a note, and plays the face at rest. An adaptive layout state, say.
     */
    REMOTE_ONLY_DROPPED_IN_WFF,
  }

  /** One component: its id, the WFF element it mirrors, and the composable that draws it. */
  public data class Component(
    val id: String,
    val displayName: String,
    val group: String,
    val support: Support,
    val wffElement: String?,
    val composable: String?,
    val description: String,
  )

  public const val WFF_PREFIX: String = "wff/"
  public const val REMOTE_PREFIX: String = "rc/"

  private const val PKG = "ee.schimke.watchface.remote"

  private fun wff(
    id: String,
    displayName: String,
    group: String,
    element: String,
    composable: String?,
    description: String,
    support: Support = Support.WFF_AND_REMOTE,
  ) =
    Component(
      "$WFF_PREFIX$id",
      displayName,
      group,
      support,
      element,
      composable?.let { "$PKG.$it" },
      description,
    )

  /** Every WFF component, in the `wff-watchface` catalog's order. */
  public val wff: List<Component> =
    listOf(
      wff(
        "scene",
        "Watch face",
        "Scene",
        "Scene",
        "RemoteWatchFace",
        "The face root: size, background and clip.",
      ),
      wff(
        "group",
        "Group",
        "Layout",
        "Group",
        "WatchFaceGroup",
        "Moves, turns and scales its children.",
      ),
      wff(
        "part-draw",
        "Shape",
        "Draw",
        "PartDraw",
        "WatchFacePartDraw",
        "Ellipses, rectangles, arcs and lines, filled or stroked.",
      ),
      wff(
        "shape",
        "Shape element",
        "Draw",
        "Ellipse",
        "WatchFacePartDraw",
        "One shape of a PartDraw.",
      ),
      wff("fill", "Fill", "Draw", "Fill", null, "The fill of a shape."),
      wff("stroke", "Stroke", "Draw", "Stroke", null, "The stroke of a shape."),
      wff(
        "part-image",
        "Image",
        "Draw",
        "PartImage",
        null,
        "A bitmap resource, the named bitmap the host supplies; a faint frame until it does.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff("part-text", "Text", "Draw", "PartText", "WatchFaceText", "Text in a box."),
      wff(
        "analog-clock",
        "Analog clock",
        "Clocks",
        "AnalogClock",
        "WatchFaceAnalogClock",
        "The group the hands turn in.",
      ),
      wff(
        "clock-hand",
        "Clock hand",
        "Clocks",
        "ClockHand",
        "WatchFaceClockHand",
        "An hour, minute or second hand.",
      ),
      wff(
        "digital-clock",
        "Digital clock",
        "Clocks",
        "DigitalClock",
        "WatchFaceDigitalClock",
        "The group of time texts.",
      ),
      wff(
        "time-text",
        "Time text",
        "Clocks",
        "TimeText",
        "WatchFaceTimeText",
        "The time in a format.",
      ),
      wff(
        "transform",
        "Transform",
        "Motion",
        "Transform",
        "WatchFaceGroup",
        "An attribute of its parent driven by an expression; rotate with a hand.",
      ),
      wff(
        "gyro",
        "Gyro",
        "Motion",
        "Gyro",
        null,
        "Offsets by the wrist's tilt, the accelerometer values a host sets.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "complication-slot",
        "Complication slot",
        "Complications",
        "ComplicationSlot",
        "WatchFaceComplicationSlot",
        "A slot the user fills; Remote Compose shows the host's text.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "complication",
        "Complication",
        "Complications",
        "Complication",
        null,
        "The drawing for one complication type.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "variant",
        "Ambient variant",
        "Ambient",
        "Variant",
        "WatchFaceGroup",
        "An attribute changed in ambient.",
      ),
      wff(
        "condition",
        "Condition",
        "Conditions",
        "Condition",
        null,
        "Draws the first matching branch.",
      ),
      wff(
        "compare",
        "Compare",
        "Conditions",
        "Compare",
        null,
        "One branch of a condition.",
      ),
      wff(
        "default",
        "Default",
        "Conditions",
        "Default",
        null,
        "The fallback branch of a condition.",
      ),
      wff(
        "launch",
        "Launch",
        "Layout",
        "Launch",
        null,
        "Opens an app on tap.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "user-configurations",
        "User configurations",
        "Configuration",
        "UserConfigurations",
        null,
        "The face's settings.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "color-configuration",
        "Colour configuration",
        "Configuration",
        "ColorConfiguration",
        null,
        "A colour theme setting, a named value and named colours a host switches.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "color-option",
        "Colour option",
        "Configuration",
        "ColorOption",
        null,
        "One colour theme.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "list-configuration",
        "List configuration",
        "Configuration",
        "ListConfiguration",
        null,
        "A list setting.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "list-option",
        "List option",
        "Configuration",
        "ListOption",
        null,
        "One list choice.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "boolean-configuration",
        "Boolean configuration",
        "Configuration",
        "BooleanConfiguration",
        null,
        "An on/off setting.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "flavors",
        "Flavors",
        "Configuration",
        "Flavors",
        null,
        "Preset combinations of settings.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "flavor",
        "Flavor",
        "Configuration",
        "Flavor",
        null,
        "One preset.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "flavor-configuration",
        "Flavor configuration",
        "Configuration",
        "Configuration",
        null,
        "One setting of a preset.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "scene-boolean-configuration",
        "Boolean switch",
        "Configuration",
        "BooleanConfiguration",
        "WatchFaceGroup",
        "Parts shown by a boolean setting, following its named value.",
      ),
      wff(
        "scene-boolean-option",
        "Boolean branch",
        "Configuration",
        "BooleanOption",
        "WatchFaceGroup",
        "The parts of one value.",
      ),
      wff(
        "scene-list-configuration",
        "List switch",
        "Configuration",
        "ListConfiguration",
        "WatchFaceGroup",
        "Parts shown by a list setting, following its named value.",
      ),
      wff(
        "scene-list-option",
        "List branch",
        "Configuration",
        "ListOption",
        "WatchFaceGroup",
        "The parts of one choice.",
      ),
      wff(
        "raw",
        "Raw XML",
        "Raw XML",
        "*",
        null,
        "WFF the builder does not model; Remote Compose skips it.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "linear-gradient",
        "Linear gradient",
        "Draw",
        "LinearGradient",
        null,
        "A fill's or stroke's colours along a line.",
      ),
      wff(
        "radial-gradient",
        "Radial gradient",
        "Draw",
        "RadialGradient",
        null,
        "A fill's or stroke's colours out from a centre.",
      ),
      wff(
        "sweep-gradient",
        "Sweep gradient",
        "Draw",
        "SweepGradient",
        null,
        "A fill's or stroke's colours round a centre.",
      ),
      wff(
        "photos-configuration",
        "Photos configuration",
        "Configuration",
        "PhotosConfiguration",
        null,
        "The wearer's photos setting.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "photos",
        "Photos",
        "Draw",
        "Photos",
        null,
        "The wearer's photo in an image, the named bitmap the host supplies.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "bitmap-fonts",
        "Bitmap fonts",
        "Draw",
        "BitmapFonts",
        null,
        "The face's bitmap fonts.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "bitmap-font",
        "Bitmap font",
        "Draw",
        "BitmapFont",
        null,
        "A font of glyph bitmaps, drawn from the named bitmaps the host supplies.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "bitmap-character",
        "Character",
        "Draw",
        "Character",
        null,
        "One character's bitmap.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "bitmap-word",
        "Word",
        "Draw",
        "Word",
        null,
        "One word's bitmap.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
      wff(
        "animation",
        "Animation",
        "Motion",
        "Animation",
        null,
        "Eases a transform's change; Remote Compose plays it once, without repeats.",
        Support.WFF_APPROXIMATE_IN_REMOTE,
      ),
    )

  /** The components only Remote Compose can draw. */
  public val remoteOnly: List<Component> =
    // One registry entry each.
    WatchFaceFeatures.components.map {
      Component(
        it.id,
        it.displayName,
        it.group,
        Support.REMOTE_ONLY,
        null,
        "$PKG.${it.composable}",
        it.description,
      )
    }

  /**
   * The adaptive layout nodes (`docs/design/adaptive-layout.md`): a face's layout states and where
   * a group is in each. Remote Compose plays them; WFF plays the face at rest.
   */
  public val adaptive: List<Component> =
    listOf(
      Component(
        "${REMOTE_PREFIX}layout-states",
        "Layout states",
        "Adaptive layout",
        Support.REMOTE_ONLY_DROPPED_IN_WFF,
        null,
        "$PKG.WatchFaceStates",
        "The layout states the face supports and how they move: the strip height a bottom-inset " +
          "pose is authored for and how long the move takes.",
      ),
      Component(
        "${REMOTE_PREFIX}state-variant",
        "State variant",
        "Adaptive layout",
        Support.REMOTE_ONLY_DROPPED_IN_WFF,
        null,
        "$PKG.WatchFacePose",
        "Where its parent group is in one layout state: its x, y and scale, and the part of the " +
          "state's progress it moves over.",
      ),
      Component(
        "${REMOTE_PREFIX}expandable-slot",
        "Expandable slot",
        "Adaptive layout",
        Support.REMOTE_ONLY_DROPPED_IN_WFF,
        null,
        "$PKG.WatchFaceExpandableSlot",
        "A complication slot that grows into a card while the host expands it: the slot's box " +
          "morphs to the card, its compact layout fades out and the card's content fades in, while " +
          "its cue (the slot's shape) shrinks into a badge in the card. WFF keeps the compact slot " +
          "and the cue at rest.",
      ),
      Component(
        "${REMOTE_PREFIX}edit-highlight",
        "Edit highlight",
        "Adaptive layout",
        Support.REMOTE_ONLY_DROPPED_IN_WFF,
        null,
        "$PKG.WatchFaceStates.editingHighlight",
        "How its complication slot is highlighted while a watch face editor focuses it: a ring " +
          "round the slot as it grows. Every slot of a face that takes part in editing has the " +
          "default ring; this restyles it.",
      ),
    )

  /** The whole catalog: WFF's components, then Remote Compose's. */
  public val all: List<Component> = wff + remoteOnly + adaptive

  private val byId = all.associateBy { it.id }

  public operator fun get(id: String): Component? = byId[id]

  /** Whether a face of these component ids can still be written as WFF. */
  public fun exportsToWff(componentIds: Iterable<String>): Boolean = componentIds.none {
    byId[it]?.support == Support.REMOTE_ONLY
  }
}
