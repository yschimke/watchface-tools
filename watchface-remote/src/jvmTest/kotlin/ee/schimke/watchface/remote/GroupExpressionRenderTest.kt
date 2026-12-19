package ee.schimke.watchface.remote

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.rf
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * A [WatchFaceGroup] placed, scaled and clipped by expressions rather than constants: what a face
 * needs to move content from a named value the host sets. A named value plays at its default here,
 * which is enough to show the expression reaches the transform.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class GroupExpressionRenderTest {
  private val size = 450

  private fun capture(content: @androidx.compose.runtime.Composable () -> Unit): ByteArray =
    runBlocking {
      captureRemoteWatchFace(size) {
        RemoteWatchFace(backgroundColor = 0xFF000000, clipCircle = false) { content() }
      }
    }

  private fun play(bytes: ByteArray): ImageBitmap {
    lateinit var image: ImageBitmap
    runSkikoComposeUiTest(Size(size.toFloat(), size.toFloat()), Density(1f)) {
      setContent { FrozenPlayer(bytes) }
      waitForIdle()
      image = onRoot().captureToImage()
    }
    return image
  }

  private fun ImageBitmap.isRed(x: Int, y: Int): Boolean {
    val c = toPixelMap()[x, y]
    return c.red > 0.8f && c.green < 0.2f && c.blue < 0.2f
  }

  /** A 50 x 50 red square at the group's origin. */
  @androidx.compose.runtime.Composable
  private fun Square() {
    WatchFacePartDraw(WatchFaceShape.RECTANGLE, 0f, 0f, 50f, 50f, fill = WatchFacePaint.fill(RED))
  }

  @Test
  fun aNamedValueMovesTheGroup() {
    val image =
      play(
        capture {
          WatchFaceGroup(
            x = RemoteFloat.createNamedRemoteFloat("test.offsetX", 200f),
            y = RemoteFloat.createNamedRemoteFloat("test.offsetY", 300f),
            width = 50f,
            height = 50f,
          ) {
            Square()
          }
        },
      )
    assertTrue(image.isRed(225, 325), "the square follows the named offset")
    assertTrue(!image.isRed(25, 25), "nothing is left at the origin")
  }

  @Test
  fun aNamedValueScalesTheGroupAboutItsPivot() {
    val scale = RemoteFloat.createNamedRemoteFloat("test.scale", 2f)
    val image =
      play(
        capture {
          WatchFaceGroup(
            x = 200f.rf,
            y = 200f.rf,
            width = 50f,
            height = 50f,
            scaleX = scale,
            scaleY = scale,
          ) {
            Square()
          }
        },
      )
    // Doubled about its centre (225, 225), the square spans 175..275.
    assertTrue(image.isRed(180, 180), "the scaled square reaches its new corner")
    assertTrue(image.isRed(270, 270), "and its opposite corner")
    assertTrue(!image.isRed(170, 170), "and no further")
  }

  @Test
  fun anExpressionGroupClipsItsChildrenWhereItMoves() {
    val image =
      play(
        capture {
          WatchFaceGroup(
            x = RemoteFloat.createNamedRemoteFloat("test.offsetX", 100f),
            y = 100f.rf,
            width = 50f,
            height = 50f,
            clipArea = WatchFaceClipArea(0f, 0f, 25f, 50f),
          ) {
            Square()
          }
        },
      )
    assertTrue(image.isRed(110, 125), "the clipped half draws at the moved position")
    assertTrue(!image.isRed(140, 125), "the other half is clipped")
  }

  @Test
  fun constantExpressionsDrawTheSameDocumentAsFloats() {
    val floats = capture {
      WatchFaceGroup(x = 120f, y = 80f, width = 50f, height = 50f, scaleX = 1.5f, scaleY = 1.5f) {
        Square()
      }
    }
    val expressions = capture {
      WatchFaceGroup(
        x = 120f.rf,
        y = 80f.rf,
        width = 50f,
        height = 50f,
        scaleX = 1.5f.rf,
        scaleY = 1.5f.rf,
      ) {
        Square()
      }
    }
    assertContentEquals(floats, expressions)
  }

  private companion object {
    const val RED = 0xFFFF0000
  }
}
