@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import ee.schimke.composeai.rccreation.compose.capture.currentProfileSupports
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteCornerRadius
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemotePaintBounds
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.path.RemotePath
import ee.schimke.composeai.rccreation.compose.shaders.RemoteShaderBrush
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.RemotePaintingStyle
import ee.schimke.composeai.rccreation.compose.state.RemoteStrokeCap
import ee.schimke.composeai.rccreation.compose.state.abs
import ee.schimke.composeai.rccreation.compose.state.cos as rcCos
import ee.schimke.composeai.rccreation.compose.state.floor
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.state.sin as rcSin
import ee.schimke.composeai.rccreation.compose.text.RemoteTypeface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// Drawing helpers the feature components share. Angles are WFF degrees: 0 at twelve o'clock,
// clockwise, as everywhere else in this library.

internal fun radians(degrees: Float): Float = degrees * PI.toFloat() / 180f

/** The point [radius] from ([cx], [cy]) at [degrees] from twelve o'clock. */
internal fun polar(cx: Float, cy: Float, radius: Float, degrees: Float): Pair<Float, Float> =
  (cx + radius * sin(radians(degrees))) to (cy - radius * cos(radians(degrees)))

internal fun off(x: Float, y: Float) = RemoteOffset(x.rf, y.rf)

/** A rounded rectangle's corner radii, [x] by [y]. */
internal fun corner(x: Float, y: Float = x) = RemoteCornerRadius(x.rf, y.rf)

internal fun sz(w: Float, h: Float) = RemoteSize(w.rf, h.rf)

internal fun fill(color: Long): RemotePaint = paint(color) { style = RemotePaintingStyle.Fill }

internal fun stroke(color: Long, width: Float, round: Boolean = true): RemotePaint =
  paint(color) {
    style = RemotePaintingStyle.Stroke
    strokeWidth = width.rf
    strokeCap = if (round) RemoteStrokeCap.Round else RemoteStrokeCap.Butt
  }

internal fun textPaint(color: Long, size: Float, family: String = ""): RemotePaint =
  paint(color) {
    textSize = size.rf
    namedTypeface(family)?.let { typeface = it }
  }

/**
 * The typeface a text names by [family]: null (the player's default) when it is empty or WFF's
 * `SYNC_TO_DEVICE`, else the named family, which the host's typeface loader resolves (a design's
 * font asset, say).
 */
internal fun namedTypeface(family: String?): RemoteTypeface? {
  val name = family?.trim()?.takeIf { it.isNotEmpty() && it != "SYNC_TO_DEVICE" } ?: return null
  return RemoteTypeface.create(name, RemoteTypeface.Style.Normal)
}

/** [paint] filled by [brush] over the face. */
internal fun RemoteDrawScope.brushed(
  brush: RemoteShaderBrush,
  base: RemotePaint = fill(0xFFFFFFFF),
): RemotePaint = base.also { paint -> with(brush) { applyTo(paint, size) } }

internal fun colors(vararg argb: Long): List<RemoteColor> = argb.map(ConfigurationColors::remote)

/** [color] with its alpha replaced by [alpha] (0–255). */
internal fun withAlpha(color: Long, alpha: Int): Long =
  ConfigurationColors.derived(color) { argb ->
    (argb and 0x00FFFFFFL) or ((alpha.toLong() and 0xFF) shl 24)
  }

/** [color] darkened (factor < 1) or lightened (factor > 1), keeping its alpha. */
internal fun shade(color: Long, factor: Float): Long =
  ConfigurationColors.derived(color) { argb ->
    fun channel(shift: Int) =
      ((((argb shr shift) and 0xFF).toFloat() * factor).toInt().coerceIn(0, 255)).toLong() shl shift
    (argb and 0xFF000000L) or channel(16) or channel(8) or channel(0)
  }

/** A circle as a closed path (four cubics), for clipping. */
internal fun circlePath(cx: Float, cy: Float, r: Float): RemotePath {
  val k = 0.5523f * r
  return RemotePath().apply {
    moveTo(cx, cy - r)
    cubicTo(cx + k, cy - r, cx + r, cy - k, cx + r, cy)
    cubicTo(cx + r, cy + k, cx + k, cy + r, cx, cy + r)
    cubicTo(cx - k, cy + r, cx - r, cy + k, cx - r, cy)
    cubicTo(cx - r, cy - k, cx - k, cy - r, cx, cy - r)
    close()
  }
}

/** A closed polygon through [points] (x0, y0, x1, y1, …). */
internal fun polygon(vararg points: Float): RemotePath =
  RemotePath().apply {
    moveTo(points[0], points[1])
    var i = 2
    while (i < points.size) {
      lineTo(points[i], points[i + 1])
      i += 2
    }
    close()
  }

/** A ring (annulus) between [inner] and [outer], as one even-odd-free path of two contours. */
internal fun RemoteDrawScope.ring(cx: Float, cy: Float, inner: Float, outer: Float, color: Long) {
  drawCircle(stroke(color, outer - inner, round = false), ((inner + outer) / 2f).rf, off(cx, cy))
}

/** Text centred on ([x], [y]). */
internal fun RemoteDrawScope.centredText(text: String, x: Float, y: Float, paint: RemotePaint) {
  drawAnchoredText(text.rs, x.rf, y.rf, paint)
}

/**
 * Upright [text] on the circle of [radius] about ([cx], [cy]) at [degrees]: its glyphs centred on
 * the circle, then pulled in so that the edge facing the rim keeps the clearance it has at twelve
 * o'clock all the way round. A level box w wide and h high reaches |sin|·w/2 + |cos|·h/2 towards
 * the rim, so a wide label centred at [radius] would run into the ticks at three and nine o'clock
 * while a short one at twelve did not. The box is measured by the player, in the typeface it is
 * drawn in ([family]).
 */
internal fun RemoteDrawScope.uprightRimText(
  text: String,
  cx: Float,
  cy: Float,
  radius: Float,
  degrees: Float,
  paint: RemotePaint,
  fontSize: Float,
  family: String = "",
) {
  val s = sin(radians(degrees))
  val c = cos(radians(degrees))
  val box = measuredTextBounds(text.rs, fontSize.rf, family)
  // radius − inset, with inset = |s|·w/2 + (|c| − 1)·h/2: nothing at twelve and six.
  val r = box.width * (-abs(s) / 2f) + box.height * ((1f - abs(c)) / 2f) + radius
  drawGlyphsCentred(text, r * s + cx, r * -c + cy, box, paint)
}

/**
 * [uprightRimText] on a ring turned by [turn] degrees: the label rides round to [turn] and stays
 * level there, pulled in by as much as its live angle needs.
 */
internal fun RemoteDrawScope.uprightRimText(
  text: String,
  cx: Float,
  cy: Float,
  radius: Float,
  turn: RemoteFloat,
  paint: RemotePaint,
  fontSize: Float,
  family: String = "",
) {
  val a = turn * (PI.toFloat() / 180f)
  val s = rcSin(a)
  val c = rcCos(a)
  val box = measuredTextBounds(text.rs, fontSize.rf, family)
  val r = box.width * abs(s) * -0.5f + box.height * (abs(c) * -0.5f + 0.5f) + radius
  drawGlyphsCentred(text, r * s + cx, r * c * -1f + cy, box, paint)
}

/** [text] drawn so that the centre of its glyphs' [box] lands on ([x], [y]). */
private fun RemoteDrawScope.drawGlyphsCentred(
  text: String,
  x: RemoteFloat,
  y: RemoteFloat,
  box: RemotePaintBounds,
  paint: RemotePaint,
) {
  drawText(
    text.rs,
    x - (box.left + box.right) * 0.5f,
    y - (box.top + box.bottom) * 0.5f,
    paint,
  )
}

/** Text centred on ([x], [y]), turned to read along the circle at [degrees]. */
internal fun RemoteDrawScope.radialText(
  text: String,
  cx: Float,
  cy: Float,
  radius: Float,
  degrees: Float,
  paint: RemotePaint,
) {
  rotate(degrees.rf, off(cx, cy)) { centredText(text, cx, cy - radius, paint) }
}

/**
 * Whether the profile being captured under can write `DrawTextOnCircle`:
 * [WatchFaceProfiles.STANDARD] can, [WatchFaceProfiles.PORTABLE] (exactly what released AndroidX
 * players read) cannot.
 */
@Composable
@ReadOnlyComposable
@RemoteComposable
internal fun profileDrawsTextOnCircle(): Boolean = currentProfileSupports(DRAW_TEXT_ON_CIRCLE)

/** `DrawTextOnCircle`'s opcode; the creation API names no constant for it. */
internal const val DRAW_TEXT_ON_CIRCLE: Int = 57

/**
 * [text] bent round a circle of [radius], centred on [degrees] (WFF degrees, 0 at twelve o'clock)
 * and on the circle itself. [outside] reads it from outside the ring, upright at the bottom of a
 * dial.
 *
 * With [onCircle] (see [profileDrawsTextOnCircle]) it is one `DrawTextOnCircle`, which the player
 * lays out with the font's own advances. Without it the text is drawn glyph by glyph, each turned
 * to the tangent and spaced by an estimated advance of [fontSize] x [advance]: what a profile
 * without the operation, such as a released AndroidX player's, can still play.
 */
internal fun RemoteDrawScope.curvedText(
  text: String,
  cx: Float,
  cy: Float,
  radius: Float,
  degrees: Float,
  paint: RemotePaint,
  fontSize: Float,
  onCircle: Boolean,
  outside: Boolean = false,
  advance: Float = 0.62f,
) {
  if (onCircle) {
    // The operation sits the baseline on the circle, glyphs outward (or inward, read from
    // outside); half a cap height of warp centres them on it, as the glyph path does.
    drawTextOnCircle(
      text.rs,
      off(cx, cy),
      radius.rf,
      // Canvas degrees, 0 at three o'clock.
      (degrees - 90f).rf,
      (if (outside) CAP_CENTRE else -CAP_CENTRE).times(fontSize).rf,
      paint,
      RemoteDrawScope.CircularAlignment.Center,
      if (outside) RemoteDrawScope.CircularPlacement.Inside
      else RemoteDrawScope.CircularPlacement.Outside,
    )
    return
  }
  val step = (fontSize * advance / radius) * (180f / kotlin.math.PI.toFloat())
  val first = degrees - step * (text.length - 1) / 2f
  text.forEachIndexed { index, glyph ->
    if (glyph == ' ') return@forEachIndexed
    val at = if (outside) degrees * 2 - (first + step * index) else first + step * index
    rotate(at.rf, off(cx, cy)) {
      if (outside) {
        rotate(180f.rf, off(cx, cy - radius)) {
          centredText(glyph.toString(), cx, cy - radius, paint)
        }
      } else {
        centredText(glyph.toString(), cx, cy - radius, paint)
      }
    }
  }
}

/** Half a capital's height, as a fraction of the font size. */
private const val CAP_CENTRE = 0.35f

/** 1 when [value] is the whole number [k], else 0: arithmetic, so it composes into sums. */
internal fun eq(value: RemoteFloat, k: Float): RemoteFloat = abs(value - k).min(1f) * -1f + 1f

/** Bit [bit] of the whole number [value], 0 or 1. */
internal fun bit(value: RemoteFloat, bit: Int): RemoteFloat =
  floor(value / (1 shl bit).toFloat()) % 2f

/** Whether the ambient flag is set, as a boolean a draw can be conditioned on. */
internal fun ambient() = WatchFaceAmbient.isAmbient().isGreaterThan(0.5f.rf)

internal fun interactive() = WatchFaceAmbient.isAmbient().isLessThan(0.5f.rf)
