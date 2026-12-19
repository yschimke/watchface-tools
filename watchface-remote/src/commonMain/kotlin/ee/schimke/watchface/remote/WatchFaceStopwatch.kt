@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.common.RemoteContext
import ee.schimke.composeai.rccreation.compose.action.RemoteAction
import ee.schimke.composeai.rccreation.compose.action.combinedAction
import ee.schimke.composeai.rccreation.compose.action.valueChangeAction
import ee.schimke.composeai.rccreation.compose.layout.RemoteBox
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteTime
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.RemoteRole
import ee.schimke.composeai.rccreation.compose.modifier.clickable
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxSize
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.state.MutableRemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.floor
import ee.schimke.composeai.rccreation.compose.state.max
import ee.schimke.composeai.rccreation.compose.state.rf

/**
 * A stopwatch the document keeps itself: three mutable values a tap changes (see
 * [RemoteStopwatchControl]), so it starts, stops and resets on the watch with no host involved.
 *
 * It counts in seconds of the local day: [now] is the hour and the second of the hour, with the
 * second's fraction. A run that crosses midnight is still counted (the run's own time wraps once
 * round the day), so one uninterrupted run is good for just under 24 hours.
 *
 * Read it through [WatchFaceData.source] and [WatchFaceData.number] by name:
 * - `stopwatch.elapsed` — seconds, as a number;
 * - `stopwatch.seconds`, `stopwatch.minutes`, `stopwatch.hours` — sub-dial fractions over a minute,
 *   30 minutes and 12 hours (as a source), or the whole seconds 0–59, minutes 0–59 and hours shown
 *   (as a number);
 * - `stopwatch.tenths` — the tenth of a second, 0–9 (a number) or 0–1 (a source);
 * - `stopwatch.running` — 1 while it runs, 0 when stopped.
 */
public object WatchFaceStopwatch {
  private val time = RemoteTime()

  /** 1 while running. One instance per document: every reader and control shares it. */
  private val running: MutableRemoteFloat by lazy { mutable(0f) }

  /** Seconds counted before the current run. */
  private val banked: MutableRemoteFloat by lazy { mutable(0f) }

  /** [now] when the current run started. */
  private val startedAt: MutableRemoteFloat by lazy { mutable(0f) }

  private fun mutable(initial: Float): MutableRemoteFloat =
    ee.schimke.composeai.rccreation.compose.state.MutableRemoteFloat(initial)

  /** Seconds since local midnight, with their fraction. */
  public fun now(): RemoteFloat =
    floor(time.Minutes() / 60f) * 3600f + floor(time.Seconds() % 3600f) + time.ContinuousSec() % 1f

  /** 1 while running, 0 when stopped. */
  public fun running(): RemoteFloat = running

  /** Seconds on the stopwatch. */
  public fun elapsed(): RemoteFloat = banked + running * ((now() - startedAt + DAY) % DAY)

  /** The seconds hand's fraction, over a minute. */
  public fun secondsFraction(): RemoteFloat = (elapsed() % 60f) / 60f

  /** The minute register's fraction, over 30 minutes. */
  public fun minutesFraction(): RemoteFloat = (elapsed() % 1800f) / 1800f

  /** The hour register's fraction, over 12 hours. */
  public fun hoursFraction(): RemoteFloat = (elapsed() % 43200f) / 43200f

  /**
   * Starts a stopped stopwatch, stops a running one: banks the run so far, restarts the run's clock
   * and flips [running], in that order, so the same three steps serve both.
   */
  public fun toggle(): RemoteAction = toggle(emptyList())

  /** Back to zero, still running if it was. */
  public fun reset(): RemoteAction = reset(emptyList())

  /**
   * [toggle] while every one of [shown] holds: a control in a hidden branch (a condition or a scene
   * configuration's other option) keeps its tap region, so its action writes each value back
   * unchanged instead.
   */
  internal fun toggle(shown: List<RemoteBoolean>): RemoteAction =
    combinedAction(
      valueChangeAction(banked, gated(shown, elapsed(), banked)),
      valueChangeAction(startedAt, gated(shown, now(), startedAt)),
      valueChangeAction(running, gated(shown, running * -1f + 1f, running)),
    )

  /** [reset] while every one of [shown] holds. */
  internal fun reset(shown: List<RemoteBoolean>): RemoteAction =
    combinedAction(
      valueChangeAction(banked, gated(shown, RemoteFloat(0f), banked)),
      valueChangeAction(startedAt, gated(shown, now(), startedAt)),
    )

  private fun gated(shown: List<RemoteBoolean>, new: RemoteFloat, old: RemoteFloat): RemoteFloat =
    gatedValue(shown, new, old)

  /** The prefix of every stopwatch value name. */
  public const val PREFIX: String = "stopwatch."

  /** The stopwatch value [name] as a 0–1 source, or null when [name] is not one. */
  internal fun source(name: String): RemoteFloat? =
    when (name.removePrefix(PREFIX).takeIf { name.startsWith(PREFIX) }) {
      "seconds" -> secondsFraction()
      "minutes" -> minutesFraction()
      "hours" -> hoursFraction()
      "tenths" -> elapsed() % 1f
      "running" -> running()
      "elapsed" -> secondsFraction()
      else -> null
    }

  /** The stopwatch value [name] as a number for text, or null when [name] is not one. */
  internal fun number(name: String): RemoteFloat? =
    when (name.removePrefix(PREFIX).takeIf { name.startsWith(PREFIX) }) {
      "elapsed" -> elapsed()
      "seconds" -> floor(elapsed() % 60f)
      "minutes" -> floor(elapsed() / 60f % 60f)
      "hours" -> floor(elapsed() / 3600f)
      "tenths" -> floor(elapsed() % 1f * 10f)
      "running" -> running()
      else -> null
    }

  private const val DAY = 86_400f
}

/** What a tap on a [RemoteStopwatchControl] does. */
public enum class StopwatchAction {
  /** A tap starts a stopped stopwatch and stops a running one. */
  TOGGLE,

  /** A tap resets to zero. */
  RESET,
}

/**
 * A pusher for [WatchFaceStopwatch]: a tap region at ([x], [y]), [width] x [height] face pixels,
 * that starts and stops the stopwatch or, as [StopwatchAction.RESET], resets it (a long press would
 * serve better, but the standard profile has no long-click modifier). It draws a disc of [color] in
 * its box (`null` for an invisible region) and, while the stopwatch runs, a ring of [runningColor]
 * round it.
 */
@Composable
@RemoteComposable
public fun RemoteStopwatchControl(
  action: StopwatchAction = StopwatchAction.TOGGLE,
  x: Float = 195f,
  y: Float = 330f,
  width: Float = 60f,
  height: Float = 60f,
  color: Long? = 0x33FFFFFF,
  runningColor: Long? = 0xFFFF5252,
) {
  requireFrame("RemoteStopwatchControl")
  val cx = x + width / 2f
  val cy = y + height / 2f
  val r = minOf(width, height) / 2f
  WatchFaceCanvas {
    if (color != null) drawCircle(fill(color), r.rf, off(cx, cy))
    if (runningColor != null && action == StopwatchAction.TOGGLE) {
      // A ring that shows only while running: scaled by the running flag, 0 or 1.
      val running = WatchFaceStopwatch.running()
      scale(running, running, off(cx, cy)) {
        drawCircle(stroke(runningColor, 3f), (r - 1.5f).coerceAtLeast(1f).rf, off(cx, cy))
      }
    }
  }
  WatchFaceTapRegion(x.rf, y.rf, width.rf, height.rf) { shown ->
    when (action) {
      StopwatchAction.TOGGLE -> WatchFaceStopwatch.toggle(shown)
      StopwatchAction.RESET -> WatchFaceStopwatch.reset(shown)
    }
  }
}

/**
 * A tap region at ([x], [y]), [width] x [height] face pixels in the current frame, whose tap runs
 * what [action] makes. Every bound may be live (an expression, a transform): the region follows it.
 * [action] is handed the branches the region is drawn in (a condition, a scene configuration's
 * option): a region in a hidden branch keeps its place, so its action should change nothing then
 * (see [gatedValue]).
 */
@Composable
@RemoteComposable
internal fun WatchFaceTapRegion(
  x: RemoteFloat,
  y: RemoteFloat,
  width: RemoteFloat,
  height: RemoteFloat,
  action: (shown: List<RemoteBoolean>) -> RemoteAction,
) {
  val frame = requireFrame("WatchFaceTapRegion")
  // The tap region, a box padded in from the face's edges in the player's pixels (face pixels
  // scaled to the window). The groups' moves are applied, live ones too; a group's turn or scale
  // is not, so a region in a turned group is tapped where it would be unturned.
  val scaleX = RemoteFloat(RemoteContext.FLOAT_WINDOW_WIDTH) / frame.width.toFloat()
  val scaleY = RemoteFloat(RemoteContext.FLOAT_WINDOW_HEIGHT) / frame.height.toFloat()
  val moves = frame.transforms.filterIsInstance<WatchFaceTransform.Translate>()
  val boxX = moves.fold(x) { sum, move -> sum + move.x }
  val boxY = moves.fold(y) { sum, move -> sum + move.y }
  val left = max(boxX, 0f)
  val top = max(boxY, 0f)
  val right = max(frame.width.toFloat().rf - boxX - width, 0f)
  val bottom = max(frame.height.toFloat().rf - boxY - height, 0f)
  val shown = frame.transforms.filterIsInstance<WatchFaceTransform.Visible>().map { it.shown }
  val tap = action(shown)
  RemoteBox(
    modifier =
      RemoteModifier.fillMaxSize()
        .padding(scaleX * left, scaleY * top, scaleX * right, scaleY * bottom),
  ) {
    RemoteBox(modifier = RemoteModifier.fillMaxSize().clickable(tap, role = RemoteRole.Button))
  }
}

/** [new] while every one of [shown] holds, else [old]: a hidden region's tap writes back. */
internal fun gatedValue(
  shown: List<RemoteBoolean>,
  new: RemoteFloat,
  old: RemoteFloat,
): RemoteFloat = shown.fold(new) { value, visible -> visible.select(value, old) }
