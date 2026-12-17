package ee.schimke.watchface.remote

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import ee.schimke.composeai.rcplayer.compose.RcComposePlayer
import ee.schimke.watchface.remote.generated.AnalogWatchFace
import ee.schimke.watchface.remote.generated.DigitalWatchFace
import ee.schimke.watchface.remote.generated.RemoteComposeWatchFace
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * The Kotlin compose-ui-builder's `WatchFaceRemoteComposeExporter` writes for its watch face
 * fixtures (copied under `generated/` from its the `.rc.kt` goldens under
 * `docs/design/fixtures/ui-builder`) compiles against this library and draws what
 * [RemoteWatchFaceTree] draws for the same design: the source export and the run-time interpreter
 * are one mapping.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class GeneratedSourceTest {
  private val size = 450

  private fun play(bytes: ByteArray): ImageBitmap {
    lateinit var image: ImageBitmap
    runSkikoComposeUiTest(Size(size.toFloat(), size.toFloat()), Density(1f)) {
      setContent { RcComposePlayer(bytes, Modifier.fillMaxSize()) }
      waitForIdle()
      image = onRoot().captureToImage()
    }
    return image
  }

  /** The share of sampled pixels whose colour differs noticeably between [a] and [b]. */
  private fun difference(a: ImageBitmap, b: ImageBitmap): Double {
    val pa = a.toPixelMap()
    val pb = b.toPixelMap()
    var differ = 0
    var total = 0
    for (y in 0 until size step 2) for (x in 0 until size step 2) {
      val ca = pa[x, y]
      val cb = pb[x, y]
      total++
      if (abs(ca.red - cb.red) + abs(ca.green - cb.green) + abs(ca.blue - cb.blue) > 0.15f) differ++
    }
    return differ.toDouble() / total
  }

  private fun assertSame(name: String, generated: ByteArray, tree: WatchFaceNode) {
    val a = play(generated)
    val b = play(runBlocking { captureRemoteWatchFace(tree, size) })
    // Both read the live clock; a second hand may move between the two captures.
    val d = difference(a, b)
    assertTrue(
      d < 0.01,
      "$name: generated source and interpreter differ on ${"%.2f".format(d * 100)}%",
    )
  }

  @Test
  fun theGeneratedAnalogFaceMatchesTheInterpreter() {
    assertSame(
      "analog",
      runBlocking { captureRemoteWatchFace(size) { AnalogWatchFace() } },
      designTree(catalogDir.resolve("ui-builder/designs/analog-watch-face.json")),
    )
  }

  @Test
  fun theGeneratedDigitalFaceMatchesTheInterpreter() {
    assertSame(
      "digital",
      runBlocking { captureRemoteWatchFace(size) { DigitalWatchFace() } },
      designTree(catalogDir.resolve("ui-builder/designs/digital-watch-face.json")),
    )
  }

  @Test
  fun theGeneratedRemoteFaceMatchesTheInterpreter() {
    assertSame(
      "remote",
      runBlocking { captureRemoteWatchFace(size) { RemoteComposeWatchFace() } },
      designTree(remoteCatalogDir.resolve("ui-builder/designs/remote-watch-face.json")),
    )
  }
}
