@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.shaders.RemoteBrush
import ee.schimke.composeai.rccreation.compose.shaders.linearGradient
import ee.schimke.composeai.rccreation.compose.state.rf

// What marks the hours and minutes: applied indices, numerals, the railroad minute track and lume.
// WFF spells each marker as its own rotated <Group>; these draw a whole set from one loop, with the
// bevel, shadow and lume a realistic face needs.

/** The shape of an hour index. */
public enum class HourIndexStyle {
  /** A flat painted bar. */
  BATON,

  /** A raised metal bar: lit along one edge, shaded along the other, with a cast shadow. */
  APPLIED,

  /** A round plot. */
  DOT,

  /** A triangle pointing at the centre. */
  TRIANGLE,

  /** A faceted diamond. */
  DIAMOND,
}

/** How hour numerals are written. */
public enum class NumeralStyle {
  ARABIC,
  ROMAN,
}

/** Which hours carry a numeral. */
public enum class NumeralSet {
  ALL,

  /** 12, 3, 6 and 9 only. */
  CARDINAL,
}

/**
 * Twelve hour indices of [style], from [radius] inward by [length]. [doubleAtTwelve] doubles the
 * twelve o'clock index, as many dials do; [skip] leaves hours out (3 for a date window, say).
 */
@Composable
@RemoteComposable
public fun RemoteHourIndices(
  style: HourIndexStyle = HourIndexStyle.APPLIED,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 196f,
  length: Float = 38f,
  width: Float = 11f,
  color: Long = 0xFFD9D9D9,
  doubleAtTwelve: Boolean = true,
  skip: Set<Int> = emptySet(),
) {
  WatchFaceCanvas {
    for (hour in 0 until 12) {
      if ((if (hour == 0) 12 else hour) in skip) continue
      rotate((hour * 30f).rf, off(centerX, centerY)) {
        if (hour == 0 && doubleAtTwelve) {
          hourIndex(style, centerX - width * 0.85f, centerY - radius, length, width, color)
          hourIndex(style, centerX + width * 0.85f, centerY - radius, length, width, color)
        } else {
          hourIndex(style, centerX, centerY - radius, length, width, color)
        }
      }
    }
  }
}

/** One index pointing down from ([x], [top]). */
private fun RemoteDrawScope.hourIndex(
  style: HourIndexStyle,
  x: Float,
  top: Float,
  length: Float,
  width: Float,
  color: Long,
) {
  val half = width / 2f
  when (style) {
    HourIndexStyle.BATON ->
      drawRoundRect(fill(color), off(x - half, top), sz(width, length), corner(half / 2, half / 2))
    HourIndexStyle.APPLIED -> {
      drawRoundRect(
        fill(0x66000000),
        off(x - half + 2f, top + 3f),
        sz(width, length),
        corner(half / 3, half / 3),
      )
      drawRoundRect(
        brushed(
          RemoteBrush.linearGradient(
            colors(shade(color, 1.25f), color, shade(color, 0.55f)),
            off(x - half, top),
            off(x + half, top),
          ),
        ),
        off(x - half, top),
        sz(width, length),
        corner(half / 3, half / 3),
      )
      // The polished ridge down the middle.
      drawLine(stroke(0xCCFFFFFF, 1.2f), off(x, top + 2f), off(x, top + length - 2f))
      drawRoundRect(
        stroke(shade(color, 0.4f), 1f),
        off(x - half, top),
        sz(width, length),
        corner(half / 3, half / 3),
      )
    }
    HourIndexStyle.DOT -> drawCircle(fill(color), (width * 0.75f).rf, off(x, top + width))
    HourIndexStyle.TRIANGLE ->
      drawPath(polygon(x - width, top, x + width, top, x, top + length), fill(color))
    HourIndexStyle.DIAMOND -> {
      val mid = top + length / 2f
      drawPath(polygon(x, top, x, top + length, x - half, mid), fill(color))
      drawPath(polygon(x, top, x, top + length, x + half, mid), fill(shade(color, 0.7f)))
    }
  }
}

/**
 * Hour numerals at [radius]: [style] Arabic or Roman ([fourAsIIII] writes the watchmaker's IIII),
 * on [set] hours, upright or turned to the rim ([radial]), in [family] (the player's default when
 * empty).
 */
@Composable
@RemoteComposable
public fun RemoteNumeralRing(
  style: NumeralStyle = NumeralStyle.ARABIC,
  set: NumeralSet = NumeralSet.ALL,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 165f,
  fontSize: Float = 34f,
  color: Long = 0xFFF2F2F2,
  radial: Boolean = false,
  fourAsIIII: Boolean = true,
  skip: Set<Int> = emptySet(),
  family: String = "",
) {
  WatchFaceCanvas {
    val p = textPaint(color, fontSize, family)
    for (hour in 1..12) {
      if (hour in skip) continue
      if (set == NumeralSet.CARDINAL && hour % 3 != 0) continue
      val label =
        when (style) {
          NumeralStyle.ARABIC -> hour.toString()
          NumeralStyle.ROMAN -> if (hour == 4 && fourAsIIII) "IIII" else ROMAN[hour - 1]
        }
      if (radial) {
        radialText(label, centerX, centerY, radius, hour * 30f, p)
      } else {
        val (x, y) = polar(centerX, centerY, radius, hour * 30f)
        centredText(label, x, y, p)
      }
    }
  }
}

private val ROMAN = listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII")

/**
 * A railroad minute track: two rails at [radius] and [radius] − [width] with sixty sleepers between
 * them, every fifth heavier — the chapter ring of pilot, railway and vintage dials.
 */
@Composable
@RemoteComposable
public fun RemoteRailroadTrack(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 214f,
  width: Float = 12f,
  color: Long = 0xFFE0E0E0,
) {
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    drawCircle(stroke(color, 1.4f), radius.rf, center)
    drawCircle(stroke(color, 1.4f), (radius - width).rf, center)
    for (minute in 0 until 60) {
      rotate((minute * 6f).rf, center) {
        val heavy = minute % 5 == 0
        drawLine(
          stroke(color, if (heavy) 3f else 1.3f, round = false),
          off(centerX, centerY - radius),
          off(centerX, centerY - radius + width),
        )
      }
    }
  }
}

/**
 * Lume plots: a dot at each hour and a triangle at twelve, in [dayColor] when interactive. In
 * ambient they glow in [glowColor] with a soft halo, as luminous paint does in the dark.
 */
@Composable
@RemoteComposable
public fun RemoteLumePlots(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 200f,
  size: Float = 9f,
  dayColor: Long = 0xFFEDE6D0,
  glowColor: Long = 0xFF8CFFC1,
) {
  WatchFaceCanvas {
    fun plots(color: Long, halo: Boolean) {
      for (hour in 0 until 12) {
        rotate((hour * 30f).rf, off(centerX, centerY)) {
          val y = centerY - radius
          if (halo) drawCircle(fill(withAlpha(color, 0x40)), (size * 2.1f).rf, off(centerX, y))
          if (hour == 0) {
            drawPath(
              polygon(
                centerX - size * 1.3f,
                y - size,
                centerX + size * 1.3f,
                y - size,
                centerX,
                y + size * 1.4f,
              ),
              fill(color),
            )
          } else {
            drawCircle(fill(color), size.rf, off(centerX, y))
          }
        }
      }
    }
    drawConditionally(interactive()) { plots(dayColor, halo = false) }
    drawConditionally(ambient()) { plots(glowColor, halo = true) }
  }
}
