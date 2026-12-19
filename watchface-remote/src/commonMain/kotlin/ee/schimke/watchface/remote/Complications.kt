@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.shaders.RemoteBrush
import ee.schimke.composeai.rccreation.compose.shaders.verticalGradient
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.abs
import ee.schimke.composeai.rccreation.compose.state.cos
import ee.schimke.composeai.rccreation.compose.state.floor
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs
import kotlin.math.PI

// Mechanical complications: what a watch shows besides the time. Each reads the clock (or a value
// the host sets) as expressions, so it moves on the watch with no host work, which WFF can only do
// element by element, and for some (the moon, the world's time zones) not at all.

/**
 * A date window: the day of the month in a framed aperture, optionally with the weekday ([showDay])
 * and under a cyclops lens ([magnified]) that enlarges it.
 */
@Composable
@RemoteComposable
public fun RemoteDateWindow(
  x: Float = 330f,
  y: Float = 205f,
  width: Float = 52f,
  height: Float = 40f,
  showDay: Boolean = false,
  magnified: Boolean = false,
  fontSize: Float = 26f,
  textColor: Long = 0xFF111111,
  windowColor: Long = 0xFFF4F1E8,
  frameColor: Long = 0xFFB8B8B8,
) {
  WatchFaceCanvas {
    val w = if (showDay) width * 2f else width
    drawRect(fill(windowColor), off(x, y), sz(w, height))
    drawRect(stroke(frameColor, 3f, round = false), off(x, y), sz(w, height))
    val day = WatchFaceTime.digits(WatchFaceTime.dayOfMonth(), 1)
    val text = if (showDay) WatchFaceTime.dayOfWeekShort() + " ".rs + day else day
    val size = if (magnified) fontSize * 1.45f else fontSize
    drawAnchoredText(text, (x + w / 2f).rf, (y + height / 2f).rf, textPaint(textColor, size))
    if (magnified) {
      // The cyclops: a raised lens a little larger than the window, lit along its top.
      val lx = x - 7f
      val ly = y - 7f
      drawRoundRect(
        brushed(
          RemoteBrush.verticalGradient(colors(0x40FFFFFF, 0x00FFFFFF), ly.rf, (ly + height).rf),
        ),
        off(lx, ly),
        sz(w + 14f, height + 14f),
        corner(6f, 6f),
      )
      drawRoundRect(
        stroke(0x80FFFFFF, 1.5f),
        off(lx, ly),
        sz(w + 14f, height + 14f),
        corner(6f, 6f),
      )
    }
  }
}

/**
 * A pointer date: the days 1–31 round the dial and a hand with a crescent tip pointing to today.
 */
@Composable
@RemoteComposable
public fun RemotePointerDate(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 190f,
  fontSize: Float = 12f,
  color: Long = 0xFFBDBDBD,
  handColor: Long = 0xFFD32F2F,
) {
  WatchFaceCanvas {
    val p = textPaint(color, fontSize)
    for (day in 1..31) {
      radialText(day.toString(), centerX, centerY, radius, (day - 1) * 360f / 31f, p)
    }
    val angle = (WatchFaceTime.dayOfMonth() - 1f) * (360f / 31f)
    rotate(angle, off(centerX, centerY)) {
      drawLine(stroke(handColor, 2f), off(centerX, centerY), off(centerX, centerY - radius + 18f))
      drawCircle(stroke(handColor, 2.4f), 6f.rf, off(centerX, centerY - radius + 12f))
    }
  }
}

/**
 * The moon phase, computed from the date ([WatchFaceTime.moonPhase]): the lit part of the moon in a
 * starry aperture, waxing from the right and waning from the left as seen from the north.
 */
@Composable
@RemoteComposable
public fun RemoteMoonPhase(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = 310f,
  radius: Float = 30f,
  skyColor: Long = 0xFF0C1A3A,
  moonColor: Long = 0xFFF2E3AE,
  shadowColor: Long = 0xFF1D2B4C,
  frameColor: Long = 0xFFB8B8B8,
) {
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    val aperture = radius * 1.45f
    drawCircle(fill(skyColor), aperture.rf, center)
    for ((dx, dy) in STARS) {
      drawCircle(fill(0xCCFFFFFF), 1.2f.rf, off(centerX + dx * aperture, centerY + dy * aperture))
    }
    drawCircle(stroke(frameColor, 2.5f), aperture.rf, center)
    moon(centerX, centerY, radius, WatchFaceTime.moonPhase(), moonColor, shadowColor)
  }
}

private val STARS =
  listOf(
    -0.7f to -0.3f,
    -0.5f to 0.55f,
    0.62f to -0.5f,
    0.75f to 0.25f,
    0.1f to -0.82f,
    -0.15f to 0.85f,
  )

/** A moon of [radius] at [phase] (0 new, 0.5 full): a lit disc, its dark half, the terminator. */
internal fun RemoteDrawScope.moon(
  cx: Float,
  cy: Float,
  radius: Float,
  phase: RemoteFloat,
  lit: Long,
  dark: Long,
) {
  val center = off(cx, cy)
  drawCircle(fill(lit), radius.rf, center)
  // Waxing, the left half is dark; waning, the right.
  val waning = floor(phase * 2f)
  val left = waning * radius + (cx - radius)
  clipRect(left, (cy - radius).rf, left + radius, (cy + radius).rf) {
    drawCircle(fill(dark), radius.rf, center)
  }
  // The terminator, an ellipse as wide as cos(phase): dark over the lit half for a crescent, lit
  // over the dark half for a gibbous moon.
  val k = cos(phase * (2f * PI.toFloat()))
  scale(abs(k), 1f.rf, center) {
    drawConditionally(k.isGreaterThan(0f.rf)) { drawCircle(fill(dark), radius.rf, center) }
    drawConditionally(k.isLessThanOrEqualTo(0f.rf)) { drawCircle(fill(lit), radius.rf, center) }
  }
}

/**
 * A power-reserve gauge: a fan from [startAngle] through [sweepAngle] with a hand at [level] (0–1;
 * the battery by default), its low end marked in [lowColor].
 */
@Composable
@RemoteComposable
public fun RemotePowerReserve(
  centerX: Float = 150f,
  centerY: Float = 225f,
  radius: Float = 46f,
  level: RemoteFloat = WatchFaceData.batteryFraction(),
  startAngle: Float = -60f,
  sweepAngle: Float = 120f,
  color: Long = 0xFFD0D0D0,
  lowColor: Long = 0xFFE53935,
  handColor: Long = 0xFFFFFFFF,
  label: String = "RESERVE",
) {
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    for (i in 0..10) {
      val a = startAngle + sweepAngle * i / 10f
      rotate(a.rf, center) {
        drawLine(
          stroke(if (i <= 2) lowColor else color, if (i % 5 == 0) 3f else 1.6f, round = false),
          off(centerX, centerY - radius),
          off(centerX, centerY - radius + if (i % 5 == 0) 10f else 6f),
        )
      }
    }
    if (label.isNotEmpty()) {
      centredText(label, centerX, centerY + radius * 0.35f, textPaint(color, radius * 0.22f))
    }
    rotate(level * sweepAngle + startAngle, center) {
      drawLine(stroke(handColor, 2.4f), off(centerX, centerY), off(centerX, centerY - radius + 6f))
    }
    drawCircle(fill(handColor), 3.5f.rf, center)
  }
}

/**
 * A retrograde weekday: the seven days along a fan and a hand that steps across it and flies back
 * to Sunday when the week turns over.
 */
@Composable
@RemoteComposable
public fun RemoteRetrogradeDay(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = 150f,
  radius: Float = 62f,
  startAngle: Float = -60f,
  sweepAngle: Float = 120f,
  color: Long = 0xFFD0D0D0,
  handColor: Long = 0xFF4FC3F7,
) {
  WatchFaceCanvas {
    val step = sweepAngle / 6f
    val p = textPaint(color, radius * 0.2f)
    DAYS.forEachIndexed { i, day ->
      radialText(day, centerX, centerY, radius, startAngle + i * step, p)
    }
    drawArc(
      stroke(withAlpha(color, 0x66), 1.4f),
      (startAngle - 90f).rf,
      sweepAngle.rf,
      false,
      off(centerX - radius * 0.78f, centerY - radius * 0.78f),
      sz(radius * 1.56f, radius * 1.56f),
    )
    rotate((WatchFaceTime.dayOfWeek() - 1f) * step + startAngle, off(centerX, centerY)) {
      drawLine(
        stroke(handColor, 2.4f),
        off(centerX, centerY),
        off(centerX, centerY - radius * 0.82f),
      )
    }
    drawCircle(fill(handColor), 3.5f.rf, off(centerX, centerY))
  }
}

private val DAYS = listOf("SU", "MO", "TU", "WE", "TH", "FR", "SA")

/** What a sub-dial counts. */
public enum class SubdialKind {
  /** Running seconds, the small-seconds dial. */
  SMALL_SECONDS,

  /** The minutes, as on a regulator. */
  MINUTES,

  /** The hours on a 12-hour scale, as on a regulator. */
  HOURS,

  /** The hour on a 24-hour scale: day/night. */
  HOURS_24,
}

/**
 * A sub-dial ("register"): a small recessed dial with its own scale, numerals and hand, counting
 * [kind]. [snailed] engraves concentric rings into it.
 */
@Composable
@RemoteComposable
public fun RemoteSubdial(
  kind: SubdialKind = SubdialKind.SMALL_SECONDS,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = 310f,
  radius: Float = 52f,
  color: Long = 0xFF1B1B1B,
  scaleColor: Long = 0xFFD6D6D6,
  handColor: Long = 0xFFFFFFFF,
  snailed: Boolean = true,
) {
  val (ticks, majorEvery, labels) =
    when (kind) {
      SubdialKind.SMALL_SECONDS,
      SubdialKind.MINUTES -> Triple(60, 10, listOf("60", "10", "20", "30", "40", "50"))
      SubdialKind.HOURS -> Triple(12, 3, listOf("12", "3", "6", "9"))
      SubdialKind.HOURS_24 -> Triple(24, 6, listOf("24", "6", "12", "18"))
    }
  val angle: RemoteFloat =
    when (kind) {
      SubdialKind.SMALL_SECONDS -> WatchFaceTime.secondAngleTicking()
      SubdialKind.MINUTES -> WatchFaceTime.minuteAngle()
      SubdialKind.HOURS -> WatchFaceTime.hourAngle()
      SubdialKind.HOURS_24 -> WatchFaceTime.minuteOfDay() * 0.25f
    }
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    drawCircle(fill(color), radius.rf, center)
    if (snailed) {
      var r = radius * 0.2f
      while (r < radius * 0.68f) {
        drawCircle(stroke(0x18FFFFFF, 1f), r.rf, center)
        r += 2.6f
      }
    }
    drawCircle(stroke(shade(color, 0.5f), 2f), radius.rf, center)
    for (i in 0 until ticks) {
      val major = i % majorEvery == 0
      if (ticks == 60 && !major && i % 2 == 1) continue
      rotate((360f * i / ticks).rf, center) {
        drawLine(
          stroke(scaleColor, if (major) 2.2f else 1f, round = false),
          off(centerX, centerY - radius + 3f),
          off(centerX, centerY - radius + if (major) 10f else 6f),
        )
      }
    }
    val p = textPaint(scaleColor, radius * 0.22f)
    labels.forEachIndexed { i, label ->
      val (x, y) = polar(centerX, centerY, radius * 0.66f, 360f * i / labels.size)
      centredText(label, x, y, p)
    }
  }
  val hand =
    @Composable {
      WatchFaceCanvas {
        rotate(angle, off(centerX, centerY)) {
          drawLine(
            stroke(handColor, 2.2f),
            off(centerX, centerY + radius * 0.2f),
            off(centerX, centerY - radius * 0.86f),
          )
        }
        drawCircle(fill(handColor), 3.5f.rf, off(centerX, centerY))
      }
    }
  if (kind == SubdialKind.SMALL_SECONDS) WatchFaceGroup(hiddenInAmbient = true) { hand() }
  else hand()
}

/**
 * A tachymeter scale: speed over a measured kilometre, the value under the chronograph's second
 * hand when it has taken `3600 / value` seconds — 500 at 7.2 s round to 60 at a full minute.
 */
@Composable
@RemoteComposable
public fun RemoteTachymeterScale(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 222f,
  width: Float = 28f,
  color: Long = 0xFFEDEDED,
  ringColor: Long? = 0xFF161616,
) {
  val onCircle = profileDrawsTextOnCircle()
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    if (ringColor != null) ring(centerX, centerY, radius - width, radius, ringColor)
    drawCircle(stroke(color, 1.2f), (radius - width).rf, center)
    val p = textPaint(color, width * 0.42f)
    for (speed in TACHY_LABELS) {
      val a = 6f * 3600f / speed
      radialText(speed.toString(), centerX, centerY, radius - width * 0.62f, a, p)
      rotate(a.rf, center) {
        drawLine(
          stroke(color, 1.6f, round = false),
          off(centerX, centerY - radius + width),
          off(centerX, centerY - radius + width - 5f),
        )
      }
    }
    // Fine graduation between 60 and 200, where a stopwatch is read most closely.
    var speed = 60
    while (speed <= 200) {
      rotate((6f * 3600f / speed).rf, center) {
        drawLine(
          stroke(color, 0.9f, round = false),
          off(centerX, centerY - radius + width),
          off(centerX, centerY - radius + width - 3f),
        )
      }
      speed += if (speed < 100) 2 else 5
    }
    // The legend follows the ring, as it is printed on a bezel; the short numerals stay rigid.
    val legendSize = width * 0.32f
    curvedText(
      "TACHYMETER",
      centerX,
      centerY,
      radius - width * 0.62f,
      22f,
      textPaint(color, legendSize),
      legendSize,
      onCircle,
      // Tracked wider than running text, as bezel legends are printed.
      advance = 0.74f,
    )
  }
}

private val TACHY_LABELS =
  listOf(500, 400, 300, 250, 200, 180, 160, 150, 140, 130, 120, 110, 100, 90, 80, 75, 70, 65, 60)

/**
 * A dive bezel: a band with sixty minutes, the first fifteen graduated by the minute, numerals
 * every ten, and a lumed triangle at zero, turned by [rotation] degrees as a diver sets it.
 */
@Composable
@RemoteComposable
public fun RemoteDiveBezel(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 225f,
  width: Float = 34f,
  bezelColor: Long = 0xFF14202B,
  markColor: Long = 0xFFF2F2F2,
  lumeColor: Long = 0xFFA6F0C6,
  rotation: Float = 0f,
) {
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    rotate(rotation.rf, center) {
      ring(centerX, centerY, radius - width, radius, bezelColor)
      // The knurled edge.
      for (i in 0 until 120) {
        rotate((i * 3f).rf, center) {
          drawLine(
            stroke(shade(bezelColor, 0.5f), 1.4f, round = false),
            off(centerX, centerY - radius),
            off(centerX, centerY - radius + 3f),
          )
        }
      }
      val mid = radius - width / 2f
      val p = textPaint(markColor, width * 0.5f)
      for (minute in 0 until 60) {
        val a = minute * 6f
        when {
          minute == 0 ->
            rotate(0f.rf, center) {
              val top = centerY - radius + width * 0.18f
              drawPath(
                polygon(
                  centerX - width * 0.36f,
                  top,
                  centerX + width * 0.36f,
                  top,
                  centerX,
                  top + width * 0.62f,
                ),
                fill(markColor),
              )
              drawCircle(fill(lumeColor), (width * 0.1f).rf, off(centerX, top + width * 0.24f))
            }
          minute % 10 == 0 -> radialText(minute.toString(), centerX, centerY, mid, a, p)
          minute % 5 == 0 ->
            rotate(a.rf, center) {
              drawRoundRect(
                fill(markColor),
                off(
                  centerX - width * 0.07f,
                  centerY - radius + width * 0.25f,
                ),
                sz(width * 0.14f, width * 0.5f),
                corner(1.5f, 1.5f),
              )
            }
          minute < 15 ->
            rotate(a.rf, center) {
              drawLine(
                stroke(markColor, 1.6f),
                off(centerX, centerY - mid - 4f),
                off(centerX, centerY - mid + 4f),
              )
            }
        }
      }
    }
  }
}

/**
 * A GMT bezel and hand: a 24-hour band, day hours in [dayColor] and night in [nightColor], and an
 * arrow-tipped hand that turns once a day showing the time [offsetHours] from local.
 */
@Composable
@RemoteComposable
public fun RemoteGmtBezel(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 225f,
  width: Float = 34f,
  dayColor: Long = 0xFF56789E,
  nightColor: Long = 0xFF1B2433,
  markColor: Long = 0xFFF2F2F2,
  offsetHours: Float = 0f,
  showHand: Boolean = true,
  handColor: Long = 0xFFFFB300,
) {
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    ring(centerX, centerY, radius - width, radius, nightColor)
    val mid = radius - width / 2f
    drawArc(
      stroke(dayColor, width, round = false),
      0f.rf,
      180f.rf,
      false,
      off(centerX - mid, centerY - mid),
      sz(mid * 2, mid * 2),
    )
    val p = textPaint(markColor, width * 0.46f)
    for (hour in 0 until 24) {
      val a = hour * 15f
      when {
        hour == 0 -> {
          val top = centerY - radius + width * 0.2f
          drawPath(
            polygon(
              centerX - width * 0.32f,
              top,
              centerX + width * 0.32f,
              top,
              centerX,
              top + width * 0.55f,
            ),
            fill(markColor),
          )
        }
        hour % 2 == 0 -> radialText(hour.toString(), centerX, centerY, mid, a, p)
        else ->
          rotate(a.rf, center) { drawCircle(fill(markColor), 2.5f.rf, off(centerX, centerY - mid)) }
      }
    }
  }
  if (showHand) {
    WatchFaceCanvas {
      val angle = (WatchFaceTime.minuteOfDay() + offsetHours * 60f) * 0.25f
      rotate(angle, off(centerX, centerY)) {
        val tip = centerY - radius + width + 4f
        drawLine(stroke(handColor, 2.6f), off(centerX, centerY), off(centerX, tip + 14f))
        drawPath(
          polygon(centerX - 9f, tip + 18f, centerX, tip, centerX + 9f, tip + 18f),
          fill(handColor),
        )
      }
    }
  }
}

/** A city on a world-time ring, at its standard offset from UTC. */
public data class WorldTimeCity(val code: String, val utcOffsetHours: Int)

/** One city per standard zone, UTC−11 to UTC+12, by its three-letter code. */
public val DefaultWorldTimeCities: List<WorldTimeCity> =
  listOf(
      "MDY" to -11,
      "HNL" to -10,
      "ANC" to -9,
      "LAX" to -8,
      "DEN" to -7,
      "CHI" to -6,
      "NYC" to -5,
      "CCS" to -4,
      "RIO" to -3,
      "FEN" to -2,
      "PDL" to -1,
      "LON" to 0,
      "PAR" to 1,
      "CAI" to 2,
      "MOW" to 3,
      "DXB" to 4,
      "KHI" to 5,
      "DAC" to 6,
      "BKK" to 7,
      "HKG" to 8,
      "TYO" to 9,
      "SYD" to 10,
      "NOU" to 11,
      "AKL" to 12,
    )
    .map { (code, offset) -> WorldTimeCity(code, offset) }

/**
 * A world-time ring: the cities fixed round the rim and a 24-hour ring inside that turns with UTC,
 * so each city's local hour sits beneath it, day half light and night half dark.
 */
@Composable
@RemoteComposable
public fun RemoteWorldTimeRing(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 225f,
  cityWidth: Float = 26f,
  hourWidth: Float = 24f,
  cities: List<WorldTimeCity> = DefaultWorldTimeCities,
  cityColor: Long = 0xFFE8E8E8,
  dayColor: Long = 0xFFE9DFC4,
  nightColor: Long = 0xFF22324A,
  hourColor: Long = 0xFF5A5A5A,
) {
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    val cityMid = radius - cityWidth / 2f
    val cityPaint = textPaint(cityColor, cityWidth * 0.45f)
    for (city in cities) {
      radialText(city.code, centerX, centerY, cityMid, city.utcOffsetHours * 15f, cityPaint)
    }
    // The hour h sits under the city whose zone it is: at (h − UTC hours) × 15 degrees.
    val turn = WatchFaceTime.utcMinuteOfDay() * -0.25f
    val outer = radius - cityWidth
    val mid = outer - hourWidth / 2f
    rotate(turn, center) {
      drawArc(
        stroke(nightColor, hourWidth, round = false),
        0f.rf,
        360f.rf,
        false,
        off(centerX - mid, centerY - mid),
        sz(mid * 2, mid * 2),
      )
      // Day from 06:00 to 18:00: hours 6 to 18 sit at 90° to 270°, canvas 0° to 180°.
      drawArc(
        stroke(dayColor, hourWidth, round = false),
        0f.rf,
        180f.rf,
        false,
        off(centerX - mid, centerY - mid),
        sz(mid * 2, mid * 2),
      )
      for (hour in 0 until 24) {
        val night = hour < 6 || hour >= 18
        radialText(
          hour.toString(),
          centerX,
          centerY,
          mid,
          hour * 15f,
          textPaint(if (night) dayColor else hourColor, hourWidth * 0.48f),
        )
      }
    }
  }
}

/**
 * A jumping hour: the hour in a window that changes on the hour, and the minutes read from a
 * pointer on a track round the dial ([minuteRadius]).
 */
@Composable
@RemoteComposable
public fun RemoteJumpingHour(
  x: Float = 180f,
  y: Float = 90f,
  width: Float = 90f,
  height: Float = 66f,
  fontSize: Float = 50f,
  textColor: Long = 0xFFF5F5F5,
  windowColor: Long = 0xFF101010,
  frameColor: Long = 0xFFB8B8B8,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  minuteRadius: Float = 200f,
  minuteColor: Long = 0xFFD0D0D0,
  pointerColor: Long = 0xFFFF7043,
) {
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    drawRoundRect(fill(windowColor), off(x, y), sz(width, height), corner(8f, 8f))
    drawRoundRect(stroke(frameColor, 3f), off(x, y), sz(width, height), corner(8f, 8f))
    drawAnchoredText(
      WatchFaceTime.digits(WatchFaceTime.hour12(), 1),
      (x + width / 2f).rf,
      (y + height / 2f).rf,
      textPaint(textColor, fontSize),
    )
    for (minute in 0 until 60) {
      rotate((minute * 6f).rf, center) {
        val major = minute % 5 == 0
        drawLine(
          stroke(minuteColor, if (major) 2.4f else 1f, round = false),
          off(centerX, centerY - minuteRadius),
          off(
            centerX,
            centerY - minuteRadius + if (major) 12f else 6f,
          ),
        )
      }
    }
    val p = textPaint(minuteColor, 16f)
    for (minute in listOf(15, 30, 45, 60)) {
      radialText(minute.toString(), centerX, centerY, minuteRadius - 26f, minute * 6f, p)
    }
    rotate(WatchFaceTime.minuteAngle(), center) {
      val top = centerY - minuteRadius - 4f
      drawPath(
        polygon(centerX - 8f, top - 14f, centerX + 8f, top - 14f, centerX, top + 4f),
        fill(pointerColor),
      )
    }
  }
}
