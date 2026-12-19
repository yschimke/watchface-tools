@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.unit.TextUnitType
import ee.schimke.composeai.rccreation.common.ImageScaling
import ee.schimke.composeai.rccreation.compose.capture.RemoteDensity
import ee.schimke.composeai.rccreation.compose.layout.RemoteCornerRadius
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemotePaintBounds
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.layout.RemoteTextMeasurer
import ee.schimke.composeai.rccreation.compose.path.RemotePath
import ee.schimke.composeai.rccreation.compose.shaders.RemoteBrush
import ee.schimke.composeai.rccreation.compose.shaders.RemoteShaderBrush
import ee.schimke.composeai.rccreation.compose.shaders.linearGradient
import ee.schimke.composeai.rccreation.compose.shaders.radialGradient
import ee.schimke.composeai.rccreation.compose.shaders.sweepGradient
import ee.schimke.composeai.rccreation.compose.state.RemoteBitmapFont
import ee.schimke.composeai.rccreation.compose.state.RemoteBlendMode
import ee.schimke.composeai.rccreation.compose.state.RemoteBlendModeColorFilter
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteImageBitmap
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.RemotePaintingStyle
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.RemoteStrokeCap
import ee.schimke.composeai.rccreation.compose.state.RemoteTextUnit
import ee.schimke.composeai.rccreation.compose.state.abs
import ee.schimke.composeai.rccreation.compose.state.clamp
import ee.schimke.composeai.rccreation.compose.state.lerp
import ee.schimke.composeai.rccreation.compose.state.max
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.selectIfGt
import ee.schimke.composeai.rccreation.compose.text.RemoteFontFamily
import ee.schimke.composeai.rccreation.compose.text.RemoteTextStyle
import ee.schimke.composeai.rccreation.compose.text.RemoteTypeface

// The drawing RemoteWatchFaceTree does with expressions: the same shapes, text and images as
// WatchFaceParts.kt, but with every number a RemoteFloat and every colour a RemoteColor, so a
// <Transform>, an expression, an ambient <Variant> or a user configuration moves or recolours
// them live. A constant folds to the literal the static composables would have written.

/** A box of face pixels, each side an expression. */
internal data class LiveBox(
  val x: RemoteFloat,
  val y: RemoteFloat,
  val width: RemoteFloat,
  val height: RemoteFloat,
)

/** How a shape is painted: [color] (or [brush] over it), stroked [strokeWidth] wide when set. */
internal class LivePaint(
  val color: RemoteColor,
  val strokeWidth: RemoteFloat? = null,
  val roundCap: Boolean = false,
  val brush: RemoteShaderBrush? = null,
)

/** [color] with its alpha scaled by [alpha] (0..1): exact for a constant, a product otherwise. */
internal fun fade(color: RemoteColor, alpha: Float): RemoteColor {
  if (alpha >= 1f) return color
  color.constantValueOrNull?.let { argb ->
    return RemoteColor(fade(argb.toLong() and 0xFFFFFFFFL, alpha).toInt())
  }
  val a = (alpha.coerceIn(0f, 1f) * 255f).toLong()
  return color * RemoteColor(((a shl 24) or 0xFFFFFFL).toInt())
}

/** [interactive] in interactive mode and [ambient] in ambient, blended by `watchface.ambient`. */
internal fun ambientMix(interactive: RemoteColor, ambient: RemoteColor): RemoteColor =
  lerp(interactive, ambient, WatchFaceAmbient.isAmbient())

/** A number's interactive value and its ambient one, blended the same way. */
internal fun ambientMix(interactive: RemoteFloat, ambient: RemoteFloat): RemoteFloat =
  interactive + (ambient - interactive) * WatchFaceAmbient.isAmbient()

/**
 * The signed sweep of an arc from [start] to [end] degrees, as [wffArcSweep] measures it, for
 * expressions: a constant pair folds to [wffArcSweep]'s own value.
 */
internal fun liveArcSweep(start: RemoteFloat, end: RemoteFloat, clockwise: Boolean): RemoteFloat {
  val a = start.constantValueOrNull
  val b = end.constantValueOrNull
  if (a != null && b != null) return wffArcSweep(a, b, clockwise).rf
  val span = if (clockwise) end - start else start - end
  val turn =
    abs(span).isGreaterThanOrEqualTo(360f.rf).select(360f.rf, ((span % 360f) + 360f) % 360f)
  return if (clockwise) turn else -turn
}

private fun RemoteFloat.half(): RemoteFloat = this / 2f

internal fun RemoteDrawScope.drawLiveShape(
  shape: WatchFaceShape,
  box: LiveBox,
  livePaint: LivePaint,
  cornerRadiusX: RemoteFloat,
  cornerRadiusY: RemoteFloat,
  startAngle: RemoteFloat,
  sweep: RemoteFloat,
  start: Pair<RemoteFloat, RemoteFloat>,
  end: Pair<RemoteFloat, RemoteFloat>,
) {
  val stroked = livePaint.strokeWidth != null || shape == WatchFaceShape.LINE
  val strokeWidth = livePaint.strokeWidth ?: 1f.rf
  val p = RemotePaint {
    color = livePaint.color
    if (stroked) {
      style = RemotePaintingStyle.Stroke
      this.strokeWidth = max(strokeWidth, 1f)
      if (livePaint.roundCap) strokeCap = RemoteStrokeCap.Round
    } else {
      style = RemotePaintingStyle.Fill
    }
  }
  livePaint.brush?.let { brush -> with(brush) { applyTo(p, size) } }
  // WFF strokes sit inside the bounds: inset by half the stroke.
  val inset = if (stroked && shape != WatchFaceShape.LINE) strokeWidth.half() else 0f.rf
  val topLeft = RemoteOffset(box.x + inset, box.y + inset)
  val size = RemoteSize(box.width - inset * 2f, box.height - inset * 2f)
  when (shape) {
    WatchFaceShape.ELLIPSE -> drawOval(p, topLeft, size)
    WatchFaceShape.RECTANGLE -> drawRect(p, topLeft, size)
    WatchFaceShape.ROUND_RECTANGLE ->
      drawRoundRect(p, topLeft, size, RemoteCornerRadius(cornerRadiusX, cornerRadiusY))
    // WFF measures from twelve o'clock, Canvas from three.
    WatchFaceShape.ARC -> drawArc(p, startAngle - 90f, sweep, false, topLeft, size)
    WatchFaceShape.LINE ->
      drawLine(
        p,
        RemoteOffset(box.x + start.first, box.y + start.second),
        RemoteOffset(box.x + end.first, box.y + end.second),
      )
  }
}

/** Text in a box, as [drawBoxText] draws it, with a live size, colour and [typeface]. */
internal fun RemoteDrawScope.drawLiveBoxText(
  text: RemoteString,
  box: LiveBox,
  fontSize: RemoteFloat,
  color: RemoteColor,
  align: WatchFaceTextAlign,
  typeface: RemoteTypeface? = null,
) {
  val p = RemotePaint {
    this.color = color
    textSize = fontSize
    if (typeface != null) this.typeface = typeface
  }
  val (anchorX, panX) =
    when (align) {
      WatchFaceTextAlign.START -> box.x to -1f
      WatchFaceTextAlign.CENTER -> box.x + box.width.half() to 0f
      WatchFaceTextAlign.END -> box.x + box.width to 1f
    }
  clipRect(box.x, box.y, box.x + box.width, box.y + box.height) {
    drawAnchoredText(text, anchorX, box.y + box.height.half(), p, panX.rf, 0f.rf)
  }
}

/**
 * The width [text] takes at [fontSize] px, measured by the player: what places a live string along
 * a circle by its start, its middle or its end, in the typeface [family] names.
 */
internal fun measuredTextWidth(
  text: RemoteString,
  fontSize: RemoteFloat,
  family: String? = null,
): RemoteFloat = measuredTextBounds(text, fontSize, family).width

/**
 * The box [text]'s glyphs cover at [fontSize] px, measured by the player in the typeface [family]
 * names, about the origin [RemoteDrawScope.drawText] draws it from (its baseline start).
 */
internal fun measuredTextBounds(
  text: RemoteString,
  fontSize: RemoteFloat,
  family: String? = null,
): RemotePaintBounds {
  // A density of one: the style's sp are the paint's px.
  val density = RemoteDensity(1f.rf, 1f.rf)
  // Measured in the typeface it is drawn in ([namedTypeface]), or the advances would not match.
  val named = family?.trim()?.takeIf { it.isNotEmpty() && it != "SYNC_TO_DEVICE" }
  val style =
    RemoteTextStyle(
      fontSize = RemoteTextUnit(fontSize, TextUnitType.Sp),
      fontFamily = named?.let { RemoteFontFamily.Named(it) },
    )
  return RemoteTextMeasurer(density, style).measurePaintBounds(text, style, density)
}

/**
 * [text] along a circle about ([centerX], [centerY]) with its baseline at [baseline], placed by
 * [align] at WFF angle [anchor] (degrees, 0 at twelve o'clock, clockwise): START begins there,
 * CENTER is centred on it, END ends there. [clockwise] text reads clockwise, upright across the
 * top; otherwise it reads counter-clockwise, upright across the bottom. [width] is the text's
 * width.
 *
 * The circle is a path round from six o'clock, so twelve o'clock is half way along it and the text
 * can start before it; the canvas then turns twelve o'clock to [anchor], which may be live.
 */
internal fun RemoteDrawScope.drawTextAlongCircle(
  text: RemoteString,
  centerX: Float,
  centerY: Float,
  baseline: Float,
  anchor: RemoteFloat,
  width: RemoteFloat,
  align: WatchFaceTextAlign,
  clockwise: Boolean,
  paint: RemotePaint,
) {
  val r = baseline.coerceAtLeast(1f)
  val path =
    RemotePath().apply {
      moveTo(centerX, centerY + r)
      arcTo(r, r, 0f, false, clockwise, centerX, centerY - r)
      arcTo(r, r, 0f, false, clockwise, centerX, centerY + r)
    }
  val top = (kotlin.math.PI * r).toFloat()
  val start =
    when (align) {
      WatchFaceTextAlign.START -> top.rf
      WatchFaceTextAlign.CENTER -> top.rf - width.half()
      WatchFaceTextAlign.END -> top.rf - width
    }
  rotate(anchor, RemoteOffset(centerX.rf, centerY.rf)) {
    drawTextOnPath(text, path, start, 0f.rf, paint)
  }
}

/** A glyph's height above its baseline, and below it, as fractions of the font size. */
internal const val CAP_HEIGHT = 0.75f
internal const val DESCENT = 0.22f

/**
 * [text] drawn with a bitmap [font] in the box, aligned by [align] and centred vertically on the
 * glyphs' height, as WFF lays out a `<BitmapFont>` text.
 */
internal fun RemoteDrawScope.drawBitmapFontText(
  text: RemoteString,
  font: RemoteBitmapFont,
  box: LiveBox,
  color: RemoteColor,
  align: WatchFaceTextAlign,
) {
  val spacing = 0f.rf
  val width = font.measureWidth(text, spacing)
  val height = font.measureHeight(text)
  val x =
    when (align) {
      WatchFaceTextAlign.START -> box.x
      WatchFaceTextAlign.CENTER -> box.x + (box.width - width).half()
      WatchFaceTextAlign.END -> box.x + box.width - width
    }
  val y = box.y + (box.height - height).half()
  clipRect(box.x, box.y, box.x + box.width, box.y + box.height) {
    remoteCanvas.drawBitmapFontTextRun(
      text,
      font,
      0,
      -1,
      x,
      y,
      spacing,
      RemotePaint { this.color = color },
    )
  }
}

/**
 * [image] stretched over the box, as a `<PartImage>` fills its bounds, faded by [alpha] and tinted
 * by [tint] (the image's shape in that colour) when set.
 */
internal fun RemoteDrawScope.drawLiveImage(
  image: RemoteImageBitmap,
  box: LiveBox,
  alpha: Float,
  tint: RemoteColor? = null,
) {
  val p = RemotePaint {
    color = RemoteColor(fade(0xFFFFFFFF, alpha.coerceIn(0f, 1f)).toInt())
    // The paint's alpha fades the image; the tint keeps its own, or the fade applies twice.
    if (tint != null) colorFilter = RemoteBlendModeColorFilter(tint, RemoteBlendMode.SrcIn)
  }
  remoteCanvas.drawScaledBitmap(
    image,
    0f.rf,
    0f.rf,
    image.width,
    image.height,
    box.x,
    box.y,
    box.x + box.width,
    box.y + box.height,
    ImageScaling.SCALE_FILL_BOUNDS,
    1f.rf,
    null,
    p,
  )
}

internal object Placeholders {
  /**
   * A faint outlined box [width] x [height], what a `<PartImage>` or a bitmap glyph shows until the
   * host supplies its bitmap: where it goes, at its size.
   */
  fun frame(width: Int = 64, height: Int = 64): ImageBitmap {
    val w = width.coerceIn(2, 128)
    val h = height.coerceIn(2, 128)
    return ImageBitmap(w, h).also { image ->
      val canvas = Canvas(image)
      canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { color = Color(0x26FFFFFF) })
      canvas.drawRect(
        1f,
        1f,
        w - 1f,
        h - 1f,
        Paint().apply {
          color = Color(0x66FFFFFF)
          style = PaintingStyle.Stroke
          strokeWidth = 2f
        },
      )
    }
  }

  /**
   * A white bar with round ends, [width] x [height]: a clock hand's bitmap until the host supplies
   * it, which the hand's tint colours, so a hand without its bitmap looks as it did drawn.
   */
  fun hand(width: Float, height: Float): ImageBitmap {
    val scale = (256f / maxOf(width, height)).coerceAtMost(1f)
    val w = (width * scale).toInt().coerceAtLeast(2)
    val h = (height * scale).toInt().coerceAtLeast(2)
    return ImageBitmap(w, h).also { image ->
      Canvas(image)
        .drawRoundRect(
          0f,
          0f,
          w.toFloat(),
          h.toFloat(),
          w / 2f,
          w / 2f,
          Paint().apply { color = Color.White },
        )
    }
  }
}

/** A gradient's colour stops at their positions (0..1). */
internal class LiveStops(val positions: List<Float>, val colors: List<RemoteColor>)

/** `<LinearGradient>` from ([startX], [startY]) to ([endX], [endY]) in the part's pixels. */
internal fun linearBrush(
  stops: LiveStops,
  startX: RemoteFloat,
  startY: RemoteFloat,
  endX: RemoteFloat,
  endY: RemoteFloat,
): RemoteShaderBrush =
  RemoteBrush.linearGradient(
    *pairs(stops),
    start = RemoteOffset(startX, startY),
    end = RemoteOffset(endX, endY),
  )

/** `<RadialGradient>` round ([centerX], [centerY]). */
internal fun radialBrush(
  stops: LiveStops,
  centerX: RemoteFloat,
  centerY: RemoteFloat,
  radius: RemoteFloat,
): RemoteShaderBrush =
  RemoteBrush.radialGradient(
    *pairs(stops),
    center = RemoteOffset(centerX, centerY),
    radius = radius,
  )

/**
 * `<SweepGradient>` round ([centerX], [centerY]) from [startAngle] to [endAngle] (WFF degrees, 0 at
 * twelve o'clock) in its direction: the stops laid out over that span of the turn, which starts at
 * three o'clock, the last colour held over the rest.
 */
internal fun sweepBrush(
  stops: LiveStops,
  centerX: RemoteFloat,
  centerY: RemoteFloat,
  startAngle: Float,
  endAngle: Float,
  clockwise: Boolean,
): RemoteShaderBrush {
  val laid = sweepLayout(startAngle, endAngle, clockwise, stops.positions, stops.colors)
  return RemoteBrush.sweepGradient(
    *laid.map { (u, c) -> u.rf to c }.toTypedArray(),
    center = RemoteOffset(centerX, centerY),
  )
}

/**
 * [sweepBrush] for angles that move: [startAngle] and [endAngle] are expressions, so where the
 * stops fall in the turn and where three o'clock cuts it are worked out as the face plays. The
 * stops are laid out from the start, as [sweepLayout] does, then each is written twice: a turn
 * early, for the part that wraps past three o'clock, and where it falls, each clamped into the
 * turn. A copy pushed out of the turn takes the colour at the cut, so the gradient stays whole
 * whichever stops wrap.
 */
internal fun liveSweepBrush(
  stops: LiveStops,
  centerX: RemoteFloat,
  centerY: RemoteFloat,
  startAngle: RemoteFloat,
  endAngle: RemoteFloat,
  clockwise: Boolean,
): RemoteShaderBrush {
  val span = abs(liveArcSweep(startAngle, endAngle, clockwise)) / 360f
  val colors = stops.colors
  val laid: List<Pair<RemoteFloat, RemoteColor>> =
    if (clockwise)
      listOf(0f.rf to colors.first()) +
        stops.positions.zip(colors).map { (p, c) -> span * p to c } +
        listOf(1f.rf to colors.last())
    else
      listOf(0f.rf to colors.last()) +
        stops.positions.zip(colors).reversed().map { (p, c) -> 1f.rf - span * p to c } +
        listOf(1f.rf to colors.first())
  // How far round from three o'clock the start is, as a fraction of the turn.
  val origin = (((startAngle - 90f) % 360f + 360f) % 360f) / 360f
  val atCut = liveColorAt(laid, 1f.rf - origin)
  val wrapped = laid.map { (u, c) ->
    val v = origin + u - 1f
    clamp(v, 0f, 1f) to lerp(atCut, c, selectIfGt(v, 0f.rf, 1f.rf, 0f.rf))
  }
  val inTurn = laid.map { (u, c) ->
    val v = origin + u
    clamp(v, 0f, 1f) to lerp(c, atCut, selectIfGt(v, 1f.rf, 1f.rf, 0f.rf))
  }
  return RemoteBrush.sweepGradient(
    *(wrapped + inTurn).toTypedArray(),
    center = RemoteOffset(centerX, centerY),
  )
}

/** The colour of [stops] (positions rising, 0..1) at [x], each segment blended in turn. */
private fun liveColorAt(stops: List<Pair<RemoteFloat, RemoteColor>>, x: RemoteFloat): RemoteColor {
  var color = stops.first().second
  for ((previous, next) in stops.zipWithNext()) {
    val length = max(next.first - previous.first, 1e-4f)
    color = lerp(color, next.second, clamp((x - previous.first) / length, 0f, 1f))
  }
  return color
}

private fun pairs(stops: LiveStops): Array<Pair<RemoteFloat, RemoteColor>> =
  stops.positions.zip(stops.colors).map { (p, c) -> p.rf to c }.toTypedArray()

/**
 * Where each stop of a sweep from [start] to [end] sits in a turn that starts at three o'clock:
 * clockwise the gradient runs forward from the start and holds its last colour after the end;
 * counter-clockwise it holds the last colour first and runs back into the start. The turn is cut
 * where three o'clock falls and the two parts swapped, blending the colour at the cut.
 */
internal fun sweepLayout(
  start: Float,
  end: Float,
  clockwise: Boolean,
  positions: List<Float>,
  colors: List<RemoteColor>,
): List<Pair<Float, RemoteColor>> {
  val span = kotlin.math.abs(wffArcSweep(start, end, clockwise)) / 360f
  if (span == 0f) return listOf(0f to colors.last(), 1f to colors.last())
  val stops: List<Pair<Float, RemoteColor>> =
    if (clockwise)
      listOf(0f to colors.first()) +
        positions.zip(colors).map { (p, c) -> p * span to c } +
        listOf(1f to colors.last())
    else
      listOf(0f to colors.last()) +
        positions.zip(colors).reversed().map { (p, c) -> 1f - p * span to c } +
        listOf(1f to colors.first())
  val origin = ((((start - 90f) % 360f) + 360f) % 360f) / 360f
  if (origin == 0f) return stops
  val cut = 1f - origin
  val after = stops.filter { it.first > cut }.map { (u, c) -> u - cut to c }
  val before = stops.filter { it.first < cut }.map { (u, c) -> u + origin to c }
  val atCut = colorAt(stops, cut)
  return listOf(0f to atCut) + after + before + listOf(1f to atCut)
}

private fun colorAt(stops: List<Pair<Float, RemoteColor>>, x: Float): RemoteColor {
  val next = stops.indexOfFirst { it.first >= x }
  if (next <= 0) return stops[maxOf(next, 0)].second
  val (u0, c0) = stops[next - 1]
  val (u1, c1) = stops[next]
  if (u1 == u0) return c1
  return lerp(c0, c1, ((x - u0) / (u1 - u0)).rf)
}
