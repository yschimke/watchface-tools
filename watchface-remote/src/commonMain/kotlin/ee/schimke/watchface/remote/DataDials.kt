@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.rf

// Smartwatch dials driven by data the host sets (WatchFaceData): activity rings and the day's
// light. WFF can show such data only as a complication's text or ranged value.

/** One ring of [RemoteActivityRings]: its progress (0–1) and colour. */
public data class ActivityRing(val progress: RemoteFloat, val color: Long)

/** Steps, active minutes and calories against their goals, as [WatchFaceData] provides them. */
public fun defaultActivityRings(): List<ActivityRing> =
  listOf(
    ActivityRing(WatchFaceData.caloriesFraction(), 0xFFFF2D55),
    ActivityRing(WatchFaceData.activeMinutesFraction(), 0xFF9BF00B),
    ActivityRing(WatchFaceData.stepsFraction(), 0xFF1AD3FB),
  )

/**
 * Concentric activity rings, outermost first: each a track and a fill with a round moving cap,
 * [strokeWidth] wide and [gap] apart.
 */
@Composable
@RemoteComposable
public fun RemoteActivityRings(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 80f,
  strokeWidth: Float = 16f,
  gap: Float = 4f,
  rings: List<ActivityRing> = defaultActivityRings(),
) {
  rings.forEachIndexed { i, ring ->
    RemoteProgressRing(
      ring.progress,
      centerX,
      centerY,
      radius - i * (strokeWidth + gap),
      strokeWidth,
      ring.color,
      withAlpha(ring.color, 0x40),
    )
  }
}

/**
 * The day's light on a 24-hour disc, noon at the top: daylight from [sunrise] to [sunset] (minutes
 * after midnight; the host's values by default), night around it, and the sun where it is now.
 */
@Composable
@RemoteComposable
public fun RemoteDaylightDial(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = 300f,
  radius: Float = 56f,
  sunrise: RemoteFloat = WatchFaceData.sunrise(),
  sunset: RemoteFloat = WatchFaceData.sunset(),
  dayColor: Long = 0xFF5EA8E0,
  nightColor: Long = 0xFF16204A,
  sunColor: Long = 0xFFFFD54F,
  markColor: Long = 0xFFE0E0E0,
) {
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    drawCircle(fill(nightColor), radius.rf, center)
    // Minute m sits at m / 4 + 180 WFF degrees (noon up), canvas m / 4 + 90.
    drawArc(
      fill(dayColor),
      sunrise * 0.25f + 90f,
      (sunset - sunrise) * 0.25f,
      true,
      off(centerX - radius, centerY - radius),
      sz(radius * 2, radius * 2),
    )
    for (hour in 0 until 24) {
      rotate((hour * 15f + 180f).rf, center) {
        drawLine(
          stroke(markColor, if (hour % 6 == 0) 2f else 1f, round = false),
          off(centerX, centerY - radius),
          off(centerX, centerY - radius + if (hour % 6 == 0) 8f else 4f),
        )
      }
    }
    val p = textPaint(markColor, radius * 0.2f)
    for ((hour, label) in listOf(0 to "0", 6 to "6", 12 to "12", 18 to "18")) {
      val (x, y) = polar(centerX, centerY, radius * 0.7f, hour * 15f + 180f)
      centredText(label, x, y, p)
    }
    rotate(WatchFaceTime.minuteOfDay() * 0.25f + 180f, center) {
      drawLine(stroke(sunColor, 1.6f), center, off(centerX, centerY - radius * 0.78f))
      drawCircle(fill(sunColor), (radius * 0.12f).rf, off(centerX, centerY - radius * 0.86f))
    }
    drawCircle(stroke(markColor, 2f), radius.rf, center)
  }
}
