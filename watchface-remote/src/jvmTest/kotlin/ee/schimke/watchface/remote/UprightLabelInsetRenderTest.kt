package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import ee.schimke.composeai.rccreation.compose.state.rf
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * An upright rim label keeps the same clearance from the rim at three and nine o'clock as at
 * twelve: a wide label is pulled in by its own half-width there, so it does not run into the ticks
 * outside it. Fixed rings and rings turned by a value alike.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class UprightLabelInsetRenderTest {
  private val size = 450
  private val centre = size / 2
  private val radius = 180f
  private val wide = "8888"

  private fun render(content: @Composable () -> Unit): ImageBitmap {
    val bytes = runBlocking {
      captureRemoteWatchFace(size) {
        RemoteWatchFace(backgroundColor = 0xFF000000, clipCircle = false) { content() }
      }
    }
    lateinit var image: ImageBitmap
    runSkikoComposeUiTest(Size(size.toFloat(), size.toFloat()), Density(1f)) {
      setContent { FrozenPlayer(bytes) }
      waitForIdle()
      image = onRoot().captureToImage()
    }
    return image
  }

  /** The lit bounds: left, top, right, bottom. */
  private fun ImageBitmap.litBounds(): IntArray {
    val pixels = toPixelMap()
    var l = width
    var t = height
    var r = -1
    var b = -1
    for (x in 0 until width) for (y in 0 until height) {
      val c = pixels[x, y]
      if (c.red + c.green + c.blue > 0.6f) {
        if (x < l) l = x
        if (x > r) r = x
        if (y < t) t = y
        if (y > b) b = y
      }
    }
    assertTrue(r >= 0, "nothing drawn")
    return intArrayOf(l, t, r, b)
  }

  /** How far the label's outer edge reaches from the centre at twelve o'clock. */
  private fun reachAtTwelve(): Int {
    val atTwelve = render { RemoteScaleLabels(labels = wide, radius = radius, fontSize = 40f) }
    val b = atTwelve.litBounds()
    return centre - b[1]
  }

  private fun assertSameReach(label: String, reach: Int, twelve: Int) {
    assertTrue(
      abs(reach - twelve) <= 3,
      "$label reaches $reach px from the centre, the label at twelve $twelve px",
    )
  }

  @Test
  fun aWideLabelAtThreeClearsTheRimAsAtTwelve() {
    val twelve = reachAtTwelve()
    val atThree = render {
      RemoteScaleLabels(labels = wide, radius = radius, fontSize = 40f, startAngle = 90f)
    }
      .litBounds()
    assertSameReach("At three, the label", atThree[2] - centre, twelve)
    val atNine = render {
      RemoteScaleLabels(labels = wide, radius = radius, fontSize = 40f, startAngle = 270f)
    }
      .litBounds()
    assertSameReach("At nine, the label", centre - atNine[0], twelve)
  }

  @Test
  fun aTurnedRingPullsItsLabelInAtThree() {
    val twelve = reachAtTwelve()
    val turned = render {
      RemoteScaleLabels(labels = wide, radius = radius, fontSize = 40f, rotation = 0.25f.rf)
    }
      .litBounds()
    assertSameReach("Turned to three, the label", turned[2] - centre, twelve)
  }

  @Test
  fun numeralsAtThreeAndNineClearTheRimAsTwelveDoes() {
    val ring = render {
      RemoteNumeralRing(set = NumeralSet.CARDINAL, radius = radius, fontSize = 40f)
    }
      .litBounds()
    val twelve = centre - ring[1]
    assertSameReach("The 3", ring[2] - centre, twelve)
    assertSameReach("The 9", centre - ring[0], twelve)
  }
}
