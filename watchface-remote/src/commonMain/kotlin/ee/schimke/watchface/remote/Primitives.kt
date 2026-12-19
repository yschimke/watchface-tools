@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.common.ImageScaling
import ee.schimke.composeai.rccreation.common.TextFromFloat
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.RemotePaintingStyle
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.RemoteStrokeCap
import ee.schimke.composeai.rccreation.compose.state.clamp
import ee.schimke.composeai.rccreation.compose.state.max
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs
import kotlin.math.abs

// The primitives: small drawings that know nothing of any one watch, each bound to a value from
// WatchFaceData.source — the time, the wearer's data, a complication slot — so a face is built by
// combining them. A power reserve is an arc gauge, a scale and a pointer; a GMT bezel is a sector,
// a scale and labels; a ranged-value complication is an arc bound to its slot.
//
// Angles are WFF degrees: 0 at twelve o'clock, clockwise. A sweep may be negative, to run
// anticlockwise, and less than 360, for a retrograde or a gauge.

/** The mark a [RemoteScale] draws at each division. */
public enum class ScaleMark {
  /** A radial line, [length] long inward from the radius. */
  LINE,

  /** A dot of diameter [width] at the radius. */
  DOT,

  /** A triangle pointing at the centre, [length] tall and [width] wide. */
  TRIANGLE,
}

/** How [RemoteScaleLabels] turns its labels. */
public enum class LabelOrientation {
  /** Every label reads level, as numerals on a dial. */
  UPRIGHT,

  /** Every label turns with its angle, its top to the rim, as on a bezel. */
  RADIAL,
}

/** Which image of a complication slot [RemoteSlotImage] draws. */
public enum class SlotImageKind(internal val field: String) {
  /** The icon of a text, ranged or goal complication, or a monochromatic-image one. */
  MONOCHROMATIC(WatchFaceComplicationData.MONOCHROMATIC_IMAGE),
  SMALL(WatchFaceComplicationData.SMALL_IMAGE),
  PHOTO(WatchFaceComplicationData.PHOTO_IMAGE),
}

/**
 * An arc that fills from [startAngle] through [sweepAngle] as [value] goes from 0 to 1, over a
 * [trackColor] track: a progress ring, a gauge, a retrograde track, a ranged-value or goal
 * complication. With [segments] above 1 it is split into that many pieces [gap] degrees apart, each
 * filling in turn — a segmented battery or step bar.
 */
@Composable
@RemoteComposable
public fun RemoteArc(
  value: RemoteFloat,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 200f,
  strokeWidth: Float = 12f,
  startAngle: Float = 0f,
  sweepAngle: Float = 360f,
  color: Long = 0xFF4FC3F7,
  trackColor: Long? = 0x33FFFFFF,
  roundCap: Boolean = true,
  segments: Int = 1,
  gap: Float = 4f,
) {
  val n = segments.coerceIn(1, 360)
  val direction = if (sweepAngle < 0f) -1f else 1f
  val whole = abs(sweepAngle).coerceAtMost(360f)
  val pieceGap = if (n > 1) gap.coerceAtLeast(0f) else 0f
  val gaps = if (n > 1 && whole >= 360f) n else n - 1
  val span = ((whole - pieceGap * gaps) / n).coerceAtLeast(0f)
  WatchFaceCanvas {
    val topLeft = off(centerX - radius, centerY - radius)
    val box = sz(radius * 2f, radius * 2f)
    for (i in 0 until n) {
      val start = startAngle + direction * i * (span + pieceGap) - 90f
      if (trackColor != null) {
        drawArc(
          stroke(trackColor, strokeWidth, roundCap),
          start.rf,
          (direction * span).rf,
          false,
          topLeft,
          box,
        )
      }
      val filled =
        if (n == 1) clamp(value, 0f, 1f) else clamp(value * n.toFloat() - i.toFloat(), 0f, 1f)
      drawArc(
        stroke(color, strokeWidth, roundCap),
        start.rf,
        filled * (direction * span),
        false,
        topLeft,
        box,
      )
    }
  }
}

/**
 * Complication [slot]'s weighted elements as one arc split by weight, each in the colour the
 * provider gives it (`WEIGHTED_ELEMENTS`): a sleep-stage or spending breakdown. Up to
 * [WatchFaceComplicationData.MAX_ELEMENTS] elements; [gap] degrees between them.
 */
@Composable
@RemoteComposable
public fun RemoteWeightedArc(
  slot: Int = 0,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 200f,
  strokeWidth: Float = 12f,
  startAngle: Float = 0f,
  sweepAngle: Float = 360f,
  gap: Float = 3f,
  trackColor: Long? = 0x22FFFFFF,
) {
  val count = WatchFaceComplicationData.MAX_ELEMENTS
  val weights = (0 until count).map { WatchFaceComplicationData.weight(slot, it) }
  val colors = (0 until count).map { WatchFaceComplicationData.color(slot, it) }
  RemoteWeightedArc(
    weights,
    colors,
    centerX,
    centerY,
    radius,
    strokeWidth,
    startAngle,
    sweepAngle,
    gap,
    trackColor,
  )
}

/** [weights] as one arc split in proportion, element i in [colors]`[i]`. */
@Composable
@RemoteComposable
public fun RemoteWeightedArc(
  weights: List<RemoteFloat>,
  colors: List<RemoteColor>,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 200f,
  strokeWidth: Float = 12f,
  startAngle: Float = 0f,
  sweepAngle: Float = 360f,
  gap: Float = 3f,
  trackColor: Long? = 0x22FFFFFF,
) {
  require(weights.size == colors.size) { "one colour per weight" }
  if (weights.isEmpty()) return
  val total = max(weights.reduce { a, b -> a + b }, 0.0001f)
  val direction = if (sweepAngle < 0f) -1f else 1f
  val whole = abs(sweepAngle).coerceAtMost(360f)
  WatchFaceCanvas {
    val topLeft = off(centerX - radius, centerY - radius)
    val box = sz(radius * 2f, radius * 2f)
    if (trackColor != null) {
      drawArc(
        stroke(trackColor, strokeWidth, round = false),
        (startAngle - 90f).rf,
        (direction * whole).rf,
        false,
        topLeft,
        box,
      )
    }
    var before: RemoteFloat = 0f.rf
    for (i in weights.indices) {
      val share = weights[i] / total
      // An element with no weight draws nothing: its sweep, less the gap, is clamped at 0.
      val sweep = max(share * whole - gap, 0f) * direction
      val start = (before / total * whole + gap / 2f) * direction + (startAngle - 90f)
      drawArc(
        RemotePaint {
          color = colors[i]
          style = RemotePaintingStyle.Stroke
          this.strokeWidth = strokeWidth.rf
          strokeCap = RemoteStrokeCap.Butt
        },
        start,
        sweep,
        false,
        topLeft,
        box,
      )
      before = before + weights[i]
    }
  }
}

/**
 * [divisions] equal divisions of an arc from [startAngle] through [sweepAngle], marked at each
 * boundary: minute tracks, hour indices, bezel and gauge scales, subdial and retrograde scales.
 * Every [majorEvery]th mark (from the first) is major. A full circle has [divisions] marks; a
 * partial arc one more, at both ends. Hours in [skip] (division numbers) are left out, for a date
 * window or a numeral. A [rotation] value (0–1, from [WatchFaceData.source]) turns the whole scale
 * by [rotationSweep] degrees per unit, anticlockwise when negative: a turning bezel or date wheel.
 */
@Composable
@RemoteComposable
public fun RemoteScale(
  divisions: Int = 60,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 215f,
  startAngle: Float = 0f,
  sweepAngle: Float = 360f,
  mark: ScaleMark = ScaleMark.LINE,
  length: Float = 10f,
  width: Float = 3f,
  color: Long = 0x99FFFFFF,
  majorEvery: Int = 5,
  majorLength: Float = 22f,
  majorWidth: Float = 6f,
  majorColor: Long = 0xFFFFFFFF,
  skip: Set<Int> = emptySet(),
  rotation: RemoteFloat? = null,
  rotationSweep: Float = 360f,
) {
  val n = divisions.coerceIn(1, 720)
  val full = abs(sweepAngle) >= 360f
  val marks = if (full) n else n + 1
  WatchFaceCanvas {
    turned(rotation, rotationSweep, centerX, centerY) {
      for (i in 0 until marks) {
        if (i in skip) continue
        val major = majorEvery > 0 && i % majorEvery == 0
        val angle = startAngle + sweepAngle * i / n
        rotate(angle.rf, off(centerX, centerY)) {
          drawMark(
            mark,
            centerX,
            centerY - radius,
            if (major) majorLength else length,
            if (major) majorWidth else width,
            if (major) majorColor else color,
          )
        }
      }
    }
  }
}

/** [draw] turned about ([cx], [cy]) by [rotation] × [sweep] degrees; as it is with no rotation. */
private fun RemoteDrawScope.turned(
  rotation: RemoteFloat?,
  sweep: Float,
  cx: Float,
  cy: Float,
  draw: RemoteDrawScope.() -> Unit,
) {
  if (rotation == null) draw() else rotate(rotation * sweep, off(cx, cy)) { draw() }
}

/** A [mark] at ([x], [top]), pointing down toward the centre. */
private fun RemoteDrawScope.drawMark(
  mark: ScaleMark,
  x: Float,
  top: Float,
  length: Float,
  width: Float,
  color: Long,
) {
  when (mark) {
    ScaleMark.LINE ->
      drawLine(stroke(color, width, round = false), off(x, top), off(x, top + length))
    ScaleMark.DOT -> drawCircle(fill(color), (width / 2f).rf, off(x, top + width / 2f))
    ScaleMark.TRIANGLE ->
      drawPath(polygon(x - width / 2f, top, x + width / 2f, top, x, top + length), fill(color))
  }
}

/**
 * [labels] (comma-separated; an empty entry is a gap) spread from [startAngle] through [sweepAngle]
 * at [radius]: dial numerals, bezel digits, gauge figures, city names. A full circle places them
 * one division apart; a partial arc puts the first and last at its ends. A [rotation] value turns
 * the whole ring by [rotationSweep] degrees per unit (anticlockwise when negative); upright labels
 * stay level as they go round, so numerals pass a fixed reading point. An upright label is pulled
 * in by its own width at three and nine o'clock, so it clears the rim as it does at twelve.
 */
@Composable
@RemoteComposable
public fun RemoteScaleLabels(
  labels: String = "12,1,2,3,4,5,6,7,8,9,10,11",
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 180f,
  startAngle: Float = 0f,
  sweepAngle: Float = 360f,
  fontSize: Float = 28f,
  color: Long = 0xFFFFFFFF,
  orientation: LabelOrientation = LabelOrientation.UPRIGHT,
  rotation: RemoteFloat? = null,
  rotationSweep: Float = 360f,
  family: String = "",
) {
  val texts = labels.split(',').map { it.trim() }
  if (texts.isEmpty()) return
  val full = abs(sweepAngle) >= 360f
  val steps = if (full) texts.size else (texts.size - 1).coerceAtLeast(1)
  WatchFaceCanvas {
    val paint = textPaint(color, fontSize, family)
    texts.forEachIndexed { i, text ->
      if (text.isEmpty()) return@forEachIndexed
      val angle = startAngle + sweepAngle * i / steps
      if (rotation != null) {
        // The ring turns; each label rides round on it, and an upright one is turned back by as
        // much about its own centre, so it reads level wherever it is.
        val turn = rotation * rotationSweep + angle
        when (orientation) {
          LabelOrientation.RADIAL ->
            rotate(turn, off(centerX, centerY)) {
              centredText(text, centerX, centerY - radius, paint)
            }
          LabelOrientation.UPRIGHT ->
            uprightRimText(text, centerX, centerY, radius, turn, paint, fontSize, family)
        }
        return@forEachIndexed
      }
      when (orientation) {
        LabelOrientation.RADIAL -> radialText(text, centerX, centerY, radius, angle, paint)
        LabelOrientation.UPRIGHT ->
          uprightRimText(text, centerX, centerY, radius, angle, paint, fontSize, family)
      }
    }
  }
}

/**
 * A hand of [style] turning about ([centerX], [centerY]) to [startAngle] + [value] × [sweepAngle]:
 * the hour, minute or seconds hand (`hour`, `minuteOfHour`, `minute` as [value]), and every other
 * pointer — power reserve, retrograde date, GMT, a subdial's, a ranged complication's. A [tail]
 * runs back past the pivot.
 */
@Composable
@RemoteComposable
public fun RemotePointer(
  value: RemoteFloat,
  style: HandStyle = HandStyle.BATON,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  length: Float = 170f,
  tail: Float = 0f,
  width: Float = 10f,
  color: Long = 0xFFE6E6E6,
  startAngle: Float = 0f,
  sweepAngle: Float = 360f,
) {
  WatchFaceCanvas {
    rotate(value * sweepAngle + startAngle, off(centerX, centerY)) {
      if (tail > 0f) {
        drawLine(
          stroke(color, (width * 0.5f).coerceAtLeast(1f)),
          off(centerX, centerY),
          off(centerX, centerY + tail),
        )
      }
      drawHand(
        style,
        centerX,
        centerY,
        length,
        width,
        color,
        shade(color, 0.62f),
        shade(color, 1.2f),
      )
    }
  }
}

/**
 * A band between [innerRadius] and [outerRadius] from [startAngle] through [sweepAngle]: a bezel
 * half, a day/night sector, a red zone on a gauge, a pie slice (an inner radius of 0).
 */
@Composable
@RemoteComposable
public fun RemoteSector(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  innerRadius: Float = 190f,
  outerRadius: Float = 222f,
  startAngle: Float = 0f,
  sweepAngle: Float = 180f,
  color: Long = 0xFF1E3A5F,
) {
  val outer = outerRadius.coerceAtLeast(0f)
  val inner = innerRadius.coerceIn(0f, outer)
  if (outer <= 0f || sweepAngle == 0f) return
  WatchFaceCanvas {
    if (inner <= 0f) {
      drawArc(
        fill(color),
        (startAngle - 90f).rf,
        sweepAngle.coerceIn(-360f, 360f).rf,
        true,
        off(centerX - outer, centerY - outer),
        sz(outer * 2f, outer * 2f),
      )
    } else {
      val mid = (inner + outer) / 2f
      drawArc(
        stroke(color, outer - inner, round = false),
        (startAngle - 90f).rf,
        sweepAngle.coerceIn(-360f, 360f).rf,
        false,
        off(centerX - mid, centerY - mid),
        sz(mid * 2f, mid * 2f),
      )
    }
  }
}

/**
 * A value as text in a box: [prefix], the number [value] reads (see [WatchFaceData.number]) with
 * [decimals] places, and [suffix] — steps, heart rate, battery, a ranged complication's value.
 * `complication.<slot>.text` or `.title` shows that slot's text instead.
 */
@Composable
@RemoteComposable
public fun RemoteValueText(
  value: String = "steps",
  x: Float = 145f,
  y: Float = 290f,
  width: Float = 160f,
  height: Float = 40f,
  fontSize: Float = 28f,
  color: Long = 0xFFFFFFFF,
  align: WatchFaceTextAlign = WatchFaceTextAlign.CENTER,
  prefix: String = "",
  suffix: String = "",
  decimals: Int = 0,
  family: String = "",
) {
  val text = valueText(value, decimals.coerceIn(0, 4))
  val shown = if (prefix.isEmpty() && suffix.isEmpty()) text else prefix.rs + text + suffix
  WatchFaceCanvas { drawBoxText(shown, x, y, width, height, fontSize, color, align, family) }
}

/** What [RemoteValueText] shows for [value]. */
internal fun valueText(value: String, decimals: Int): RemoteString {
  val zoned = WatchFaceZone.split(value.trim())
  WatchFaceWords.text(zoned?.first ?: value.trim(), zoned?.second)?.let {
    return it
  }
  WatchFaceData.complication(value.trim())?.let { (slot, field) ->
    if (field == WatchFaceComplicationData.TEXT || field == WatchFaceComplicationData.TITLE) {
      return WatchFaceComplicationData.text(slot, field)
    }
  }
  val number = WatchFaceData.number(value)
  return if (decimals == 0) {
    WatchFaceTime.digits(number, 1)
  } else {
    number.toRemoteStringWithPadding(
      WatchFaceTime.UNPADDED_WIDTH.toShort(),
      decimals.toShort(),
      TextFromFloat.PAD_PRE_NONE or TextFromFloat.PAD_AFTER_ZERO,
    )
  }
}

/**
 * Complication [slot]'s image of [kind], fitted to the box: the icon beside a short text, a small
 * image, a photo. Transparent until the provider sends one.
 */
@Composable
@RemoteComposable
public fun RemoteSlotImage(
  slot: Int = 0,
  kind: SlotImageKind = SlotImageKind.MONOCHROMATIC,
  x: Float = 205f,
  y: Float = 120f,
  width: Float = 40f,
  height: Float = 40f,
  alpha: Float = 1f,
) {
  val image = WatchFaceComplicationData.image(slot, kind.field)
  WatchFaceCanvas {
    // The paint's alpha fades the bitmap, as a WFF part's or group's alpha fades its drawing.
    remoteCanvas.drawScaledBitmap(
      image,
      0f.rf,
      0f.rf,
      image.width,
      image.height,
      x.rf,
      y.rf,
      (x + width).rf,
      (y + height).rf,
      ImageScaling.SCALE_FIT,
      1f.rf,
      null,
      paint(fade(0xFFFFFFFF, alpha.coerceIn(0f, 1f))),
    )
  }
}
