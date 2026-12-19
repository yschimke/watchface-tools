@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemotePaintingStyle
import ee.schimke.composeai.rccreation.compose.state.RemoteStrokeCap
import ee.schimke.composeai.rccreation.compose.state.clamp
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs

// Components the Watch Face Format has no element for. A face that uses one runs on Remote Compose
// only: the WFF exporter refuses it by name rather than approximating it.

/**
 * A ring that fills clockwise from [startAngle] (WFF degrees, 0 at twelve o'clock) as [progress]
 * goes from 0 to 1: any expression — a named value the host sets, a step count over a goal, or one
 * of [WatchFaceTime]'s fractions. WFF needs a `<Transform>` per arc and cannot round the cap of a
 * moving end; this is one expression.
 */
@Composable
@RemoteComposable
public fun RemoteProgressRing(
  progress: RemoteFloat,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 200f,
  strokeWidth: Float = 12f,
  color: Long = 0xFF4FC3F7,
  trackColor: Long? = 0x33FFFFFF,
  startAngle: Float = 0f,
) {
  WatchFaceCanvas {
    val topLeft = RemoteOffset((centerX - radius).rf, (centerY - radius).rf)
    val size = RemoteSize((radius * 2).rf, (radius * 2).rf)
    if (trackColor != null) {
      drawOval(ringPaint(trackColor, strokeWidth), topLeft, size)
    }
    drawArc(
      ringPaint(color, strokeWidth),
      (startAngle - 90f).rf,
      clamp(progress, 0f, 1f) * 360f,
      false,
      topLeft,
      size,
    )
  }
}

/** A [RemoteProgressRing] of the day: midnight empty, full at the next. */
@Composable
@RemoteComposable
public fun RemoteDayProgressRing(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 200f,
  strokeWidth: Float = 8f,
  color: Long = 0xFFFFA726,
  trackColor: Long? = 0x22FFFFFF,
) {
  RemoteProgressRing(
    WatchFaceTime.dayFraction(),
    centerX,
    centerY,
    radius,
    strokeWidth,
    color,
    trackColor,
  )
}

/**
 * A trail behind the second hand: an arc that grows smoothly from twelve o'clock through the
 * minute, at frame rate, and starts again. In WFF a sweep needs `[SECOND_MILLISECOND]` on a
 * transform per element; here it is one arc.
 */
@Composable
@RemoteComposable
public fun RemoteSecondsTrail(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 214f,
  strokeWidth: Float = 6f,
  color: Long = 0xFFFF5252,
) {
  WatchFaceGroup(hiddenInAmbient = true) {
    RemoteProgressRing(
      WatchFaceTime.minuteFraction(),
      centerX,
      centerY,
      radius,
      strokeWidth,
      color,
      trackColor = null,
    )
  }
}

/**
 * [count] ticks round a circle from one loop, every [majorEvery]th longer and in [majorColor]. WFF
 * spells each tick as its own rotated `<Group>`; a 60-tick ring is sixty elements there.
 */
@Composable
@RemoteComposable
public fun RemoteTickRing(
  count: Int = 60,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 215f,
  length: Float = 10f,
  width: Float = 3f,
  color: Long = 0x99FFFFFF,
  majorEvery: Int = 5,
  majorLength: Float = 24f,
  majorWidth: Float = 6f,
  majorColor: Long = 0xFFFFFFFF,
) {
  require(count > 0) { "a tick ring needs at least one tick" }
  WatchFaceCanvas {
    for (i in 0 until count) {
      val major = majorEvery > 0 && i % majorEvery == 0
      val tickLength = if (major) majorLength else length
      val p =
        paint(if (major) majorColor else color) {
          style = RemotePaintingStyle.Stroke
          strokeWidth = (if (major) majorWidth else width).rf
          strokeCap = RemoteStrokeCap.Round
        }
      rotate((360f * i / count).rf, RemoteOffset(centerX.rf, centerY.rf)) {
        drawLine(
          p,
          RemoteOffset(centerX.rf, (centerY - radius).rf),
          RemoteOffset(centerX.rf, (centerY - radius + tickLength).rf),
        )
      }
    }
  }
}

/**
 * Text bent round a circle of [radius] about ([centerX], [centerY]), centred on [angle] (WFF
 * degrees, 0 at twelve o'clock), each glyph turned to the tangent. WFF has no curved text before
 * format version 4, and then only a fixed `<TextCircular>`. Glyphs are spaced by an estimated
 * advance of [fontSize] x [advance]; [outside] reads the text from outside the ring, bottom-up.
 *
 * With a [source], the text is live instead: a slot's `complication.<slot>.text` or `.title`, or
 * anything [RemoteValueText] shows (`words`, `steps`, `hour24@+5:30`, a value the host sets), laid
 * along the circle with its measured glyph advances.
 */
@Composable
@RemoteComposable
public fun RemoteCurvedText(
  text: String,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 190f,
  angle: Float = 0f,
  fontSize: Float = 24f,
  color: Long = 0xFFFFFFFF,
  outside: Boolean = false,
  advance: Float = 0.62f,
  source: String = "",
  family: String = "",
) {
  if (source.isNotBlank()) {
    val live = valueText(source.trim(), 0)
    val width = measuredTextWidth(live, fontSize.rf)
    WatchFaceCanvas {
      val p = textPaint(color, fontSize, family)
      // Glyphs centred on the radius, as the fixed text's are: the baseline half a glyph inward
      // when they stand outward, half a glyph outward when they hang inward.
      val baseline =
        if (outside) radius + fontSize * GLYPH_MIDDLE else radius - fontSize * GLYPH_MIDDLE
      drawTextAlongCircle(
        live,
        centerX,
        centerY,
        baseline,
        angle.rf,
        width,
        WatchFaceTextAlign.CENTER,
        clockwise = !outside,
        paint = p,
      )
    }
    return
  }
  if (text.isEmpty()) return
  WatchFaceCanvas {
    val p = textPaint(color, fontSize, family)
    val stepDegrees = (fontSize * advance / radius) * (180f / kotlin.math.PI.toFloat())
    val first = angle - stepDegrees * (text.length - 1) / 2f
    text.forEachIndexed { index, glyph ->
      if (glyph == ' ') return@forEachIndexed
      val at =
        if (outside) angle * 2 - (first + stepDegrees * index) else first + stepDegrees * index
      rotate(at.rf, RemoteOffset(centerX.rf, centerY.rf)) {
        if (outside) {
          rotate(180f.rf, RemoteOffset(centerX.rf, (centerY - radius).rf)) {
            drawAnchoredText(glyph.toString().rs, centerX.rf, (centerY - radius).rf, p)
          }
        } else {
          drawAnchoredText(glyph.toString().rs, centerX.rf, (centerY - radius).rf, p)
        }
      }
    }
  }
}

/**
 * The time in another zone: [WatchFaceTime]'s hour shifted by [offsetHours] from the device's,
 * written `HH:mm` with [label] before it. WFF only has the device's own zone.
 */
@Composable
@RemoteComposable
public fun RemoteWorldClock(
  label: String,
  offsetHours: Float,
  x: Float,
  y: Float,
  width: Float,
  height: Float,
  fontSize: Float = 28f,
  color: Long = 0xFFFFFFFF,
) {
  val minutes = (WatchFaceTime.minuteOfDay() + offsetHours * 60f + 1440f) % 1440f
  val hours = ee.schimke.composeai.rccreation.compose.state.floor(minutes / 60f)
  val text =
    "$label ".rs +
      hours.toRemoteStringWithPadding(2, 0, PAD_TWO) +
      ":".rs +
      (minutes % 60f).toRemoteStringWithPadding(2, 0, PAD_TWO)
  WatchFaceText(text, x, y, width, height, fontSize, color)
}

/** A glyph's middle above its baseline, as a fraction of the font size. */
private const val GLYPH_MIDDLE = 0.35f

private const val PAD_TWO: Int =
  ee.schimke.composeai.rccreation.common.TextFromFloat.PAD_PRE_ZERO or
    ee.schimke.composeai.rccreation.common.TextFromFloat.PAD_AFTER_NONE

private fun ringPaint(color: Long, width: Float) =
  paint(color) {
    style = RemotePaintingStyle.Stroke
    strokeWidth = width.rf
    strokeCap = RemoteStrokeCap.Round
  }
