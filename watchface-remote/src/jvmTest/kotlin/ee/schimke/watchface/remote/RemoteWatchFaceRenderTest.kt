package ee.schimke.watchface.remote

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import ee.schimke.composeai.rcplayer.compose.RcComposePlayer
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Captures faces to `.rc` and plays them with rc-players' CMP player: the WFF templates straight
 * from their UI Builder design JSON (no WFF XML anywhere), and a face only Remote Compose can draw.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class RemoteWatchFaceRenderTest {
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

  private fun ImageBitmap.distinctColours(): Int {
    val map = toPixelMap()
    return (0 until height step 3)
      .flatMap { y -> (0 until width step 3).map { x -> map[x, y] } }
      .distinct()
      .size
  }

  private fun ImageBitmap.at(x: Int, y: Int) = toPixelMap()[x, y]

  private fun save(name: String, image: ImageBitmap) {
    val dir = System.getProperty("watchface.remote.renders") ?: return
    val png = Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!
    File(dir).apply { mkdirs() }.resolve("$name.png").writeBytes(png.bytes)
  }

  private fun template(
    name: String,
    dir: File = catalogDir,
  ): Pair<ByteArray, List<WatchFaceTreeNote>> {
    val notes = mutableListOf<WatchFaceTreeNote>()
    val tree = designTree(dir.resolve("ui-builder/designs/$name.json"))
    val bytes = runBlocking { captureRemoteWatchFace(tree, size) { notes += it } }
    return bytes to notes
  }

  @Test
  fun theAnalogTemplatePlaysWithoutWffXml() {
    val (bytes, notes) = template("analog-watch-face")
    val image = play(bytes)
    save("analog-watch-face", image)
    assertTrue(image.distinctColours() > 8, "the analog face drew almost nothing")
    // The cap at the centre is white; the corner is outside the circular clip.
    assertTrue(image.at(225, 225).red > 0.9f, "no hand cap at the centre: ${image.at(225, 225)}")
    assertTrue(image.at(2, 2).alpha < 0.1f || image.at(2, 2).red < 0.05f, "the face is not clipped")
    assertTrue(notes.none { it.message.contains("unknown") }, "$notes")
  }

  @Test
  fun theDigitalTemplatePlaysWithoutWffXml() {
    val (bytes, notes) = template("digital-watch-face")
    val image = play(bytes)
    save("digital-watch-face", image)
    assertTrue(image.distinctColours() > 8, "the digital face drew almost nothing")
    // The blue ring at the top of the bezel.
    val ring = image.at(225, 18)
    assertTrue(ring.blue > 0.8f && ring.red < 0.5f, "no ring: $ring")
    assertTrue(notes.none { it.message.contains("unknown") }, "$notes")
  }

  @Test
  fun theRemoteTemplateMixesWffAndRemoteOnlyComponents() {
    val (bytes, notes) = template("remote-watch-face", remoteCatalogDir)
    val image = play(bytes)
    save("remote-watch-face-template", image)
    assertTrue(image.distinctColours() > 12, "the remote template drew almost nothing")
    assertTrue(notes.none { it.message.contains("unknown") }, "$notes")
  }

  @Test
  fun aRemoteOnlyFacePlays() {
    val bytes = runBlocking {
      captureRemoteWatchFace(size) {
        RemoteWatchFace(backgroundColor = 0xFF101418) {
          RemoteTickRing()
          RemoteDayProgressRing(radius = 170f)
          RemoteProgressRing(
            ee.schimke.composeai.rccreation.compose.state.RemoteFloat.createNamedRemoteFloat(
              "steps.fraction",
              0.62f,
            ),
            radius = 150f,
            color = 0xFF9CCC65,
          )
          RemoteCurvedText("REMOTE COMPOSE", radius = 196f, fontSize = 20f, color = 0xFFB0BEC5)
          WatchFaceTimeText("HH:mm", 0f, 175f, 450f, 100f, fontSize = 88f)
          RemoteWorldClock("UTC", 0f, 125f, 270f, 200f, 40f, fontSize = 26f, color = 0xFF80DEEA)
          WatchFaceClockHand(WatchFaceHand.HOUR, 219f, 115f, 12f, 120f)
          WatchFaceClockHand(WatchFaceHand.MINUTE, 221f, 60f, 8f, 175f, color = 0xFFE3F2FD)
          RemoteSecondsTrail()
        }
      }
    }
    val image = play(bytes)
    save("remote-only-watch-face", image)
    assertTrue(image.distinctColours() > 12, "the remote-only face drew almost nothing")
    // The step ring's track and fill sit at radius 150 to the right of the centre.
    val step = image.at(225 + 150, 225)
    assertTrue(step.green > step.red, "no step progress ring at 3 o'clock: $step")
  }
}
