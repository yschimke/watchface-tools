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
    )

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
   * A fraction for an `rc/…` component's `progress`-style property: a clock fraction (`day`,
   * `minute`), a data fraction (`battery`, `steps`, `activeMinutes`, `calories`), a constant, or
   * the name of any value the host sets (0–1).
   */
  public fun source(name: String?): RemoteFloat =
    when (val s = name?.trim().orEmpty()) {
      "",
      "day" -> WatchFaceTime.dayFraction()
      "minute" -> WatchFaceTime.minuteFraction()
      "battery" -> batteryFraction()
      "steps" -> stepsFraction()
      "activeMinutes" -> activeMinutesFraction()
      "calories" -> caloriesFraction()
      else ->
        s.toFloatOrNull()?.let { RemoteFloat(it) }
          ?: RemoteFloat.createNamedRemoteFloat(s.removePrefix("named:"), 0f)
    }

  private fun progress(value: String, goal: String): RemoteFloat =
    clamp(value(value) / max(value(goal), 1f), 0f, 1f)
}
