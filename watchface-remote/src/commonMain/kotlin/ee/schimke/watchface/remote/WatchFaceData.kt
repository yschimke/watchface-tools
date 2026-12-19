@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.clamp
import ee.schimke.composeai.rccreation.compose.state.max

/**
 * The device and health data feature components read, as named values a host sets: WFF's
 * `[BATTERY_PERCENT]`, `[STEP_COUNT]`, `[STEP_GOAL]` and so on, plus sunrise and sunset, which WFF
 * only has through a weather complication.
 *
 * Each default is a plausible preview value, shown until the host sets the real one — in the UI
 * Builder and in renders — so a design never previews as an empty gauge.
 */
public object WatchFaceData {
  /** Battery charge, 0–100 (`[BATTERY_PERCENT]`). */
  public const val BATTERY: String = "watchface.battery"

  /** Steps today (`[STEP_COUNT]`). */
  public const val STEPS: String = "watchface.steps"

  /** The step goal (`[STEP_GOAL]`). */
  public const val STEP_GOAL: String = "watchface.steps.goal"

  /** Active minutes today. */
  public const val ACTIVE_MINUTES: String = "watchface.activeMinutes"

  /** The active-minutes goal. */
  public const val ACTIVE_MINUTES_GOAL: String = "watchface.activeMinutes.goal"

  /** Calories burnt today. */
  public const val CALORIES: String = "watchface.calories"

  /** The calorie goal. */
  public const val CALORIES_GOAL: String = "watchface.calories.goal"

  /** Today's sunrise, in minutes after local midnight. */
  public const val SUNRISE: String = "watchface.sunrise"

  /** Today's sunset, in minutes after local midnight. */
  public const val SUNSET: String = "watchface.sunset"

  /** The heart rate in beats a minute (`[HEART_RATE]`). */
  public const val HEART_RATE: String = "watchface.heartRate"

  /** 1 while charging, else 0 (`[BATTERY_CHARGING_STATUS]`). */
  public const val BATTERY_CHARGING: String = "watchface.battery.charging"

  /** 1 when the wearer uses a 24-hour clock, else 0 (`[IS_24_HOUR_MODE]`). */
  public const val IS_24_HOUR: String = "watchface.is24Hour"

  /** Unread notifications (`[UNREAD_NOTIFICATION_COUNT]`). */
  public const val UNREAD_NOTIFICATIONS: String = "watchface.notifications.unread"

  /**
   * The accelerometer: `x`, `y`, `z` in m/s² and `angleX`, `angleY`, `angleZ` in degrees (WFF's
   * `[ACCELEROMETER_X]` … `[ACCELEROMETER_ANGLE_Z]`), what a `<Gyro>` tilts a part by. Previews as
   * a watch held flat.
   */
  public fun accelerometer(axis: String): String = "watchface.accelerometer.$axis"

  /**
   * A weather field: `[WEATHER.TEMPERATURE]` is `watchface.weather.temperature`, and a forecast's
   * `[WEATHER.HOURS.1.TEMPERATURE]` is `watchface.weather.hours.1.temperature`: each segment in
   * lower camel case.
   */
  public fun weather(field: String): String =
    "watchface.weather." + field.split('.').joinToString(".") { lowerCamel(it) }

  /** `CHANCE_OF_PRECIPITATION` as `chanceOfPrecipitation`. */
  internal fun lowerCamel(segment: String): String {
    val words = segment.lowercase().split('_').filter { it.isNotEmpty() }
    return words.firstOrNull().orEmpty() +
      words.drop(1).joinToString("") { word -> word.replaceFirstChar { it.uppercaseChar() } }
  }

  /** The weather's condition name, a string (`[WEATHER.CONDITION_NAME]`). */
  public val WEATHER_CONDITION_NAME: String = weather("CONDITION_NAME")

  /**
   * The named value a user configuration plays from: a list's selected option index (0 for the
   * first option), a boolean's 1 or 0, a colour configuration's selected option index.
   */
  public fun configuration(id: String): String = "watchface.config.$id"

  /** Colour [index] of colour configuration [id]'s selected option, a named colour. */
  public fun configurationColor(id: String, index: Int): String = "watchface.config.$id.$index"

  /**
   * The named bitmap a design's bitmap resource is drawn from, `watchface.resource.<name>`: a
   * `<PartImage>`'s, a hand's, a bitmap font glyph's. A placeholder is drawn until the host sets
   * it.
   */
  public fun resource(name: String): String = "watchface.resource.$name"

  /** The named bitmap a `<Photos>` of photos configuration [id] draws. */
  public fun photos(id: String): String = "watchface.photos.$id"

  /**
   * The named bitmap of photo [index] (0 the first) a design ships for the `<Photos>` of photos
   * configuration [id], `watchface.photos.<id>.<index>`: a `change="TAP"` steps through them.
   */
  public fun photo(id: String, index: Int): String = "${photos(id)}.$index"

  /** Every named value, with its preview default. */
  public val defaults: Map<String, Float> =
    linkedMapOf(
      BATTERY to 76f,
      STEPS to 6_420f,
      STEP_GOAL to 10_000f,
      ACTIVE_MINUTES to 22f,
      ACTIVE_MINUTES_GOAL to 30f,
      CALORIES to 410f,
      CALORIES_GOAL to 600f,
      SUNRISE to 7f * 60f + 52f,
      SUNSET to 16f * 60f + 41f,
      HEART_RATE to 72f,
      BATTERY_CHARGING to 0f,
      IS_24_HOUR to 1f,
      UNREAD_NOTIFICATIONS to 3f,
      accelerometer("x") to 0f,
      accelerometer("y") to 0f,
      accelerometer("z") to 9.81f,
      accelerometer("angleX") to 0f,
      accelerometer("angleY") to 0f,
      accelerometer("angleZ") to 0f,
      weather("IS_AVAILABLE") to 1f,
      weather("IS_ERROR") to 0f,
      weather("IS_DAY") to 1f,
      weather("CONDITION") to 2f,
      weather("TEMPERATURE") to 21f,
      weather("DAY_TEMPERATURE_LOW") to 14f,
      weather("DAY_TEMPERATURE_HIGH") to 24f,
      weather("CHANCE_OF_PRECIPITATION") to 15f,
      weather("UV_INDEX") to 3f,
    )

  /** The preview text of each named string. */
  public val textDefaults: Map<String, String> =
    linkedMapOf(WEATHER_CONDITION_NAME to "Partly cloudy")

  /** The named value [name], or [fallback] (its preview default) until the host sets it. */
  public fun value(name: String, fallback: Float = defaults[name] ?: 0f): RemoteFloat =
    RemoteFloat.createNamedRemoteFloat(name, fallback)

  /** Battery charge, 0–1. */
  public fun batteryFraction(): RemoteFloat = clamp(value(BATTERY) / 100f, 0f, 1f)

  /** Steps over the step goal, 0–1. */
  public fun stepsFraction(): RemoteFloat = progress(STEPS, STEP_GOAL)

  /** Active minutes over their goal, 0–1. */
  public fun activeMinutesFraction(): RemoteFloat = progress(ACTIVE_MINUTES, ACTIVE_MINUTES_GOAL)

  /** Calories over their goal, 0–1. */
  public fun caloriesFraction(): RemoteFloat = progress(CALORIES, CALORIES_GOAL)

  /** Today's sunrise, minutes after midnight. */
  public fun sunrise(): RemoteFloat = value(SUNRISE)

  /** Today's sunset, minutes after midnight. */
  public fun sunset(): RemoteFloat = value(SUNSET)

  /**
   * A fraction, 0–1, for anything that fills, sweeps or turns: the value binding of every primitive
   * (`rc/arc`, `rc/pointer`, …) and of the older `progress`-style properties.
   *
   * - clock: `day` (0 at midnight), `hour` (round a 12-hour dial), `minuteOfHour` (round the hour),
   *   `minute` or `seconds` (round the minute, smoothly), `week` (Monday 0), `month` (the 1st 0);
   * - data: `battery`, `steps`, `activeMinutes`, `calories` (each over its goal);
   * - a complication: `complication.<slot>` (a ranged value over its range),
   *   `complication.<slot>.goal` (over its target);
   * - a constant (`0.25`), or the name of any value the host sets (`named:` optional);
   * - a clock name in another zone, `hour@+5:30` (see [WatchFaceZone]);
   * - the stopwatch: `stopwatch.seconds`, `.minutes`, `.hours`, `.tenths`, `.running` (see
   *   [WatchFaceStopwatch]).
   */
  public fun source(name: String?): RemoteFloat {
    val s = name?.trim().orEmpty()
    extendedSource(s)?.let {
      return it
    }
    complication(s)?.let { (slot, field) ->
      return when (field) {
        "",
        WatchFaceComplicationData.VALUE -> WatchFaceComplicationData.rangedFraction(slot)
        "goal" -> WatchFaceComplicationData.goalFraction(slot)
        else -> WatchFaceComplicationData.number(slot, field)
      }
    }
    return when (s) {
      "",
      "day" -> WatchFaceTime.dayFraction()
      "hour" -> (WatchFaceTime.minuteOfDay() % 720f) / 720f
      "minuteOfHour" -> WatchFaceTime.secondOfHour() / 3600f
      "minute",
      "seconds" -> WatchFaceTime.minuteFraction()
      "week" -> ((WatchFaceTime.dayOfWeek() + 5f) % 7f + WatchFaceTime.dayFraction()) / 7f
      "month" ->
        (WatchFaceTime.dayOfMonth() - 1f + WatchFaceTime.dayFraction()) /
          WatchFaceTime.daysInMonth()
      "battery" -> batteryFraction()
      "steps" -> stepsFraction()
      "activeMinutes" -> activeMinutesFraction()
      "calories" -> caloriesFraction()
      else ->
        s.toFloatOrNull()?.let { RemoteFloat(it) }
          ?: RemoteFloat.createNamedRemoteFloat(s.removePrefix("named:"), 0f)
    }
  }

  /**
   * A number as it reads, for text: `hour24`, `hour12`, `minute`, `second`, `dayOfMonth`,
   * `dayOfWeek` (1 Sunday), `battery` (percent), `steps`, `activeMinutes`, `calories`,
   * `complication.<slot>` (its value) or `complication.<slot>.<field>` (`min`, `max`, `target`), a
   * constant, or a named value; a clock name in another zone, `hour24@-8` (see [WatchFaceZone]);
   * the stopwatch, `stopwatch.elapsed` and the rest (see [WatchFaceStopwatch]).
   */
  public fun number(name: String?): RemoteFloat {
    val s = name?.trim().orEmpty()
    extendedNumber(s)?.let {
      return it
    }
    complication(s)?.let { (slot, field) ->
      return WatchFaceComplicationData.number(
        slot,
        field.ifEmpty { WatchFaceComplicationData.VALUE },
      )
    }
    return when (s) {
      "hour24" -> WatchFaceTime.hour24()
      "hour12" -> WatchFaceTime.hour12()
      "minute" -> WatchFaceTime.minute()
      "second" -> WatchFaceTime.second()
      "dayOfMonth" -> WatchFaceTime.dayOfMonth()
      "dayOfWeek" -> WatchFaceTime.dayOfWeek()
      "battery" -> value(BATTERY)
      "steps" -> value(STEPS)
      "activeMinutes" -> value(ACTIVE_MINUTES)
      "calories" -> value(CALORIES)
      else ->
        s.toFloatOrNull()?.let { RemoteFloat(it) }
          ?: RemoteFloat.createNamedRemoteFloat(s.removePrefix("named:"), 0f)
    }
  }

  /**
   * [source] or null, for an optional binding: a blank name is no value (where [source] reads it as
   * the day), so a property such as a ring's `rotation` can be left unset.
   */
  public fun sourceOrNull(name: String?): RemoteFloat? =
    name?.trim()?.takeIf { it.isNotEmpty() }?.let(::source)

  /** `complication.<slot>[.<field>]` as the slot and the field (empty for none); else null. */
  internal fun complication(source: String): Pair<Int, String>? {
    val match = COMPLICATION.matchEntire(source) ?: return null
    return match.groupValues[1].toInt() to match.groupValues[2]
  }

  private val COMPLICATION = Regex("complication\\.(\\d{1,3})(?:\\.([A-Za-z][A-Za-z0-9.]*))?")

  private fun progress(value: String, goal: String): RemoteFloat =
    clamp(value(value) / max(value(goal), 1f), 0f, 1f)
}
