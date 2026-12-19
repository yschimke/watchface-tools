@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import ee.schimke.composeai.rccreation.common.RemoteContext
import ee.schimke.composeai.rccreation.common.TextFromFloat
import ee.schimke.composeai.rccreation.compose.layout.RemoteTime
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteLong
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.abs
import ee.schimke.composeai.rccreation.compose.state.deltaFromReferenceInHours
import ee.schimke.composeai.rccreation.compose.state.floor
import ee.schimke.composeai.rccreation.compose.state.min
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs

/**
 * The clock, as Remote Compose expressions the player evaluates every frame. Each mirrors a WFF
 * source (`[HOUR_0_23]`, `[MINUTE]`, `[SECOND]`, …) or one of the "rotate with" presets, so a
 * design moves identically whichever format it is exported to.
 */
public object WatchFaceTime {
  private val time = RemoteTime()

  /** Minutes since midnight, 0–1439. */
  public fun minuteOfDay(): RemoteFloat = time.Minutes()

  /** Seconds into the current hour, 0–3599. */
  public fun secondOfHour(): RemoteFloat = time.Seconds()

  /** `[HOUR_0_23]`. */
  public fun hour24(): RemoteFloat = time.Hour()

  /** `[HOUR_1_12]`. */
  public fun hour12(): RemoteFloat = (time.Hour() + 11f) % 12f + 1f

  /** `[MINUTE]`. */
  public fun minute(): RemoteFloat = time.Minutes() % 60f

  /** `[SECOND]`. */
  public fun second(): RemoteFloat = time.Seconds() % 60f

  /** `[SECOND_MILLISECOND]`: the second with its fraction, 0 to 59.999. */
  public fun secondMillisecond(): RemoteFloat = time.ContinuousSec() % 60f

  /** `[MILLISECOND]`: the millisecond of the second, 0 to 999. */
  public fun millisecond(): RemoteFloat = floor((time.ContinuousSec() % 1f) * 1000f)

  /** `[DAY_OF_YEAR]`, 1 to 366. */
  public fun dayOfYear(): RemoteFloat = RemoteFloat(RemoteContext.FLOAT_DAY_OF_YEAR)

  /** `[YEAR]`. */
  public fun year(): RemoteFloat = RemoteFloat(RemoteContext.FLOAT_YEAR)

  /**
   * `[MONTH]`, 1 to 12, worked out from the day of the year and of the month, which is all the
   * player publishes: the month began `dayOfYear - dayOfMonth` days into the year, and month starts
   * sit about 30.6 days apart, a leap day included.
   */
  public fun month(): RemoteFloat = floor((dayOfYear() - dayOfMonth() + 15f) / 30.6f) + 1f

  /** 1 in a Gregorian leap year, else 0. */
  public fun leapYear(): RemoteFloat {
    fun divisible(by: Float) = 1f.rf - min(year() % by, 1f)
    return divisible(4f) - divisible(100f) + divisible(400f)
  }

  /** The days in this month, 28 to 31: February's 28 plus a leap day, 30 or 31 otherwise. */
  public fun daysInMonth(): RemoteFloat {
    val m = month()
    // 28 + ((m + m/8) mod 2) + (2 mod m) + 2/m, in whole divisions: 31 30 31 30 31 30 31 31 30
    // 31 30 31, with 28 for February.
    val days = (m + floor(m / 8f)) % 2f + 2f.rf % m + floor(1f.rf / m) * 2f + 28f
    val february = 1f.rf - min(abs(m - 2f), 1f)
    return days + february * leapYear()
  }

  /** `[DAY]`, the day of the month. */
  public fun dayOfMonth(): RemoteFloat = time.DayOfMonth()

  /**
   * `[DAY_OF_WEEK]`, 1 (Sunday) to 7. The player publishes the ISO day (Monday 1 to Sunday 7), so
   * Sunday wraps round to 1.
   */
  public fun dayOfWeek(): RemoteFloat = time.DayOfWeek() % 7f + 1f

  /** The hour hand's angle, WFF's `([HOUR_0_11]+[MINUTE]/60)*30`. */
  public fun hourAngle(): RemoteFloat = time.Minutes() * 0.5f

  /** The minute hand's angle, WFF's `([MINUTE]+[SECOND]/60)*6`. */
  public fun minuteAngle(): RemoteFloat = time.Seconds() * 0.1f

  /** A second hand that ticks, WFF's `[SECOND]*6`. */
  public fun secondAngleTicking(): RemoteFloat = floor(time.Seconds() % 60f) * 6f

  /** A second hand that sweeps, WFF's `[SECOND_MILLISECOND]*6`. */
  public fun secondAngleSweep(): RemoteFloat = time.ContinuousSec() * 6f

  /** How much of the day has passed, 0–1. */
  public fun dayFraction(): RemoteFloat = time.Minutes() / 1440f

  /** The local zone's offset from UTC, in seconds. */
  public fun utcOffsetSeconds(): RemoteFloat = time.UtcOffset()

  /** Minutes since UTC midnight, 0–1439. */
  public fun utcMinuteOfDay(): RemoteFloat =
    (time.Minutes() - time.UtcOffset() / 60f + 2880f) % 1440f

  /**
   * The moon's age as a fraction of its synodic month: 0 new, 0.25 first quarter, 0.5 full, 0.75
   * last quarter. Counted in mean synodic months (29.530589 days) from the new moon of
   * 2024-01-11T11:57Z, which keeps it within a few hours of the true phase for decades.
   */
  public fun moonPhase(): RemoteFloat =
    (deltaFromReferenceInHours(RemoteLong(NEW_MOON_EPOCH_MILLIS)) / 24f / SYNODIC_MONTH_DAYS) % 1f

  /** A reference new moon, 2024-01-11T11:57Z. */
  public const val NEW_MOON_EPOCH_MILLIS: Long = 1_704_974_220_000L

  /** The mean synodic month, new moon to new moon, in days. */
  public const val SYNODIC_MONTH_DAYS: Float = 29.530589f

  /** How much of the minute has passed, 0–1, continuously. */
  public fun minuteFraction(): RemoteFloat = (time.ContinuousSec() % 60f) / 60f

  /**
   * [pattern] with its hours forced to WFF's `hourFormat`: `"24"` turns `h` into `H`, `"12"` turns
   * `H` into `h`, and anything else (`SYNC_TO_DEVICE`, null) leaves the pattern as written. Quoted
   * text is left alone.
   */
  public fun withHourFormat(pattern: String, hourFormat: String?): String {
    val (from, to) =
      when (hourFormat) {
        "24" -> 'h' to 'H'
        "12" -> 'H' to 'h'
        else -> return pattern
      }
    var quoted = false
    return buildString {
      for (c in pattern) {
        if (c == '\'') quoted = !quoted
        append(if (!quoted && c == from) to else c)
      }
    }
  }

  /**
   * Formats the time with a WFF `<TimeText format>` / `DateTimeFormatter` subset: `HH`, `H`, `hh`,
   * `h`, `mm`, `m`, `ss`, `s`, `dd`, `d`; other characters are literal and `'…'` quotes text.
   */
  public fun format(pattern: String): RemoteString {
    var result: RemoteString? = null
    fun append(part: RemoteString) {
      result = result?.plus(part) ?: part
    }
    var literal = StringBuilder()
    fun flush() {
      if (literal.isNotEmpty()) append(literal.toString().rs)
      literal = StringBuilder()
    }
    var index = 0
    while (index < pattern.length) {
      val c = pattern[index]
      if (c == '\'') {
        val end = pattern.indexOf('\'', index + 1).let { if (it < 0) pattern.length else it }
        literal.append(pattern, index + 1, end)
        index = end + 1
        continue
      }
      var run = 1
      while (index + run < pattern.length && pattern[index + run] == c) run++
      val value =
        when (c) {
          'H' -> hour24()
          'h' -> hour12()
          'm' -> minute()
          's' -> second()
          'd' -> dayOfMonth()
          else -> null
        }
      if (value == null) {
        repeat(run) { literal.append(c) }
      } else {
        flush()
        append(digits(value, if (run >= 2) 2 else 1))
      }
      index += run
    }
    flush()
    return result ?: "".rs
  }

  /**
   * [value] as whole digits: zero-padded to [padTo] digits when it is 2 or more (`09`), otherwise
   * every digit the number has (`8`, `18`). The player keeps only as many trailing digits as the
   * format's width, so an unpadded number is formatted [UNPADDED_WIDTH] wide without padding.
   */
  public fun digits(value: RemoteFloat, padTo: Int): RemoteString =
    if (padTo > 1) {
      value.toRemoteStringWithPadding(
        padTo.toShort(),
        0,
        TextFromFloat.PAD_PRE_ZERO or TextFromFloat.PAD_AFTER_NONE,
      )
    } else {
      value.toRemoteStringWithPadding(
        UNPADDED_WIDTH.toShort(),
        0,
        TextFromFloat.PAD_PRE_NONE or TextFromFloat.PAD_AFTER_NONE,
      )
    }

  /** The width an unpadded number is formatted at: more digits than a float holds exactly. */
  public const val UNPADDED_WIDTH: Int = 7

  /**
   * `[AMPM_STRING]`: `AM` before noon and `PM` from it, in English; [short] gives `A` or `P`
   * (`[AMPM_STRING_SHORT]`).
   */
  public fun amPm(short: Boolean = false): RemoteString =
    hour24().isLessThan(12f.rf).select((if (short) "A" else "AM").rs, (if (short) "P" else "PM").rs)

  /** `[DAY_OF_WEEK_S]`: the day's short English name, `Sun` to `Sat`. */
  public fun dayOfWeekShort(): RemoteString {
    val day = dayOfWeek()
    return DAY_NAMES_SHORT.foldIndexed("".rs) { index, acc, name ->
      day.isEqualTo((index + 1).toFloat().rf).select(name.rs, acc)
    }
  }

  /** `[DAY_OF_WEEK_F]`: the day's full English name. */
  public fun dayOfWeekName(): RemoteString = names(dayOfWeek(), DAY_NAMES)

  /** `[MONTH_S]`: the month's short English name, `Jan` to `Dec`. */
  public fun monthShort(): RemoteString = names(month(), MONTH_NAMES.map { it.take(3) })

  /** `[MONTH_F]`: the month's full English name. */
  public fun monthName(): RemoteString = names(month(), MONTH_NAMES)

  private fun names(value: RemoteFloat, names: List<String>): RemoteString =
    names.foldIndexed("".rs) { index, acc, name ->
      value.isEqualTo((index + 1).toFloat().rf).select(name.rs, acc)
    }

  private val DAY_NAMES_SHORT = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
  private val DAY_NAMES =
    listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
  private val MONTH_NAMES =
    listOf(
      "January",
      "February",
      "March",
      "April",
      "May",
      "June",
      "July",
      "August",
      "September",
      "October",
      "November",
      "December",
    )
}

/**
 * The ambient (always-on) state as a named value the host sets: `watchface.ambient` is 1 in ambient
 * and 0 when interactive. WFF's `<Variant mode="AMBIENT">` reads it.
 */
public object WatchFaceAmbient {
  /** The named value a host sets to switch the face into ambient. */
  public const val NAMED_VALUE: String = "watchface.ambient"

  public fun isAmbient(): RemoteFloat = RemoteFloat.createNamedRemoteFloat(NAMED_VALUE, 0f)
}
