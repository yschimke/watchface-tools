@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteCanvas
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.alpha
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxSize
import ee.schimke.composeai.rccreation.compose.shapes.RemoteCircleShape
import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.clamp
import ee.schimke.composeai.rccreation.compose.state.rf

/**
 * The coordinate frame every watch face component draws in: the face's own pixel space ([width] x
 * [height], 450 x 450 unless stated), as the Watch Face Format positions elements, and the
 * transforms of the groups around the component, outermost first.
 *
 * Each component is its own `RemoteCanvas` filling the face, scaled from face pixels to whatever
 * size the player gives it, so a face plays at any device size and components stack in document
 * order exactly as WFF draws them.
 *
 * [boxWidth] x [boxHeight] is the enclosing element's size, the face's or the innermost
 * [WatchFaceGroup]'s: what WFF gives an element that leaves out its own `width` or `height`.
 */
public class WatchFaceFrame
internal constructor(
  public val width: Int,
  public val height: Int,
  internal val transforms: List<WatchFaceTransform>,
  public val boxWidth: Float = width.toFloat(),
  public val boxHeight: Float = height.toFloat(),
  /**
   * The opacity (0..1) an expression, a transform or an ambient dimming gives the groups around a
   * component, multiplied together; null when nothing makes it vary. Every canvas inside is drawn
   * at it.
   */
  internal val alpha: RemoteFloat? = null,
) {
  internal fun plus(
    more: List<WatchFaceTransform>,
    boxWidth: Float = this.boxWidth,
    boxHeight: Float = this.boxHeight,
    alpha: RemoteFloat? = null,
  ): WatchFaceFrame =
    WatchFaceFrame(
      width,
      height,
      transforms + more,
      boxWidth,
      boxHeight,
      when {
        alpha == null -> this.alpha
        this.alpha == null -> alpha
        else -> this.alpha * alpha
      },
    )
}

/**
 * One transform a [WatchFaceGroup] applies to everything inside it, in face pixels. Every value is
 * a [RemoteFloat], so a group can move, turn, scale and clip by an expression (an animated named
 * value, say) as well as by a constant.
 */
internal sealed interface WatchFaceTransform {
  data class Translate(val x: RemoteFloat, val y: RemoteFloat) : WatchFaceTransform

  data class Rotate(val degrees: RemoteFloat, val pivotX: RemoteFloat, val pivotY: RemoteFloat) :
    WatchFaceTransform

  data class Scale(
    val scaleX: RemoteFloat,
    val scaleY: RemoteFloat,
    val pivotX: RemoteFloat,
    val pivotY: RemoteFloat,
  ) : WatchFaceTransform

  /** Clips to this rectangle in the coordinates the earlier transforms set up. */
  data class Clip(
    val left: RemoteFloat,
    val top: RemoteFloat,
    val right: RemoteFloat,
    val bottom: RemoteFloat,
  ) : WatchFaceTransform {
    constructor(
      area: WatchFaceClipArea,
    ) : this(
      area.x.rf,
      area.y.rf,
      (area.x + area.width).rf,
      (area.y + area.height).rf,
    )
  }

  /** Draws what follows only while [shown] holds: a `<Condition>` branch, a configuration's. */
  data class Visible(val shown: RemoteBoolean) : WatchFaceTransform
}

/** The frame of the face being authored; components outside a [RemoteWatchFace] refuse to draw. */
public val LocalWatchFaceFrame:
  androidx.compose.runtime.ProvidableCompositionLocal<WatchFaceFrame?> =
  staticCompositionLocalOf {
    null
  }

/**
 * The root of a watch face: WFF's `<WatchFace>` and `<Scene>`. Fills the space the player gives it,
 * draws [backgroundColor], clips to a circle when [clipCircle] (WFF's `clipShape="CIRCLE"`), and
 * gives [content] a [WatchFaceFrame] of [width] x [height] face pixels.
 */
@Composable
@RemoteComposable
public fun RemoteWatchFace(
  width: Int = WatchFaceDefaults.SIZE,
  height: Int = WatchFaceDefaults.SIZE,
  backgroundColor: Long? = 0xFF000000,
  clipCircle: Boolean = true,
  modifier: RemoteModifier = RemoteModifier,
  content: @Composable @RemoteComposable () -> Unit,
) {
  require(width > 0 && height > 0) { "a watch face needs a positive size, not $width x $height" }
  var box = modifier.fillMaxSize()
  if (clipCircle) box = box.clip(RemoteCircleShape)
  RemoteBox(modifier = box) {
    CompositionLocalProvider(
      LocalWatchFaceFrame provides WatchFaceFrame(width, height, emptyList()),
    ) {
      if (backgroundColor != null) {
        val frame = LocalWatchFaceFrame.current!!
        WatchFaceCanvas { drawRect(paint(backgroundColor), RemoteOffset.Zero, frame.size()) }
      }
      content()
    }
  }
}

/**
 * WFF's `<Group>`: moves its children to ([x], [y]), turns them by [angle] (plus [rotation], an
 * expression such as [WatchFaceTime.hourAngle]) around ([pivotX], [pivotY]) as fractions of [width]
 * x [height], and scales them by [scaleX] / [scaleY]. [hiddenInAmbient] is the common `<Variant
 * mode="AMBIENT" target="alpha" value="0">`; [shownOnlyInAmbient] its opposite, an element at
 * `alpha="0"` that an ambient variant shows. A NaN [width] or [height] takes the enclosing box's.
 * [clip] keeps its children inside its box, as WFF does for a complication's drawing; [clipArea],
 * in the group's own coordinates, keeps them inside that area instead (a slot's `<BoundingBox>`).
 * [poses] move and scale the group into each [WatchFaceState] it has one for, as the state's
 * progress runs; earlier poses (higher-priority states) hold later ones back.
 */
@Composable
@RemoteComposable
public fun WatchFaceGroup(
  x: Float = 0f,
  y: Float = 0f,
  width: Float = Float.NaN,
  height: Float = Float.NaN,
  angle: Float = 0f,
  rotation: RemoteFloat? = null,
  pivotX: Float = 0.5f,
  pivotY: Float = 0.5f,
  scaleX: Float = 1f,
  scaleY: Float = 1f,
  hiddenInAmbient: Boolean = false,
  shownOnlyInAmbient: Boolean = false,
  clip: Boolean = false,
  clipArea: WatchFaceClipArea? = null,
  poses: List<WatchFacePose> = emptyList(),
  content: @Composable @RemoteComposable () -> Unit,
) {
  WatchFaceGroup(
    x = posed(x, poses) { it.x },
    y = posed(y, poses) { it.y },
    width = width,
    height = height,
    angle = angle,
    rotation = rotation,
    pivotX = pivotX,
    pivotY = pivotY,
    scaleX = posed(scaleX, poses) { it.scale },
    scaleY = posed(scaleY, poses) { it.scale },
    hiddenInAmbient = hiddenInAmbient,
    shownOnlyInAmbient = shownOnlyInAmbient,
    clip = clip,
    clipArea = clipArea,
    alpha = if (poses.any { it.alpha != null }) posed(1f, poses) { it.alpha } else null,
    content = content,
  )
}

/**
 * A [WatchFaceGroup] whose position ([x], [y]) and scale ([scaleX], [scaleY]) are expressions
 * rather than constants: an animated named value moves or scales everything inside it, with no
 * recomposition. A constant 0 offset or a constant scale of 1 adds no transform, so a group given
 * constants draws exactly what the `Float` overload draws.
 *
 * [width] and [height] stay constants: they are the box the group's children lay out in.
 */
@Composable
@RemoteComposable
public fun WatchFaceGroup(
  x: RemoteFloat,
  y: RemoteFloat,
  width: Float = Float.NaN,
  height: Float = Float.NaN,
  angle: Float = 0f,
  rotation: RemoteFloat? = null,
  pivotX: Float = 0.5f,
  pivotY: Float = 0.5f,
  scaleX: RemoteFloat = 1f.rf,
  scaleY: RemoteFloat = 1f.rf,
  hiddenInAmbient: Boolean = false,
  shownOnlyInAmbient: Boolean = false,
  clip: Boolean = false,
  clipArea: WatchFaceClipArea? = null,
  /** The opacity (0..1) everything inside is drawn at, an expression; null leaves it opaque. */
  alpha: RemoteFloat? = null,
  content: @Composable @RemoteComposable () -> Unit,
) {
  val frame = requireFrame("WatchFaceGroup")
  val w = if (width.isNaN()) frame.boxWidth else width
  val h = if (height.isNaN()) frame.boxHeight else height
  WatchFaceLiveGroup(
    x = x,
    y = y,
    width = w.rf,
    height = h.rf,
    boxWidth = w,
    boxHeight = h,
    angle =
      when {
        rotation != null && angle != 0f -> rotation + angle
        rotation != null -> rotation
        angle != 0f -> angle.rf
        else -> null
      },
    pivotX = pivotX.rf,
    pivotY = pivotY.rf,
    scaleX = scaleX,
    scaleY = scaleY,
    hiddenInAmbient = hiddenInAmbient,
    shownOnlyInAmbient = shownOnlyInAmbient,
    clip = clip,
    clipArea = clipArea,
    alpha = alpha,
    content = content,
  )
}

/**
 * [WatchFaceGroup] with every number an expression: what `RemoteWatchFaceTree` draws a group or a
 * part with when a `<Transform>`, an expression, a `<Gyro>` or an ambient `<Variant>` moves it.
 * [boxWidth] x [boxHeight] is the box its children take a missing size from (the static size, as a
 * child's own layout cannot follow an expression). [alpha] (0..1) fades everything inside; [shown]
 * draws it only while it holds.
 */
@Composable
@RemoteComposable
internal fun WatchFaceLiveGroup(
  x: RemoteFloat,
  y: RemoteFloat,
  width: RemoteFloat,
  height: RemoteFloat,
  boxWidth: Float,
  boxHeight: Float,
  angle: RemoteFloat? = null,
  pivotX: RemoteFloat = 0.5f.rf,
  pivotY: RemoteFloat = 0.5f.rf,
  scaleX: RemoteFloat = 1f.rf,
  scaleY: RemoteFloat = 1f.rf,
  alpha: RemoteFloat? = null,
  shown: RemoteBoolean? = null,
  hiddenInAmbient: Boolean = false,
  shownOnlyInAmbient: Boolean = false,
  clip: Boolean = false,
  clipArea: WatchFaceClipArea? = null,
  content: @Composable @RemoteComposable () -> Unit,
) {
  val frame = requireFrame("WatchFaceGroup")
  val px = folded(pivotX * width)
  val py = folded(pivotY * height)
  val added = buildList {
    if (shown != null && shown.constantValueOrNull != true) add(WatchFaceTransform.Visible(shown))
    if (!x.isConstant(0f) || !y.isConstant(0f)) add(WatchFaceTransform.Translate(x, y))
    if (angle != null && !angle.isConstant(0f)) add(WatchFaceTransform.Rotate(angle, px, py))
    if (!scaleX.isConstant(1f) || !scaleY.isConstant(1f)) {
      add(WatchFaceTransform.Scale(scaleX, scaleY, px, py))
    }
    if (hiddenInAmbient) {
      val visible = WatchFaceAmbient.isAmbient() * -1f + 1f
      add(WatchFaceTransform.Scale(visible, visible, px, py))
    }
    if (shownOnlyInAmbient) {
      val visible = WatchFaceAmbient.isAmbient()
      add(WatchFaceTransform.Scale(visible, visible, px, py))
    }
    when {
      clipArea != null -> add(WatchFaceTransform.Clip(clipArea))
      clip -> add(WatchFaceTransform.Clip(WatchFaceClipArea(0f, 0f, boxWidth, boxHeight)))
    }
  }
  val fade = alpha?.takeUnless { it.isConstant(1f) }
  CompositionLocalProvider(
    LocalWatchFaceFrame provides frame.plus(added, boxWidth, boxHeight, fade),
  ) {
    content()
  }
}

/** Whether this is the constant [value]. */
internal fun RemoteFloat.isConstant(value: Float): Boolean = constantValueOrNull == value

/** [value] as a constant when it is one, so a static pivot stays a literal in the document. */
private fun folded(value: RemoteFloat): RemoteFloat = value.constantValueOrNull?.rf ?: value

/** A rectangle at ([x], [y]), [width] x [height], that a [WatchFaceGroup] clips its children to. */
public data class WatchFaceClipArea(
  public val x: Float,
  public val y: Float,
  public val width: Float,
  public val height: Float,
)

/** Defaults shared by the components. */
public object WatchFaceDefaults {
  /** WFF's default `<WatchFace>` size in pixels. */
  public const val SIZE: Int = 450
}

/**
 * One component's drawing: a `RemoteCanvas` over the whole face, scaled to face pixels, inside
 * every transform of the groups around it. Public so a design can add its own components in the
 * same frame.
 */
@Composable
@RemoteComposable
public fun WatchFaceCanvas(draw: RemoteDrawScope.() -> Unit) {
  val frame = requireFrame("WatchFaceCanvas")
  var modifier = RemoteModifier.fillMaxSize()
  frame.alpha?.let { modifier = modifier.alpha(clamp(it, 0f, 1f)) }
  RemoteCanvas(modifier = modifier) {
    val scaleX = width / frame.width.toFloat()
    val scaleY = height / frame.height.toFloat()
    withTransform({ scale(scaleX, scaleY, RemoteOffset.Zero) }) {
      applyTransforms(frame.transforms, 0, draw)
    }
  }
}

private fun RemoteDrawScope.applyTransforms(
  transforms: List<WatchFaceTransform>,
  index: Int,
  draw: RemoteDrawScope.() -> Unit,
) {
  if (index == transforms.size) {
    draw()
    return
  }
  val next: RemoteDrawScope.() -> Unit = { applyTransforms(transforms, index + 1, draw) }
  when (val transform = transforms[index]) {
    is WatchFaceTransform.Translate -> translate(transform.x, transform.y, next)
    is WatchFaceTransform.Rotate ->
      rotate(transform.degrees, RemoteOffset(transform.pivotX, transform.pivotY), next)
    is WatchFaceTransform.Scale ->
      scale(
        transform.scaleX,
        transform.scaleY,
        RemoteOffset(transform.pivotX, transform.pivotY),
        next,
      )
    is WatchFaceTransform.Clip ->
      clipRect(transform.left, transform.top, transform.right, transform.bottom, next)
    is WatchFaceTransform.Visible -> drawConditionally(transform.shown, next)
  }
}

@Composable
internal fun requireFrame(component: String): WatchFaceFrame =
  checkNotNull(LocalWatchFaceFrame.current) { "$component must be inside a RemoteWatchFace" }

internal fun paint(color: Long, init: RemotePaint.() -> Unit = {}): RemotePaint = RemotePaint {
  // A colour that names a user configuration's colour ([ConfigurationColors]) follows it live.
  this.color = ConfigurationColors.remote(color)
  init()
}

/** The face's size in face pixels, inside a [WatchFaceCanvas]. */
internal fun WatchFaceFrame.size(): RemoteSize = RemoteSize(width.toFloat().rf, height.toFloat().rf)
