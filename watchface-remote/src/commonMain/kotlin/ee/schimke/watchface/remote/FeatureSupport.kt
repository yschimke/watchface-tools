@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import ee.schimke.composeai.rccreation.compose.layout.RemoteCornerRadius
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.path.RemotePath
import ee.schimke.composeai.rccreation.compose.shaders.RemoteShaderBrush
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.RemotePaintingStyle
import ee.schimke.composeai.rccreation.compose.state.RemoteStrokeCap
import ee.schimke.composeai.rccreation.compose.state.abs
import ee.schimke.composeai.rccreation.compose.state.floor
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.text.RemoteTypeface
import kotlin.math.PI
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
  (color and 0x00FFFFFFL) or ((alpha.toLong() and 0xFF) shl 24)

/** [color] darkened (factor < 1) or lightened (factor > 1), keeping its alpha. */
internal fun shade(color: Long, factor: Float): Long {
  fun channel(shift: Int) =
    ((((color shr shift) and 0xFF).toFloat() * factor).toInt().coerceIn(0, 255)).toLong() shl shift
  return (color and 0xFF000000L) or channel(16) or channel(8) or channel(0)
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

/** 1 when [value] is the whole number [k], else 0: arithmetic, so it composes into sums. */
internal fun eq(value: RemoteFloat, k: Float): RemoteFloat = abs(value - k).min(1f) * -1f + 1f

/** Bit [bit] of the whole number [value], 0 or 1. */
internal fun bit(value: RemoteFloat, bit: Int): RemoteFloat =
  floor(value / (1 shl bit).toFloat()) % 2f

/** Whether the ambient flag is set, as a boolean a draw can be conditioned on. */
internal fun ambient() = WatchFaceAmbient.isAmbient().isGreaterThan(0.5f.rf)

internal fun interactive() = WatchFaceAmbient.isAmbient().isLessThan(0.5f.rf)
