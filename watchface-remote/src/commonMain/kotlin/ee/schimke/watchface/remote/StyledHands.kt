@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.path.RemotePath
import ee.schimke.composeai.rccreation.compose.shaders.RemoteBrush
import ee.schimke.composeai.rccreation.compose.shaders.radialGradient
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.rf

// Hands with a watchmaker's shapes. WFF's <HourHand> is a bitmap, or a rectangle; these are vector
// paths, faceted where a real hand is, casting a shadow on the dial.

/** The shape of an hour and minute hand pair. */
public enum class HandStyle {
  /** A faceted diamond blade: one half lit, the other shaded. */
  DAUPHINE,

  /** A long tapering blade. */
  SWORD,

  /** A straight bar with round ends. */
  BATON,

  /** A slim leaf (feuille) swelling from the pivot to a point. */
  LEAF,

  /** A shaft with an arrowhead: pilot and tool watches. */
  ARROW,

  /** An outlined sword with a lume inlay. */
  SKELETON,
}

/** The shape of a second hand. */
public enum class SecondHandStyle {
  NEEDLE,

  /** A disc near the tip: the station-clock signal. */
  LOLLIPOP,

  /** A ring on the tail balancing the hand. */
  COUNTERWEIGHT,

  /** A needle with an arrow tip. */
  ARROW,
}

/**
 * An hour and a minute hand of [style] turning about ([centerX], [centerY]) with the time. A
 * [shadow] is cast down and to the right, as from a light above the wearer.
 */
@Composable
@RemoteComposable
public fun RemoteStyledHands(
  style: HandStyle = HandStyle.DAUPHINE,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  hourLength: Float = 118f,
  minuteLength: Float = 178f,
  width: Float = 16f,
  color: Long = 0xFFE6E6E6,
  lumeColor: Long = 0xFFDCEFD4,
  shadow: Boolean = true,
) {
  WatchFaceCanvas {
    fun hand(angle: RemoteFloat, length: Float, w: Float) {
      if (shadow) {
        translate(3f.rf, 6f.rf) {
          rotate(angle, off(centerX, centerY)) {
            drawHand(style, centerX, centerY, length, w, 0x55000000, 0x55000000, 0x55000000)
          }
        }
      }
      rotate(angle, off(centerX, centerY)) {
        drawHand(style, centerX, centerY, length, w, color, shade(color, 0.62f), lumeColor)
      }
    }
    hand(WatchFaceTime.hourAngle(), hourLength, width * 1.15f)
    hand(WatchFaceTime.minuteAngle(), minuteLength, width)
  }
}

/** A hand pointing up from the pivot ([cx], [cy]). */
internal fun RemoteDrawScope.drawHand(
  style: HandStyle,
  cx: Float,
  cy: Float,
  length: Float,
  width: Float,
  color: Long,
  facet: Long,
  lume: Long,
) {
  val half = width / 2f
  val tip = cy - length
  when (style) {
    HandStyle.DAUPHINE -> {
      val tail = cy + width * 1.1f
      drawPath(polygon(cx, tip, cx - half, cy, cx, tail), fill(color))
      drawPath(polygon(cx, tip, cx + half, cy, cx, tail), fill(facet))
    }
    HandStyle.SWORD,
    HandStyle.SKELETON -> {
      val sword =
        polygon(
          cx - half * 0.8f,
          cy + width,
          cx - half,
          cy - length * 0.8f,
          cx,
          tip,
          cx + half,
          cy - length * 0.8f,
          cx + half * 0.8f,
          cy + width,
        )
      if (style == HandStyle.SWORD) {
        drawPath(sword, fill(color))
      } else {
        drawPath(
          polygon(
            cx - half * 0.4f,
            cy - length * 0.25f,
            cx - half * 0.55f,
            cy - length * 0.78f,
            cx,
            tip + width,
            cx + half * 0.55f,
            cy - length * 0.78f,
            cx + half * 0.4f,
            cy - length * 0.25f,
          ),
          fill(lume),
        )
        drawPath(sword, stroke(color, 2.6f))
      }
    }
    HandStyle.BATON ->
      drawRoundRect(
        fill(color),
        off(cx - half * 0.7f, tip),
        sz(width * 0.7f, length + width),
        corner(half * 0.7f, half * 0.7f),
      )
    HandStyle.LEAF -> {
      val leaf =
        RemotePath().apply {
          moveTo(cx, cy + width * 0.8f)
          cubicTo(
            cx - width * 0.9f,
            cy - length * 0.25f,
            cx - width * 0.55f,
            cy - length * 0.8f,
            cx,
            tip,
          )
          cubicTo(
            cx + width * 0.55f,
            cy - length * 0.8f,
            cx + width * 0.9f,
            cy - length * 0.25f,
            cx,
            cy + width * 0.8f,
          )
          close()
        }
      drawPath(leaf, fill(color))
      drawLine(stroke(facet, 1f), off(cx, cy), off(cx, tip + 4f))
    }
    HandStyle.ARROW -> {
      val headBase = cy - length * 0.7f
      drawRoundRect(
        fill(color),
        off(cx - half * 0.4f, headBase),
        sz(
          width * 0.4f,
          length * 0.7f + width,
        ),
        corner(2f, 2f),
      )
      drawPath(
        polygon(
          cx - width * 0.8f,
          headBase + width * 0.3f,
          cx,
          tip,
          cx + width * 0.8f,
          headBase + width * 0.3f,
        ),
        fill(color),
      )
      drawPath(
        polygon(
          cx - width * 0.45f,
          headBase,
          cx,
          tip + width * 0.9f,
          cx + width * 0.45f,
          headBase,
        ),
        fill(lume),
      )
    }
  }
}

/**
 * A second hand of [style] that sweeps at frame rate ([sweep]) or ticks, with a [tail] behind the
 * pivot. Hidden in ambient, where a face updates once a minute.
 */
@Composable
@RemoteComposable
public fun RemoteStyledSecondsHand(
  style: SecondHandStyle = SecondHandStyle.NEEDLE,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  length: Float = 196f,
  tail: Float = 48f,
  width: Float = 3f,
  color: Long = 0xFFE53935,
  sweep: Boolean = true,
) {
  WatchFaceGroup(hiddenInAmbient = true) {
    WatchFaceCanvas {
      val angle =
        if (sweep) WatchFaceTime.secondAngleSweep() else WatchFaceTime.secondAngleTicking()
      rotate(angle, off(centerX, centerY)) {
        val p = stroke(color, width)
        drawLine(p, off(centerX, centerY + tail), off(centerX, centerY - length))
        when (style) {
          SecondHandStyle.NEEDLE -> Unit
          SecondHandStyle.LOLLIPOP ->
            drawCircle(fill(color), (width * 4f).rf, off(centerX, centerY - length * 0.74f))
          SecondHandStyle.COUNTERWEIGHT -> {
            drawCircle(
              stroke(color, width * 1.4f),
              (width * 2.6f).rf,
              off(centerX, centerY + tail * 0.7f),
            )
          }
          SecondHandStyle.ARROW ->
            drawPath(
              polygon(
                centerX - width * 2.4f,
                centerY - length + width * 7f,
                centerX,
                centerY - length - 2f,
                centerX + width * 2.4f,
                centerY - length + width * 7f,
              ),
              fill(color),
            )
        }
        drawCircle(fill(color), (width * 2f).rf, off(centerX, centerY))
      }
    }
  }
}

/** The cap over the hands' pivot: a polished boss with an optional [jewel] at its centre. */
@Composable
@RemoteComposable
public fun RemoteHandCap(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 10f,
  color: Long = 0xFFCFCFCF,
  jewel: Long? = 0xFF9E1B1B,
) {
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    drawCircle(
      brushed(
        RemoteBrush.radialGradient(
          colors(shade(color, 1.3f), color, shade(color, 0.5f)),
          off(centerX - radius * 0.35f, centerY - radius * 0.35f),
          (radius * 1.4f).rf,
        ),
      ),
      radius.rf,
      center,
    )
    if (jewel != null) {
      drawCircle(fill(jewel), (radius * 0.38f).rf, center)
      drawCircle(
        fill(0xAAFFFFFF),
        (radius * 0.12f).rf,
        off(centerX - radius * 0.12f, centerY - radius * 0.12f),
      )
    }
  }
}
