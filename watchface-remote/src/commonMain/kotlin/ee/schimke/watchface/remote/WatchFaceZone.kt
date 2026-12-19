@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.floor

/**
 * The clock in another time zone, at a fixed offset from UTC: what a GMT hand, a second time zone
 * or a world-time text shows. Worked out from the device's UTC offset, so it is right wherever the
 * wearer is, but a zone's daylight saving is not applied: the offset is the one written.
 *
 * A value name takes a zone as a suffix, `<name>@<offset>`, wherever [WatchFaceData.source] and
 * [WatchFaceData.number] read one:
 * - `<offset>` is `+5:30`, `-8`, `+05:30`, `+1`, `0`, `Z` or `UTC` — hours with an optional `:mm`;
 * - as a source (0–1): `hour`, `minuteOfHour`, `minute`, `seconds`, `day`;
 * - as a number: `hour24`, `hour12`, `minute`, `second`, `dayOfWeek` (the zone's own weekday);
 * - as text: `words` and `words.exact` (the time in English words, see [WatchFaceWords]).
 */
public class WatchFaceZone(
  /** Minutes east of UTC: 330 for +5:30, -480 for -8. */
  public val offsetMinutes: Int,
) {
  /** Minutes since midnight in the zone, 0–1439. */
  public fun minuteOfDay(): RemoteFloat =
    (WatchFaceTime.utcMinuteOfDay() + (offsetMinutes + 1440 * 2).toFloat()) % 1440f

  /**
   * Seconds into the zone's hour, 0–3599: UTC's (the device's, less its offset's odd minutes),
   * moved by the zone offset's odd minutes.
   */
  public fun secondOfHour(): RemoteFloat {
    val utc =
      (WatchFaceTime.secondOfHour() - WatchFaceTime.utcOffsetSeconds() % 3600f + 7200f) % 3600f
    return (utc + ((offsetMinutes % 60) * 60 + 3600).toFloat()) % 3600f
  }

  /** `[HOUR_0_23]` in the zone. */
  public fun hour24(): RemoteFloat = floor(minuteOfDay() / 60f)

  /** `[HOUR_1_12]` in the zone. */
  public fun hour12(): RemoteFloat = (hour24() + 11f) % 12f + 1f

  /** `[MINUTE]` in the zone. */
  public fun minute(): RemoteFloat = floor(secondOfHour() / 60f)

  /**
   * The zone's weekday, 1 (Sunday) to 7: the device's, carried a day forward or back where the
   * zone's date differs from the device's.
   */
  public fun dayOfWeek(): RemoteFloat {
    // Minutes since the device's local midnight at which it is the zone's midnight, as a day
    // carry: floor((local minute - local offset + zone offset) / 1440), -1, 0 or 1.
    val shifted =
      WatchFaceTime.minuteOfDay() - WatchFaceTime.utcOffsetSeconds() / 60f + offsetMinutes.toFloat()
    val carry = floor(shifted / 1440f)
    return (WatchFaceTime.dayOfWeek() - 1f + carry + 14f) % 7f + 1f
  }

  public companion object {
    /**
     * `name@offset` as the name and the zone, or null when [source] has no zone suffix or the
     * offset does not parse.
     */
    public fun split(source: String): Pair<String, WatchFaceZone>? {
      val at = source.lastIndexOf('@')
      if (at <= 0) return null
      val offset = parseOffset(source.substring(at + 1)) ?: return null
      return source.substring(0, at).trim() to WatchFaceZone(offset)
    }

    /** `+5:30`, `-8`, `+05:30`, `0`, `Z` or `UTC` as minutes east of UTC; null if it is none. */
    public fun parseOffset(offset: String): Int? {
      val s = offset.trim()
      if (s.equals("Z", ignoreCase = true) || s.equals("UTC", ignoreCase = true)) return 0
      val match = OFFSET.matchEntire(s) ?: return null
      val sign = if (match.groupValues[1] == "-") -1 else 1
      val hours = match.groupValues[2].toInt()
      val minutes = match.groupValues[3].ifEmpty { "0" }.toInt()
      if (hours > 14 || minutes > 59) return null
      return sign * (hours * 60 + minutes)
    }

    private val OFFSET = Regex("([+-]?)(\\d{1,2})(?::(\\d{2}))?")
  }
}

/** The zoned clock value [name] in [zone] as a 0–1 source, or null when it is not a clock name. */
internal fun WatchFaceZone.source(name: String): RemoteFloat? =
  when (name) {
    "",
    "day" -> minuteOfDay() / 1440f
    "hour" -> (minuteOfDay() % 720f) / 720f
    "minuteOfHour" -> secondOfHour() / 3600f
    "minute",
    "seconds" -> WatchFaceTime.minuteFraction()
    else -> null
  }

/** The zoned clock value [name] in [zone] as a number, or null when it is not a clock name. */
internal fun WatchFaceZone.number(name: String): RemoteFloat? =
  when (name) {
    "hour24" -> hour24()
    "hour12" -> hour12()
    "minute" -> minute()
    "second" -> WatchFaceTime.second()
    "dayOfWeek" -> dayOfWeek()
    else -> null
  }

/** A zoned clock name or a stopwatch value as a 0–1 source; null when [name] is neither. */
internal fun extendedSource(name: String): RemoteFloat? {
  WatchFaceZone.split(name)?.let { (base, zone) ->
    zone.source(base)?.let {
      return it
    }
  }
  return WatchFaceStopwatch.source(name)
}

/** A zoned clock name or a stopwatch value as a number; null when [name] is neither. */
internal fun extendedNumber(name: String): RemoteFloat? {
  WatchFaceZone.split(name)?.let { (base, zone) ->
    zone.number(base)?.let {
      return it
    }
  }
  return WatchFaceStopwatch.number(name)
}
