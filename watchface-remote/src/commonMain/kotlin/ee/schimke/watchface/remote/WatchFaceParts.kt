@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemotePaintingStyle
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs

/** The shapes of WFF's `<PartDraw>`. */
public enum class WatchFaceShape {
  ELLIPSE,
  RECTANGLE,
  ROUND_RECTANGLE,
  ARC,
  LINE,
}

/** A `<Fill>` or `<Stroke>` of a shape: a colour and, for a stroke, its width and round cap. */
public data class WatchFacePaint(
  val color: Long,
  val strokeWidth: Float = 0f,
  val roundCap: Boolean = false,
) {
  public companion object {
    public fun fill(color: Long): WatchFacePaint = WatchFacePaint(color)

    public fun stroke(color: Long, width: Float, roundCap: Boolean = false): WatchFacePaint =
      WatchFacePaint(color, width.coerceAtLeast(0.01f), roundCap)
  }
}

/**
 * WFF's `<PartDraw>` with one shape: [shape] in the box ([x], [y], [width], [height]) of face
 * pixels, filled with [fill] and then outlined with [stroke], either optional.
 *
 * [cornerRadiusX] / [cornerRadiusY] are a `<RoundRectangle>`'s; [startAngle] / [endAngle] an
 * `<Arc>`'s, in WFF's degrees (0 at twelve o'clock, clockwise); a `<Line>` runs from ([startX],
 * [startY]) to ([endX], [endY]) inside the box.
 */
@Composable
@RemoteComposable
public fun WatchFacePartDraw(
  shape: WatchFaceShape,
  x: Float,
  y: Float,
  width: Float,
  height: Float,
  fill: WatchFacePaint? = null,
  stroke: WatchFacePaint? = null,
  cornerRadiusX: Float = 0f,
  cornerRadiusY: Float = cornerRadiusX,
  startAngle: Float = 0f,
  endAngle: Float = 360f,
  startX: Float = 0f,
  startY: Float = 0f,
  endX: Float = width,
  endY: Float = height,
  sweep: RemoteFloat? = null,
) {
  WatchFaceCanvas {
    for (paint in listOfNotNull(fill, stroke)) {
      drawShape(
        shape,
        x,
        y,
        width,
        height,
        paint,
        cornerRadiusX,
        cornerRadiusY,
        startAngle,
        sweep ?: (endAngle - startAngle).rf,
        startX,
        startY,
        endX,
        endY,
      )
    }
  }
}

internal fun RemoteDrawScope.drawShape(
  shape: WatchFaceShape,
  x: Float,
  y: Float,
  width: Float,
  height: Float,
  watchPaint: WatchFacePaint,
  cornerRadiusX: Float,
  cornerRadiusY: Float,
  startAngle: Float,
  sweep: RemoteFloat,
  startX: Float,
  startY: Float,
  endX: Float,
  endY: Float,
) {
  val stroked = watchPaint.strokeWidth > 0f || shape == WatchFaceShape.LINE
  val p =
    paint(watchPaint.color) {
      if (stroked) {
        style = RemotePaintingStyle.Stroke
        strokeWidth = watchPaint.strokeWidth.coerceAtLeast(1f).rf
        if (watchPaint.roundCap) {
          strokeCap = ee.schimke.composeai.rccreation.compose.state.RemoteStrokeCap.Round
        }
      } else {
        style = RemotePaintingStyle.Fill
      }
    }
  // WFF strokes sit inside the bounds: inset by half the stroke so an outlined circle the size of
  // the face is not clipped by it.
  val inset = if (stroked && shape != WatchFaceShape.LINE) watchPaint.strokeWidth / 2f else 0f
  val topLeft = RemoteOffset((x + inset).rf, (y + inset).rf)
  val size = RemoteSize((width - 2 * inset).rf, (height - 2 * inset).rf)
  when (shape) {
    WatchFaceShape.ELLIPSE -> drawOval(p, topLeft, size)
    WatchFaceShape.RECTANGLE -> drawRect(p, topLeft, size)
    WatchFaceShape.ROUND_RECTANGLE ->
      drawRoundRect(p, topLeft, size, RemoteOffset(cornerRadiusX.rf, cornerRadiusY.rf))
    // WFF measures from twelve o'clock, Canvas from three.
    WatchFaceShape.ARC -> drawArc(p, (startAngle - 90f).rf, sweep, false, topLeft, size)
    WatchFaceShape.LINE ->
      drawLine(
        p,
        RemoteOffset((x + startX).rf, (y + startY).rf),
        RemoteOffset((x + endX).rf, (y + endY).rf),
      )
  }
}

/** Horizontal alignment of a `<PartText>` / `<TimeText>` in its box. */
public enum class WatchFaceTextAlign {
  START,
  CENTER,
  END,
}

/**
 * WFF's `<PartText>` (and the drawing of a `<TimeText>`): [text] centred vertically in the box
 * ([x], [y], [width], [height]), aligned by [align], [fontSize] face pixels high in [color].
 */
@Composable
@RemoteComposable
public fun WatchFaceText(
  text: RemoteString,
  x: Float,
  y: Float,
  width: Float,
  height: Float,
  fontSize: Float = 24f,
  color: Long = 0xFFFFFFFF,
  align: WatchFaceTextAlign = WatchFaceTextAlign.CENTER,
) {
  WatchFaceCanvas { drawBoxText(text, x, y, width, height, fontSize, color, align) }
}

/** [WatchFaceText] with plain text. */
@Composable
@RemoteComposable
public fun WatchFaceText(
  text: String,
  x: Float,
  y: Float,
  width: Float,
  height: Float,
  fontSize: Float = 24f,
  color: Long = 0xFFFFFFFF,
  align: WatchFaceTextAlign = WatchFaceTextAlign.CENTER,
) {
  WatchFaceText(text.rs, x, y, width, height, fontSize, color, align)
}

internal fun RemoteDrawScope.drawBoxText(
  text: RemoteString,
  x: Float,
  y: Float,
  width: Float,
  height: Float,
  fontSize: Float,
  color: Long,
  align: WatchFaceTextAlign,
) {
  val p = paint(color) { textSize = fontSize.rf }
  val (anchorX, panX) =
    when (align) {
      WatchFaceTextAlign.START -> x to 1f
      WatchFaceTextAlign.CENTER -> x + width / 2f to 0f
      WatchFaceTextAlign.END -> x + width to -1f
    }
  drawAnchoredText(text, anchorX.rf, (y + height / 2f).rf, p, panX.rf, 0f.rf)
}

/** WFF's `<TimeText format>`: the time in [format] (see [WatchFaceTime.format]) as a part text. */
@Composable
@RemoteComposable
public fun WatchFaceTimeText(
  format: String,
  x: Float,
  y: Float,
  width: Float,
  height: Float,
  fontSize: Float = 64f,
  color: Long = 0xFFFFFFFF,
  align: WatchFaceTextAlign = WatchFaceTextAlign.CENTER,
) {
  WatchFaceText(WatchFaceTime.format(format), x, y, width, height, fontSize, color, align)
}

/** Which clock value a [WatchFaceClockHand] follows. */
public enum class WatchFaceHand {
  HOUR,
  MINUTE,
  SECOND,

  /** A second hand that sweeps smoothly rather than ticking. */
  SECOND_SWEEP;

  public fun angle(): RemoteFloat =
    when (this) {
      HOUR -> WatchFaceTime.hourAngle()
      MINUTE -> WatchFaceTime.minuteAngle()
      SECOND -> WatchFaceTime.secondAngleTicking()
      SECOND_SWEEP -> WatchFaceTime.secondAngleSweep()
    }
}

/**
 * WFF's `<ClockHand>`, drawn rather than a bitmap: a rounded bar in the box ([x], [y], [width],
 * [height]) as it stands at twelve o'clock, turned by [hand] around ([pivotX], [pivotY]) of the
 * [WatchFaceAnalogClock] it sits in (the face's centre by default).
 */
@Composable
@RemoteComposable
public fun WatchFaceClockHand(
  hand: WatchFaceHand,
  x: Float,
  y: Float,
  width: Float,
  height: Float,
  color: Long = 0xFFFFFFFF,
  cornerRadius: Float = width / 2f,
  pivotX: Float = 0.5f,
  pivotY: Float = 0.5f,
  hiddenInAmbient: Boolean = hand == WatchFaceHand.SECOND || hand == WatchFaceHand.SECOND_SWEEP,
) {
  WatchFaceGroup(
    rotation = hand.angle(),
    pivotX = pivotX,
    pivotY = pivotY,
    hiddenInAmbient = hiddenInAmbient,
  ) {
    WatchFacePartDraw(
      WatchFaceShape.ROUND_RECTANGLE,
      x,
      y,
      width,
      height,
      fill = WatchFacePaint.fill(color),
      cornerRadiusX = cornerRadius,
    )
  }
}

/** WFF's `<AnalogClock>`: a group whose hands turn around its centre. */
@Composable
@RemoteComposable
public fun WatchFaceAnalogClock(
  x: Float = 0f,
  y: Float = 0f,
  width: Float = Float.NaN,
  height: Float = Float.NaN,
  content: @Composable @RemoteComposable () -> Unit,
) {
  WatchFaceGroup(x = x, y = y, width = width, height = height, content = content)
}

/** WFF's `<DigitalClock>`: a group of [WatchFaceTimeText]s. */
@Composable
@RemoteComposable
public fun WatchFaceDigitalClock(
  x: Float = 0f,
  y: Float = 0f,
  width: Float = Float.NaN,
  height: Float = Float.NaN,
  content: @Composable @RemoteComposable () -> Unit,
) {
  WatchFaceGroup(x = x, y = y, width = width, height = height, content = content)
}

/**
 * WFF's `<ComplicationSlot>` as Remote Compose shows it: a rounded box with the complication's
 * text, which a host supplies as the named string `watchface.complication.<slotId>.text` (Remote
 * Compose has no complication data source of its own; [placeholder] is shown until the host sets
 * it).
 */
@Composable
@RemoteComposable
public fun WatchFaceComplicationSlot(
  slotId: Int,
  x: Float,
  y: Float,
  width: Float,
  height: Float,
  placeholder: String = "--",
  backgroundColor: Long? = 0x26FFFFFF,
  cornerRadius: Float = height / 2f,
  textColor: Long = 0xFFFFFFFF,
  fontSize: Float = height / 2f,
) {
  val text = RemoteString.createNamedRemoteString(complicationTextName(slotId), placeholder)
  WatchFaceCanvas {
    if (backgroundColor != null) {
      drawRoundRect(
        paint(backgroundColor),
        RemoteOffset(x.rf, y.rf),
        RemoteSize(width.rf, height.rf),
        RemoteOffset(cornerRadius.rf, cornerRadius.rf),
      )
    }
    drawBoxText(text, x, y, width, height, fontSize, textColor, WatchFaceTextAlign.CENTER)
  }
}

/** The named string a host sets to fill complication [slotId]'s text. */
public fun complicationTextName(slotId: Int): String = "watchface.complication.$slotId.text"
