@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.floor
import ee.schimke.composeai.rccreation.compose.state.rf

// Digital displays that are more than a font. WFF's <DigitalClock> draws text; an LCD's unlit
// segments, a binary column or a word grid need per-element conditions on the time, which a Remote
// Compose expression evaluates in place.

/**
 * The time on seven-segment digits, with the unlit segments faintly visible ("ghosting") as on a
 * real LCD. [hourFormat] is "24" or "12" (a leading zero blanked); [blinkColon] flashes the colon
 * every second; [panelColor] draws the display behind it. The display spans [height] from [y]; with
 * [showSeconds] its digits shrink so the seconds fit in the width HH:mm takes alone.
 */
@Composable
@RemoteComposable
public fun RemoteSegmentTime(
  x: Float = 75f,
  y: Float = 165f,
  height: Float = 120f,
  onColor: Long = 0xFF121A12,
  ghostColor: Long = 0x1C121A12,
  panelColor: Long? = 0xFF9BAE8A,
  hourFormat: String = "24",
  showSeconds: Boolean = false,
  blinkColon: Boolean = true,
) {
  val h = if (hourFormat == "12") WatchFaceTime.hour12() else WatchFaceTime.hour24()
  val m = WatchFaceTime.minute()
  val tensHour = floor(h / 10f)
  // A blank leading hour digit in 12-hour time: ten matches no digit's segments.
  val shownTensHour = if (hourFormat == "12") tensHour + eq(tensHour, 0f) * 10f else tensHour
  val digits = listOf(shownTensHour, h % 10f, floor(m / 10f), m % 10f)
  // HH:mm is HH_MM_WIDTH digit heights wide; seconds add SECONDS_WIDTH. With seconds, the digits
  // shrink so the whole display still spans HH:mm's width, centred in the same box.
  val digitHeight =
    if (showSeconds) height * HH_MM_WIDTH / (HH_MM_WIDTH + SECONDS_WIDTH) else height
  val digitTop = y + (height - digitHeight) / 2f
  val digitWidth = digitHeight * 0.52f
  val gap = digitHeight * 0.14f
  val colonWidth = digitHeight * 0.22f
  val width = digitWidth * 4 + gap * 3 + colonWidth
  val panelWidth = if (showSeconds) width + digitHeight * SECONDS_WIDTH else width
  WatchFaceCanvas {
    if (panelColor != null) {
      drawRoundRect(
        fill(panelColor),
        off(x - gap, digitTop - gap),
        sz(
          panelWidth + gap * 2,
          digitHeight + gap * 2,
        ),
        corner(gap, gap),
      )
    }
    var dx = x
    digits.forEachIndexed { i, digit ->
      segmentDigit(digit, dx, digitTop, digitWidth, digitHeight, onColor, ghostColor)
      dx += digitWidth + gap
      if (i == 1) {
        val dot = digitHeight * 0.07f
        val cx = dx - gap / 2f + colonWidth / 2f - gap / 2f
        fun colon(color: Long) {
          drawRect(
            fill(color),
            off(cx - dot, digitTop + digitHeight * 0.3f - dot),
            sz(dot * 2, dot * 2),
          )
          drawRect(
            fill(color),
            off(cx - dot, digitTop + digitHeight * 0.7f - dot),
            sz(dot * 2, dot * 2),
          )
        }
        colon(ghostColor)
        if (blinkColon) {
          drawConditionally(
            (floor(WatchFaceTime.second()) % 2f).isLessThan(0.5f.rf).or(ambient()),
          ) {
            colon(onColor)
          }
        } else {
          colon(onColor)
        }
        dx += colonWidth
      }
    }
    if (showSeconds) {
      val s = WatchFaceTime.second()
      val small = digitHeight * 0.4f
      val sy = digitTop + digitHeight - small
      val sx = x + width + gap
      drawConditionally(interactive()) {
        segmentDigit(floor(s / 10f), sx, sy, small * 0.52f, small, onColor, ghostColor)
        segmentDigit(
          floor(s) % 10f,
          sx + small * 0.66f,
          sy,
          small * 0.52f,
          small,
          onColor,
          ghostColor,
        )
      }
    }
  }
}

/** HH:mm's width in digit heights: four digits, three gaps and the colon. */
private const val HH_MM_WIDTH: Float = 0.52f * 4 + 0.14f * 3 + 0.22f

/** The small seconds' width in digit heights: a gap and two digits 0.4 high, 0.14 apart. */
private const val SECONDS_WIDTH: Float = 0.14f + 0.4f * (0.52f * 2 + 0.14f)

/**
 * Which segments a digit lights: a top, b upper right, c lower right, d bottom, e lower left, f
 * upper left, g middle.
 */
private val SEGMENTS =
  mapOf(
    'a' to listOf(0, 2, 3, 5, 6, 7, 8, 9),
    'b' to listOf(0, 1, 2, 3, 4, 7, 8, 9),
    'c' to listOf(0, 1, 3, 4, 5, 6, 7, 8, 9),
    'd' to listOf(0, 2, 3, 5, 6, 8, 9),
    'e' to listOf(0, 2, 6, 8),
    'f' to listOf(0, 4, 5, 6, 8, 9),
    'g' to listOf(2, 3, 4, 5, 6, 8, 9),
  )

private fun RemoteDrawScope.segmentDigit(
  digit: RemoteFloat,
  x: Float,
  y: Float,
  w: Float,
  h: Float,
  on: Long,
  ghost: Long,
) {
  val t = h * 0.11f
  val half = t / 2f
  val mid = y + h / 2f
  fun horizontal(top: Float) =
    polygon(
      x + half,
      top,
      x + half + half,
      top - half,
      x + w - t,
      top - half,
      x + w - half,
      top,
      x + w - t,
      top + half,
      x + t,
      top + half,
    )

  fun vertical(left: Float, from: Float, to: Float) =
    polygon(
      left,
      from + half,
      left + half,
      from + t,
      left + half,
      to - t,
      left,
      to - half,
      left - half,
      to - t,
      left - half,
      from + t,
    )

  val shapes =
    mapOf(
      'a' to horizontal(y + half),
      'g' to horizontal(mid),
      'd' to horizontal(y + h - half),
      'f' to vertical(x + half, y + half, mid),
      'b' to vertical(x + w - half, y + half, mid),
      'e' to vertical(x + half, mid, y + h - half),
      'c' to vertical(x + w - half, mid, y + h - half),
    )
  for ((segment, path) in shapes) {
    drawPath(path, fill(ghost))
    val lit =
      SEGMENTS.getValue(segment).fold(null as RemoteFloat?) { acc, k ->
        val match = eq(digit, k.toFloat())
        acc?.plus(match) ?: match
      }!!
    drawConditionally(lit.isGreaterThan(0.5f.rf)) { drawPath(path, fill(on)) }
  }
}

/**
 * A binary-coded-decimal clock: a column per digit of HH:mm(:ss), each lit dot a power of two,
 * counted from the bottom.
 */
@Composable
@RemoteComposable
public fun RemoteBinaryClock(
  x: Float = 105f,
  y: Float = 125f,
  cell: Float = 26f,
  gap: Float = 14f,
  onColor: Long = 0xFF40C4FF,
  offColor: Long = 0xFF1E2A33,
  showSeconds: Boolean = true,
) {
  val h = WatchFaceTime.hour24()
  val m = WatchFaceTime.minute()
  val s = floor(WatchFaceTime.second())
  val columns = buildList {
    add(floor(h / 10f) to 2)
    add(h % 10f to 4)
    add(floor(m / 10f) to 3)
    add(m % 10f to 4)
    if (showSeconds) {
      add(floor(s / 10f) to 3)
      add(s % 10f to 4)
    }
  }
  WatchFaceCanvas {
    columns.forEachIndexed { column, (value, bits) ->
      // A wider gap between the hour, minute and second pairs.
      val cx = x + column * (cell + gap) + (column / 2) * gap + cell / 2f
      for (b in 0 until bits) {
        val cy = y + (3 - b) * (cell + gap) + cell / 2f
        drawCircle(fill(offColor), (cell / 2f).rf, off(cx, cy))
        val shown = bit(value, b).isGreaterThan(0.5f.rf)
        drawConditionally(if (column >= 4) shown.and(interactive()) else shown) {
          drawCircle(fill(onColor), (cell / 2f).rf, off(cx, cy))
        }
      }
    }
  }
}

/** A word of the word clock's grid: [text] at [row], from [column]. */
private data class GridWord(val row: Int, val column: Int, val text: String)

private val WORD_GRID =
  listOf(
    "ITLISXHALFAM",
    "TENZQUARTERS",
    "TWENTYFIVEOX",
    "PASTBTOKONEY",
    "TWOTHREEFOUR",
    "FIVESIXSEVEN",
    "EIGHTNINETEN",
    "ELEVENTWELVE",
    "WOCLOCKDUSKA",
  )

/**
 * A word clock: the time to five minutes spelt out in lit words on a grid of letters — "IT IS
 * TWENTY FIVE TO SEVEN".
 */
@Composable
@RemoteComposable
public fun RemoteWordClock(
  x: Float = 45f,
  y: Float = 90f,
  cell: Float = 30f,
  fontSize: Float = 20f,
  onColor: Long = 0xFFFFFFFF,
  offColor: Long = 0x33FFFFFF,
) {
  val minute = WatchFaceTime.minute()
  val fives = floor(minute / 5f)
  fun anyOf(vararg values: Int): RemoteFloat =
    values.map { eq(fives, it.toFloat()) }.reduce { a, b -> a + b }
  // From twenty-five past, the words count to the next hour.
  val hour = (WatchFaceTime.hour12() + floor(fives / 7f) - 1f) % 12f + 1f
  val words: List<Pair<GridWord, RemoteFloat>> =
    listOf(
      GridWord(0, 0, "IT") to RemoteFloat(1f),
      GridWord(0, 3, "IS") to RemoteFloat(1f),
      GridWord(0, 6, "HALF") to anyOf(6),
      GridWord(1, 0, "TEN") to anyOf(2, 10),
      GridWord(1, 4, "QUARTER") to anyOf(3, 9),
      GridWord(2, 0, "TWENTY") to anyOf(4, 5, 7, 8),
      GridWord(2, 6, "FIVE") to anyOf(1, 5, 7, 11),
      GridWord(3, 0, "PAST") to anyOf(1, 2, 3, 4, 5, 6),
      GridWord(3, 5, "TO") to anyOf(7, 8, 9, 10, 11),
      GridWord(8, 1, "OCLOCK") to anyOf(0),
    ) + HOUR_WORDS.mapIndexed { i, word -> word to eq(hour, (i + 1).toFloat()) }
  WatchFaceCanvas {
    val dim = textPaint(offColor, fontSize)
    WORD_GRID.forEachIndexed { row, letters ->
      letters.forEachIndexed { column, letter ->
        centredText(
          letter.toString(),
          x + column * cell + cell / 2f,
          y + row * cell + cell / 2f,
          dim,
        )
      }
    }
    val lit = textPaint(onColor, fontSize)
    for ((word, shown) in words) {
      drawConditionally(shown.isGreaterThan(0.5f.rf)) {
        word.text.forEachIndexed { i, letter ->
          centredText(
            letter.toString(),
            x + (word.column + i) * cell + cell / 2f,
            y + word.row * cell + cell / 2f,
            lit,
          )
        }
      }
    }
  }
}

private val HOUR_WORDS =
  listOf(
    GridWord(3, 8, "ONE"),
    GridWord(4, 0, "TWO"),
    GridWord(4, 3, "THREE"),
    GridWord(4, 8, "FOUR"),
    GridWord(5, 0, "FIVE"),
    GridWord(5, 4, "SIX"),
    GridWord(5, 7, "SEVEN"),
    GridWord(6, 0, "EIGHT"),
    GridWord(6, 5, "NINE"),
    GridWord(6, 9, "TEN"),
    GridWord(7, 0, "ELEVEN"),
    GridWord(7, 6, "TWELVE"),
  )
