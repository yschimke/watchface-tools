@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.clamp
import ee.schimke.composeai.rccreation.compose.state.floor
import ee.schimke.composeai.rccreation.compose.state.max
import ee.schimke.composeai.rccreation.compose.state.rf

/**
 * WFF's data sources as Remote Compose plays them: the clock from the player's own time, device and
 * health data, weather and the accelerometer as named values a host sets ([WatchFaceData]), a
 * complication's fields inside its layout ([complicationSlot]), and `[CONFIGURATION.<id>]` as the
 * user setting's named value ([configurations]). Null for a source there is no value for.
 */
internal fun wffSource(
  name: String,
  complicationSlot: Int?,
  configurations: Configurations,
): WffLive? {
  fun n(value: RemoteFloat) = WffLive.Num(value)
  fun named(key: String) = n(WatchFaceData.value(key))
  fun s(value: RemoteString) = WffLive.Text(value)
  val t = WatchFaceTime
  val source = name.trim()
  return when (source) {
    "SECOND",
    "SECOND_Z" -> n(floor(t.second()))
    "SECOND_MILLISECOND" -> n(t.secondMillisecond())
    "MILLISECOND" -> n(t.millisecond())
    "MINUTE",
    "MINUTE_Z" -> n(t.minute())
    "MINUTE_SECOND" -> n(t.minute() + t.secondMillisecond() / 60f)
    "HOUR_0_11",
    "HOUR_0_11_Z" -> n(t.hour24() % 12f)
    "HOUR_0_11_MINUTE" -> n(t.hour24() % 12f + t.minute() / 60f)
    "HOUR_1_12",
    "HOUR_1_12_Z" -> n(t.hour12())
    "HOUR_0_23",
    "HOUR_0_23_Z" -> n(t.hour24())
    "HOUR_0_23_MINUTE" -> n(t.hour24() + t.minute() / 60f)
    "HOUR_1_24",
    "HOUR_1_24_Z" -> n((t.hour24() + 23f) % 24f + 1f)
    "AMPM_STATE",
    "AMPM_POSITION" -> n(floor(t.hour24() / 12f))
    "AMPM_STRING",
    "AMPM_STRING_ENG" -> s(t.amPm())
    "AMPM_STRING_SHORT" -> s(t.amPm(short = true))
    "DAY",
    "DAY_Z" -> n(t.dayOfMonth())
    "DAY_OF_WEEK" -> n(t.dayOfWeek())
    "DAY_OF_YEAR" -> n(t.dayOfYear())
    "DAYS_IN_MONTH" -> n(t.daysInMonth())
    "MONTH",
    "MONTH_Z" -> n(t.month())
    "YEAR" -> n(t.year())
    "YEAR_S" -> n(t.year() % 100f)
    "IS_LEAP_YEAR" -> n(t.leapYear())
    "DAY_OF_WEEK_S" -> s(t.dayOfWeekShort())
    "DAY_OF_WEEK_F" -> s(t.dayOfWeekName())
    "MONTH_S" -> s(t.monthShort())
    "MONTH_F" -> s(t.monthName())
    "BATTERY_PERCENT" -> named(WatchFaceData.BATTERY)
    "BATTERY_IS_LOW" ->
      n(WatchFaceData.value(WatchFaceData.BATTERY).isLessThanOrEqualTo(15f.rf).select(1f.rf, 0f.rf))
    "BATTERY_CHARGING_STATUS" -> named(WatchFaceData.BATTERY_CHARGING)
    "STEP_COUNT" -> named(WatchFaceData.STEPS)
    "STEP_GOAL" -> named(WatchFaceData.STEP_GOAL)
    "STEP_PERCENT" ->
      n(
        clamp(
          floor(
            WatchFaceData.value(WatchFaceData.STEPS) * 100f /
              max(WatchFaceData.value(WatchFaceData.STEP_GOAL), 1f),
          ),
          0f,
          100f,
        ),
      )
    "HEART_RATE" -> named(WatchFaceData.HEART_RATE)
    "IS_24_HOUR_MODE" -> named(WatchFaceData.IS_24_HOUR)
    "UNREAD_NOTIFICATION_COUNT" -> named(WatchFaceData.UNREAD_NOTIFICATIONS)
    "ACCELEROMETER_IS_SUPPORTED" -> n(1f.rf)
    "ACCELEROMETER_X" -> named(WatchFaceData.accelerometer("x"))
    "ACCELEROMETER_Y" -> named(WatchFaceData.accelerometer("y"))
    "ACCELEROMETER_Z" -> named(WatchFaceData.accelerometer("z"))
    "ACCELEROMETER_ANGLE_X" -> named(WatchFaceData.accelerometer("angleX"))
    "ACCELEROMETER_ANGLE_Y" -> named(WatchFaceData.accelerometer("angleY"))
    "ACCELEROMETER_ANGLE_Z" -> named(WatchFaceData.accelerometer("angleZ"))
    "WEATHER.CONDITION_NAME" ->
      s(
        RemoteString.createNamedRemoteString(
          WatchFaceData.WEATHER_CONDITION_NAME,
          WatchFaceData.textDefaults.getValue(WatchFaceData.WEATHER_CONDITION_NAME),
        ),
      )
    else ->
      when {
        source.startsWith("WEATHER.") ->
          named(WatchFaceData.weather(source.removePrefix("WEATHER.")))
        source.startsWith("COMPLICATION.") -> complication(source, complicationSlot)
        source.startsWith("CONFIGURATION.") ->
          configurations.live(source.removePrefix("CONFIGURATION."))
        else -> null
      }
  }
}

private fun complication(source: String, slot: Int?): WffLive? {
  if (slot == null) return null
  val field =
    when (source) {
      "COMPLICATION.RANGED_VALUE_VALUE",
      "COMPLICATION.GOAL_PROGRESS_VALUE" -> WatchFaceComplicationData.VALUE
      "COMPLICATION.RANGED_VALUE_MIN" -> WatchFaceComplicationData.MIN
      "COMPLICATION.RANGED_VALUE_MAX" -> WatchFaceComplicationData.MAX
      "COMPLICATION.GOAL_PROGRESS_TARGET_VALUE" -> WatchFaceComplicationData.TARGET
      "COMPLICATION.TEXT" ->
        return WffLive.Text(WatchFaceComplicationData.text(slot, WatchFaceComplicationData.TEXT))
      "COMPLICATION.TITLE" ->
        return WffLive.Text(WatchFaceComplicationData.text(slot, WatchFaceComplicationData.TITLE))
      else -> return null
    }
  return WffLive.Num(WatchFaceComplicationData.number(slot, field))
}
