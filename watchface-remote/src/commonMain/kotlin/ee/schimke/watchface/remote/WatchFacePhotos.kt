@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import ee.schimke.composeai.rccreation.compose.action.valueChangeAction
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.state.MutableRemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteImageBitmap
import ee.schimke.composeai.rccreation.compose.state.rf

/**
 * The photos a design ships for photos configuration [id], `watchface.photos.<id>.0`, `.1`, … in
 * order, up to the first index it leaves out.
 */
internal fun designPhotos(id: String, context: TreeContext): List<String> =
  generateSequence(0) { it + 1 }
    .map { WatchFaceData.photo(id, it) }
    .takeWhile { it in context.images }
    .toList()

/**
 * [photos] in [box], one at a time: a counter the document keeps itself picks the one drawn, and a
 * tap on the box steps it to the next, round to the first, with no host involved (the stopwatch's
 * mechanism). Each photo stays a named bitmap a host may replace.
 */
@Composable
@RemoteComposable
internal fun TappedPhotos(
  photos: List<RemoteImageBitmap>,
  box: LiveBox,
  alpha: Float,
  tint: RemoteColor?,
) {
  val frame = requireFrame("TappedPhotos")
  val shownIndex = remember { MutableRemoteFloat(0f) }
  for ((index, photo) in photos.withIndex()) {
    WatchFaceLiveGroup(
      x = 0f.rf,
      y = 0f.rf,
      width = frame.boxWidth.rf,
      height = frame.boxHeight.rf,
      boxWidth = frame.boxWidth,
      boxHeight = frame.boxHeight,
      shown = shownIndex.isEqualTo(index.toFloat().rf),
    ) {
      WatchFaceCanvas { drawLiveImage(photo, box, alpha, tint) }
    }
  }
  // The tap region is the box's constant part, as a stopwatch pusher's.
  WatchFaceTapRegion(
    box.x.constantValueOrNull ?: 0f,
    box.y.constantValueOrNull ?: 0f,
    box.width.constantValueOrNull ?: frame.boxWidth,
    box.height.constantValueOrNull ?: frame.boxHeight,
  ) { shown ->
    valueChangeAction(
      shownIndex,
      gatedValue(shown, (shownIndex + 1f) % photos.size.toFloat(), shownIndex),
    )
  }
}
