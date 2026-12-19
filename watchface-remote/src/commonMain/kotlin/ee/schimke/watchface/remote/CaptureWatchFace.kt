package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import ee.schimke.composeai.rccreation.common.Profile
import ee.schimke.composeai.rccreation.common.RcPlatformProfiles
import ee.schimke.composeai.rccreation.common.RcProfiles
import ee.schimke.composeai.rccreation.compose.capture.RemoteCreationDisplayInfo
import ee.schimke.composeai.rccreation.compose.capture.captureCommonRemoteDocument
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/** The Remote Compose profiles a watch face is captured under. */
public object WatchFaceProfiles {
  /**
   * Exactly the operations a released AndroidX player reads, at the current document level. Curved
   * text falls back to placing each glyph itself under it. A document captured under [STANDARD] is
   * brought down to this by rc-players' `adaptTo(RcTargetProfiles.ANDROIDX)`.
   */
  public val PORTABLE: Profile = RcPlatformProfiles.ANDROIDX

  /**
   * [PORTABLE] plus `DrawTextOnCircle`, which AndroidX's writer can produce but its released
   * players register no reader for (androidx-main enabled one in `79a5f0ae90c`). The players wft
   * draws with read it, and curved text set from the font reads better than glyphs placed by an
   * estimated advance. Every WFF component draws under it.
   */
  public val STANDARD: Profile = withTextOnCircle(PORTABLE)

  /**
   * [STANDARD] plus AndroidX's experimental operations, for a design's own components that use
   * them. Every component in this library draws under [STANDARD].
   */
  public val EXPERIMENTAL: Profile =
    withTextOnCircle(
      Profile(
        PORTABLE.apiLevel,
        PORTABLE.operationsProfiles or RcProfiles.PROFILE_EXPERIMENTAL,
        PORTABLE.profileFactory,
      ),
    )

  private fun withTextOnCircle(base: Profile): Profile {
    val operations = base.supportedOperations + DRAW_TEXT_ON_CIRCLE
    return Profile(
      base.apiLevel,
      base.operationsProfiles,
      Profile.SupportedOperationsProvider { operations },
      base.profileFactory,
    )
  }
}

/**
 * Captures a watch face to `.rc` bytes, on any target the creation stack runs on — the browser
 * included — so a design becomes a Remote Compose document without a device or a WFF runtime.
 * [sizePx] is the square document's size; the face scales to whatever size a player gives it.
 */
public suspend fun captureRemoteWatchFace(
  sizePx: Int = WatchFaceDefaults.SIZE,
  densityDpi: Int = 320,
  profile: Profile = WatchFaceProfiles.STANDARD,
  content: @Composable @RemoteComposable () -> Unit,
): ByteArray =
  captureCommonRemoteDocument(
    RemoteCreationDisplayInfo(sizePx, sizePx, densityDpi),
    profile = profile,
    // Bitmaps, a complication slot's placeholder image included, are written inline as PNG.
    encodePng = ::encodePng,
    content = content,
  )

private fun encodePng(image: ImageBitmap): ByteArray? =
  Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes

/**
 * Captures a [WatchFaceNode] tree; [onNote] hears what Remote Compose could not play exactly.
 * [images] are the design's own bitmaps by named-bitmap name ([RemoteWatchFaceTree]).
 */
public suspend fun captureRemoteWatchFace(
  root: WatchFaceNode,
  sizePx: Int = WatchFaceDefaults.SIZE,
  densityDpi: Int = 320,
  images: Map<String, ImageBitmap> = emptyMap(),
  onNote: (WatchFaceTreeNote) -> Unit = {},
): ByteArray =
  captureRemoteWatchFace(sizePx, densityDpi) {
    RemoteWatchFaceTree(root, images, onNote)
  }

/** Every component id in this tree, the root's included. */
public fun WatchFaceNode.componentIds(): Set<String> = buildSet {
  fun visit(node: WatchFaceNode) {
    add(node.component)
    node.slots.values.flatten().forEach(::visit)
  }
  visit(this@componentIds)
}
