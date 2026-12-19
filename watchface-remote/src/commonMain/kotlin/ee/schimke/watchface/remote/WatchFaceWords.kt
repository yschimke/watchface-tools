@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.abs
import ee.schimke.composeai.rccreation.compose.state.floor
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs

/** How [WatchFaceWords] letters the time. */
public enum class WordCase {
  /** `ten past four`. */
  LOWER,

  /** `Ten past four`. */
  SENTENCE,

  /** `TEN PAST FOUR`. */
  UPPER,
}

/**
 * The time in English words, worked out by the player every minute: `ten past four`, `quarter to
 * five`, `twenty-five past eleven`, `four o'clock`. In five-minute steps (the hour's twelve
 * phrases, as a word clock reads, rounding down) or to the minute (`twenty-two minutes past four`,
 * `one minute to five`).
 *
 * Each word is a choice among constant strings, picked by the hour and minute, so the phrase is
 * real text: any font, size or colour, flowing on one line or set as three.
 */
public object WatchFaceWords {
  /** The phrase as one line. */
  public fun sentence(
    exact: Boolean = false,
    zone: WatchFaceZone? = null,
    case: WordCase = WordCase.LOWER,
  ): RemoteString {
    val p = Parts(exact, zone, case)
    val oClock = p.hourFirst + " ".rs + cased(O_CLOCK, case, first = false).rs
    val after = p.phrase + " ".rs + p.connector + " ".rs + p.hourLast
    return p.isOClock.isEqualTo(1f.rf).select(oClock, after)
  }

  /**
   * The phrase as three lines: `ten` / `past` / `four`, `twenty-two minutes` / `past` / `four`, and
   * `four` / `o'clock` / (blank) on the hour.
   */
  public fun lines(
    exact: Boolean = false,
    zone: WatchFaceZone? = null,
    case: WordCase = WordCase.LOWER,
  ): List<RemoteString> {
    val p = Parts(exact, zone, case)
    val onHour = p.isOClock.isEqualTo(1f.rf)
    return listOf(
      onHour.select(p.hourFirst, p.phrase),
      onHour.select(cased(O_CLOCK, case, first = false).rs, p.connector),
      onHour.select("".rs, p.hourLast),
    )
  }

  /** The words and the choices between them, for the current time. */
  private class Parts(exact: Boolean, zone: WatchFaceZone?, case: WordCase) {
    val hour12: RemoteFloat = zone?.hour12() ?: WatchFaceTime.hour12()
    val minute: RemoteFloat = floor(zone?.minute() ?: WatchFaceTime.minute())

    /** 1 on the hour (or in its first five minutes, in five-minute steps). */
    val isOClock: RemoteFloat

    /** 1 when the phrase counts to the next hour. */
    val toNext: RemoteFloat

    /** The minute phrase: `ten`, `quarter`, `twenty-two minutes`. */
    val phrase: RemoteString

    init {
      if (exact) {
        isOClock = eq(minute, 0f)
        toNext = floor(minute / 31f)
        // Minutes from the nearer hour, 0–30.
        val n = abs(minute - 30f) * -1f + 30f
        phrase =
          pick(n, (1..30).map { exactPhrase(it) }.map { cased(it, case, first = true) }, from = 1)
      } else {
        val step = floor(minute / 5f)
        isOClock = eq(step, 0f)
        toNext = floor(step / 7f)
        val n = abs(step - 6f) * -1f + 6f
        phrase = pick(n, FIVES.map { cased(it, case, first = true) }, from = 1)
      }
    }

    val connector: RemoteString =
      toNext.isEqualTo(1f.rf).select(cased("to", case, false).rs, cased("past", case, false).rs)

    private val shown: RemoteFloat = (hour12 + toNext - 1f) % 12f + 1f

    /** The hour as the first word, on the hour. */
    val hourFirst: RemoteString = pick(hour12, HOURS.map { cased(it, case, first = true) }, 1)

    /** The hour as the last word. */
    val hourLast: RemoteString = pick(shown, HOURS.map { cased(it, case, first = false) }, 1)
  }

  /** [table]`[value - from]`, as a choice among constants; the first entry otherwise. */
  private fun pick(value: RemoteFloat, table: List<String>, from: Int): RemoteString =
    table.foldIndexed(table.first().rs) { index, acc, text ->
      if (index == 0) acc else value.isEqualTo((index + from).toFloat().rf).select(text.rs, acc)
    }

  private fun cased(text: String, case: WordCase, first: Boolean): String =
    when (case) {
      WordCase.LOWER -> text
      WordCase.UPPER -> text.uppercase()
      WordCase.SENTENCE -> if (first) text.replaceFirstChar { it.uppercase() } else text
    }

  private fun exactPhrase(n: Int): String =
    when (n) {
      15 -> "quarter"
      30 -> "half"
      1 -> "one minute"
      else -> "${NUMBERS[n]} minutes"
    }

  private const val O_CLOCK = "o'clock"

  /** Five to thirty minutes from the hour, in five-minute steps. */
  private val FIVES = listOf("five", "ten", "quarter", "twenty", "twenty-five", "half")

  private val HOURS =
    listOf(
      "one",
      "two",
      "three",
      "four",
      "five",
      "six",
      "seven",
      "eight",
      "nine",
      "ten",
      "eleven",
      "twelve",
    )

  /** English numbers 0–29. */
  private val NUMBERS: List<String> =
    listOf("zero") +
      HOURS +
      listOf("thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen") +
      listOf("twenty") +
      HOURS.take(9).map { "twenty-$it" }

  /**
   * The time as text for a value name, or null when it is not a words name: `words`, `words.exact`,
   * with an optional zone suffix (`words@+1`).
   */
  internal fun text(name: String, zone: WatchFaceZone?): RemoteString? =
    when (name) {
      "words" -> sentence(false, zone)
      "words.exact" -> sentence(true, zone)
      else -> null
    }
}

/**
 * The time in words ([WatchFaceWords]) in a box: one flowing line, or with [stacked] three lines —
 * `twenty-five` / `past` / `eleven` — each a third of the box. To the minute when [exact]; in
 * another time zone when [zone] is an offset such as `+5:30` (see [WatchFaceZone]).
 */
@Composable
@RemoteComposable
public fun RemoteTimeWords(
  x: Float = 45f,
  y: Float = 165f,
  width: Float = 360f,
  height: Float = 120f,
  fontSize: Float = 34f,
  color: Long = 0xFFFFFFFF,
  align: WatchFaceTextAlign = WatchFaceTextAlign.CENTER,
  exact: Boolean = false,
  stacked: Boolean = true,
  case: WordCase = WordCase.LOWER,
  zone: String = "",
  family: String = "",
) {
  val z = WatchFaceZone.parseOffset(zone)?.takeIf { zone.isNotBlank() }?.let(::WatchFaceZone)
  WatchFaceCanvas {
    if (stacked) {
      val line = height / 3f
      WatchFaceWords.lines(exact, z, case).forEachIndexed { i, text ->
        drawBoxText(text, x, y + line * i, width, line, fontSize, color, align, family)
      }
    } else {
      drawBoxText(
        WatchFaceWords.sentence(exact, z, case),
        x,
        y,
        width,
        height,
        fontSize,
        color,
        align,
        family,
      )
    }
  }
}
