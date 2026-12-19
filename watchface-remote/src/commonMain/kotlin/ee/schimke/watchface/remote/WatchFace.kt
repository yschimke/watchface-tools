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
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxSize
import ee.schimke.composeai.rccreation.compose.shapes.RemoteCircleShape
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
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
) {
  internal fun plus(
    more: List<WatchFaceTransform>,
    boxWidth: Float = this.boxWidth,
    boxHeight: Float = this.boxHeight,
  ): WatchFaceFrame = WatchFaceFrame(width, height, transforms + more, boxWidth, boxHeight)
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
}

/** Whether [this] is the constant [value], so the transform it drives can be left out. */
private fun RemoteFloat.isConstant(value: Float): Boolean = constantValueOrNull == value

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
  content: @Composable @RemoteComposable () -> Unit,
) {
  val frame = requireFrame("WatchFaceGroup")
  val w = if (width.isNaN()) frame.boxWidth else width
  val h = if (height.isNaN()) frame.boxHeight else height
  val px = (pivotX * w).rf
  val py = (pivotY * h).rf
  val added = buildList {
    if (!x.isConstant(0f) || !y.isConstant(0f)) add(WatchFaceTransform.Translate(x, y))
    val degrees =
      when {
        rotation != null && angle != 0f -> rotation + angle
        rotation != null -> rotation
        angle != 0f -> angle.rf
        else -> null
      }
    if (degrees != null) add(WatchFaceTransform.Rotate(degrees, px, py))
    if (!scaleX.isConstant(1f) || !scaleY.isConstant(1f)) {
      add(WatchFaceTransform.Scale(scaleX, scaleY, px, py))
    }
    if (hiddenInAmbient) {
      val shown = WatchFaceAmbient.isAmbient() * -1f + 1f
      add(WatchFaceTransform.Scale(shown, shown, px, py))
    }
    if (shownOnlyInAmbient) {
      val shown = WatchFaceAmbient.isAmbient()
      add(WatchFaceTransform.Scale(shown, shown, px, py))
    }
    when {
      clipArea != null -> add(WatchFaceTransform.Clip(clipArea))
      clip -> add(WatchFaceTransform.Clip(WatchFaceClipArea(0f, 0f, w, h)))
    }
  }
  CompositionLocalProvider(LocalWatchFaceFrame provides frame.plus(added, w, h)) { content() }
}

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
  RemoteCanvas(modifier = RemoteModifier.fillMaxSize()) {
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
  }
}

@Composable
internal fun requireFrame(component: String): WatchFaceFrame =
  checkNotNull(LocalWatchFaceFrame.current) { "$component must be inside a RemoteWatchFace" }

internal fun paint(color: Long, init: RemotePaint.() -> Unit = {}): RemotePaint = RemotePaint {
  this.color = RemoteColor(color.toInt())
  init()
}

/** The face's size in face pixels, inside a [WatchFaceCanvas]. */
internal fun WatchFaceFrame.size(): RemoteSize = RemoteSize(width.toFloat().rf, height.toFloat().rf)
