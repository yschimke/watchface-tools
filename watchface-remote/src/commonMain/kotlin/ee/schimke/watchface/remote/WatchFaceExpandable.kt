package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteCornerRadius
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.rf

/** When each part of a slot's expansion moves, as parts of its state's progress (§5.3). */
public object WatchFaceExpandableDefaults {
  /** The compact content fades out over this window, before the box grows much. */
  public val COMPACT_FADE: ClosedFloatingPointRange<Float> = 0.25f..0.45f

  /** The box grows from the slot to the card over this window. */
  public val MORPH: ClosedFloatingPointRange<Float> = 0.35f..0.85f

  /** The card's content fades in over this window, once the box is nearly full size. */
  public val EXPANDED_FADE: ClosedFloatingPointRange<Float> = 0.75f..1f

  /** The card's colour: a dark panel that reads over most dials. */
  public const val CARD_COLOR: Long = 0xFF1E2A33

  /** The card's corner radius once expanded, face pixels. */
  public const val CORNER_RADIUS: Float = 24f
}

/**
 * A complication slot that grows into a card while [state] (normally [WatchFaceStates.expanded]) is
 * on: a box morphs from the slot's rect ([x], [y], [width] x [height]) to [card], with its corners
 * going from [compactCornerRadius] to [cornerRadius]. The [compact] content (drawn in the parent's
 * coordinates, as the slot itself is) fades out first; the [expanded] content (drawn in the card's
 * own coordinates, at its full size) fades in once the box has nearly grown. Both are clipped to
 * the moving box, so nothing draws outside it mid-morph. [poses] are the slot's own (a slot that
 * rises for an inset, say): the box starts from where they put the slot, scaled about its centre,
 * so the compact slot is never clipped to its rest rect.
 *
 * Every part follows [state]'s gated progress, so a higher-priority state ([WatchFaceStates.
 * prioritized]) draws the card back to the slot as it arrives. WFF plays only [compact].
 */
@Composable
@RemoteComposable
public fun WatchFaceExpandableSlot(
  state: WatchFaceState,
  x: Float,
  y: Float,
  width: Float,
  height: Float,
  card: WatchFaceClipArea,
  cornerRadius: Float = WatchFaceExpandableDefaults.CORNER_RADIUS,
  compactCornerRadius: Float = minOf(width, height) / 2f,
  cardColor: Long = WatchFaceExpandableDefaults.CARD_COLOR,
  poses: List<WatchFacePose> = emptyList(),
  compact: @Composable @RemoteComposable () -> Unit,
  expanded: @Composable @RemoteComposable () -> Unit,
) {
  val morph = gatedStage(state, WatchFaceExpandableDefaults.MORPH)
  val compactShown = gatedStage(state, WatchFaceExpandableDefaults.COMPACT_FADE) * -1f + 1f
  val expandedShown = gatedStage(state, WatchFaceExpandableDefaults.EXPANDED_FADE)
  // The card's panel arrives as the compact content leaves, so the slot never reads as empty.
  val panel = gatedStage(state, WatchFaceExpandableDefaults.COMPACT_FADE)
  // The slot's rect where its own poses put it, scaled about its centre as a slot scales.
  val scale = posed(1f, poses) { it.scale }
  val slotLeft = posed(x, poses) { it.x } + (scale * -1f + 1f) * (width / 2f)
  val slotTop = posed(y, poses) { it.y } + (scale * -1f + 1f) * (height / 2f)
  val left = lerp(slotLeft, card.x, morph)
  val top = lerp(slotTop, card.y, morph)
  val right = lerp(slotLeft + scale * width, card.x + card.width, morph)
  val bottom = lerp(slotTop + scale * height, card.y + card.height, morph)
  val radius = lerp(compactCornerRadius, cornerRadius, morph)
  val frame = requireFrame("WatchFaceExpandableSlot")

  WatchFaceLiveGroup(
    0f.rf,
    0f.rf,
    frame.boxWidth.rf,
    frame.boxHeight.rf,
    frame.boxWidth,
    frame.boxHeight,
    alpha = panel,
  ) {
    WatchFaceCanvas {
      drawRoundRect(
        fill(cardColor),
        RemoteOffset(left, top),
        RemoteSize(right - left, bottom - top),
        RemoteCornerRadius(radius, radius),
      )
    }
  }
  val clipped = frame.plus(listOf(WatchFaceTransform.Clip(left, top, right, bottom)))
  CompositionLocalProvider(LocalWatchFaceFrame provides clipped) {
    WatchFaceLiveGroup(
      0f.rf,
      0f.rf,
      frame.boxWidth.rf,
      frame.boxHeight.rf,
      frame.boxWidth,
      frame.boxHeight,
      alpha = compactShown,
    ) {
      compact()
    }
    WatchFaceLiveGroup(
      card.x.rf,
      card.y.rf,
      card.width.rf,
      card.height.rf,
      card.width,
      card.height,
      alpha = expandedShown,
    ) {
      expanded()
    }
  }
}

/**
 * [state]'s eased stage over [window], held back by every state that outranks it, as a pose's
 * weight is: 0 at rest, 1 once the window has passed with nothing higher on.
 */
internal fun gatedStage(
  state: WatchFaceState,
  window: ClosedFloatingPointRange<Float>,
): RemoteFloat =
  posed(
    0f,
    listOf(
      WatchFacePose(state, x = 1f, windowStart = window.start, windowEnd = window.endInclusive),
    ),
  ) {
    it.x
  }

private fun lerp(from: Float, to: Float, t: RemoteFloat): RemoteFloat =
  if (from == to) from.rf else t * (to - from) + from

private fun lerp(from: RemoteFloat, to: Float, t: RemoteFloat): RemoteFloat =
  from.constantValueOrNull?.let { lerp(it, to, t) } ?: ((from * -1f + to) * t + from)
