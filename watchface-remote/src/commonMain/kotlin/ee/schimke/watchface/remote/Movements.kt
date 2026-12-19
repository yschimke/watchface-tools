@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.path.RemotePath
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.sin
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The movement seen through the dial: an open-heart balance and a tourbillon. Both are motion at
// frame rate from the clock alone — a balance swinging four times a second, a cage turning once a
// minute — which WFF cannot express without a bitmap animation.

/**
 * An open-heart aperture onto a balance wheel swinging [amplitude] degrees either way at
 * [frequencyHz] (4 Hz is a 28,800 beats-an-hour movement), over its hairspring, under a bridge.
 */
@Composable
@RemoteComposable
public fun RemoteBalanceWheel(
  centerX: Float = 150f,
  centerY: Float = 290f,
  radius: Float = 40f,
  frequencyHz: Float = 4f,
  amplitude: Float = 200f,
  apertureColor: Long = 0xFF0E0E0E,
  wheelColor: Long = 0xFFD4A84A,
  steelColor: Long = 0xFFB0BEC5,
  frameColor: Long = 0xFFB8B8B8,
) {
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    val aperture = radius * 1.3f
    drawCircle(fill(apertureColor), aperture.rf, center)
    hairspring(centerX, centerY, radius, steelColor)
    balance(centerX, centerY, radius, oscillation(frequencyHz, amplitude), wheelColor)
    // The balance cock: a bridge across the aperture holding the staff.
    drawRoundRect(
      fill(steelColor),
      off(centerX - aperture, centerY - radius * 0.12f),
      sz(aperture * 0.85f, radius * 0.24f),
      corner(4f, 4f),
    )
    drawCircle(fill(0xFFB71C1C), (radius * 0.12f).rf, center)
    drawCircle(stroke(frameColor, 3f), aperture.rf, center)
  }
}

/**
 * A tourbillon: a cage turning once a minute about ([centerX], [centerY]) carrying a balance that
 * swings within it, seen through an aperture under a fixed bridge.
 */
@Composable
@RemoteComposable
public fun RemoteTourbillon(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = 320f,
  radius: Float = 52f,
  apertureColor: Long = 0xFF0E0E0E,
  cageColor: Long = 0xFFC9CFD4,
  wheelColor: Long = 0xFFD4A84A,
  frameColor: Long = 0xFFB8B8B8,
) {
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    drawCircle(fill(apertureColor), (radius * 1.12f).rf, center)
    rotate(WatchFaceTime.secondAngleSweep(), center) {
      // The cage: a ring with three arms meeting at the balance.
      drawCircle(stroke(cageColor, radius * 0.06f), (radius * 0.92f).rf, center)
      for (arm in 0 until 3) {
        rotate((arm * 120f).rf, center) {
          drawPath(
            polygon(
              centerX - radius * 0.1f,
              centerY,
              centerX - radius * 0.05f,
              centerY - radius * 0.92f,
              centerX + radius * 0.05f,
              centerY - radius * 0.92f,
              centerX + radius * 0.1f,
              centerY,
            ),
            fill(cageColor),
          )
          drawCircle(fill(0xFFB71C1C), (radius * 0.05f).rf, off(centerX, centerY - radius * 0.7f))
        }
      }
      hairspring(centerX, centerY, radius * 0.55f, cageColor)
      balance(centerX, centerY, radius * 0.55f, oscillation(3f, 220f), wheelColor)
    }
    // The fixed upper bridge.
    drawRoundRect(
      fill(cageColor),
      off(centerX - radius * 1.12f, centerY - radius * 0.08f),
      sz(radius * 0.9f, radius * 0.16f),
      corner(3f, 3f),
    )
    drawCircle(fill(cageColor), (radius * 0.14f).rf, center)
    drawCircle(stroke(frameColor, 3f), (radius * 1.12f).rf, center)
  }
}

/** amplitude × sin(2π f t), from the clock's continuous seconds. */
private fun oscillation(frequencyHz: Float, amplitude: Float): RemoteFloat =
  sin(WatchFaceTime.secondAngleSweep() / 6f * (2f * PI.toFloat() * frequencyHz)) * amplitude

/** A balance wheel turned by [angle]: rim, three spokes and timing screws. */
private fun RemoteDrawScope.balance(
  cx: Float,
  cy: Float,
  r: Float,
  angle: RemoteFloat,
  color: Long,
) {
  val center = off(cx, cy)
  rotate(angle, center) {
    drawCircle(stroke(color, r * 0.14f), (r * 0.86f).rf, center)
    for (spoke in 0 until 3) {
      rotate((spoke * 120f).rf, center) {
        drawLine(stroke(color, r * 0.08f), center, off(cx, cy - r * 0.8f))
      }
    }
    for (screw in 0 until 8) {
      val (x, y) = polar(cx, cy, r * 0.97f, screw * 45f + 22.5f)
      drawCircle(fill(shade(color, 1.2f)), (r * 0.07f).rf, off(x, y))
    }
  }
}

/** A flat hairspring: an Archimedean spiral of five turns under the wheel. */
private fun RemoteDrawScope.hairspring(cx: Float, cy: Float, r: Float, color: Long) {
  val path = RemotePath()
  val turns = 5
  val steps = turns * 48
  for (s in 0..steps) {
    val t = s.toFloat() / steps
    val a = 2f * PI.toFloat() * turns * t
    val rr = r * (0.12f + 0.5f * t)
    val x = cx + rr * sin(a)
    val y = cy - rr * cos(a)
    if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
  }
  drawPath(path, stroke(withAlpha(color, 0xAA), 0.9f))
}
