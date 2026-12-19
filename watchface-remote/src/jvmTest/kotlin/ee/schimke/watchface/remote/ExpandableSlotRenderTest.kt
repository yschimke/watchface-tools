package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import ee.schimke.composeai.rcplayer.runtime.RcNamedValue
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * An `rc/expandable-slot` played by rc-player, its host values set before the first frame, so each
 * frame shows a settled pose: the compact slot at rest, the card once expanded.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class ExpandableSlotRenderTest {
  private val size = 450

  private fun capture(content: @Composable () -> Unit): ByteArray = runBlocking {
    captureRemoteWatchFace(size) {
      RemoteWatchFace(backgroundColor = 0xFF000000, clipCircle = false) { content() }
    }
  }

  private fun play(bytes: ByteArray, values: Map<String, Float> = emptyMap()): ImageBitmap {
    lateinit var image: ImageBitmap
    runSkikoComposeUiTest(Size(size.toFloat(), size.toFloat()), Density(1f)) {
      val named = mutableStateMapOf<String, RcNamedValue>()
      values.forEach { (name, value) -> named["USER:$name"] = RcNamedValue.FloatValue(value) }
      setContent { FrozenPlayer(bytes, named) }
      waitForIdle()
      image = onRoot().captureToImage()
    }
    return image
  }

  private val expanded = mapOf(WatchFaceStates.expandedName(2) to 1f)
  private val inset = mapOf(WatchFaceStates.INSET_BOTTOM to 150f)

  private fun ImageBitmap.at(x: Int, y: Int): Color = toPixelMap()[x, y]

  private fun Color.isNear(argb: Long): Boolean {
    val other = Color(argb)
    return abs(red - other.red) < 0.05f &&
      abs(green - other.green) < 0.05f &&
      abs(blue - other.blue) < 0.05f
  }

  @Composable
  private fun Square(x: Float, y: Float, color: Long) {
    WatchFacePartDraw(WatchFaceShape.RECTANGLE, x, y, 50f, 50f, fill = WatchFacePaint.fill(color))
  }

  /** Slot 2 at (100, 300), 50 x 50, red; its card at (50, 100), 350 x 200, with a green square. */
  private fun face(states: (WatchFaceState) -> WatchFaceState = { it }) = capture {
    WatchFaceExpandableSlot(
      state = states(WatchFaceStates.expanded(slot = 2)),
      x = 100f,
      y = 300f,
      width = 50f,
      height = 50f,
      card = WatchFaceClipArea(50f, 100f, 350f, 200f),
      cardColor = BLUE,
      compact = { Square(100f, 300f, RED) },
      expanded = { Square(0f, 0f, GREEN) },
    )
  }

  @Test
  fun atRestOnlyTheCompactSlotDraws() {
    val image = play(face())
    assertTrue(image.at(125, 325).isNear(RED), "the compact slot")
    assertTrue(image.at(75, 125).isNear(0xFF000000), "no card content")
    assertTrue(image.at(300, 250).isNear(0xFF000000), "no card panel")
  }

  @Test
  fun anExpandedSlotIsACardWithItsContent() {
    val image = play(face(), expanded)
    assertTrue(image.at(75, 125).isNear(GREEN), "the card's content, in the card's coordinates")
    assertTrue(image.at(300, 250).isNear(BLUE), "the card's panel")
    assertTrue(
      image.at(125, 325).isNear(0xFF000000),
      "the compact slot faded out, outside the card",
    )
    assertTrue(image.at(30, 200).isNear(0xFF000000), "nothing outside the card")
  }

  @Test
  fun aHigherStateDrawsTheCardBack() {
    val bytes = face { WatchFaceStates.prioritized(WatchFaceStates.insetBottom(), it)[1] }
    val image = play(bytes, expanded + inset)
    assertTrue(image.at(125, 325).isNear(RED), "the compact slot is back while the inset is on")
    assertTrue(image.at(300, 250).isNear(0xFF000000), "and the card is gone")
  }

  @Test
  fun aPosedSlotIsNotClippedToItsRestRect() {
    // The slot rises from y 300 to 150 in the inset; with the slot not expanded, it draws there.
    val bytes = capture {
      val (inset, expand) =
        WatchFaceStates.prioritized(WatchFaceStates.insetBottom(), WatchFaceStates.expanded(2))
      val poses = listOf(WatchFacePose(inset, y = 150f))
      WatchFaceExpandableSlot(
        state = expand,
        x = 100f,
        y = 300f,
        width = 50f,
        height = 50f,
        card = WatchFaceClipArea(50f, 100f, 350f, 200f),
        cardColor = BLUE,
        poses = poses,
        compact = {
          WatchFaceGroup(x = 100f, y = 300f, width = 50f, height = 50f, poses = poses) {
            Square(0f, 0f, RED)
          }
        },
        expanded = { Square(0f, 0f, GREEN) },
      )
    }
    assertTrue(play(bytes).at(125, 325).isNear(RED), "at rest")
    assertTrue(
      play(bytes, inset).at(125, 175).isNear(RED),
      "risen with its pose, inside the moved clip",
    )
    assertTrue(
      play(bytes, inset + expanded).at(125, 175).isNear(RED),
      "and there while the inset outranks the card",
    )
  }

  @Test
  fun aDesignsSlotMovedByATransformIsNotClippedAway() {
    // A <Transform> moves the slot from y 300 to 150; the compact slot draws there, at rest.
    val layout =
      WatchFaceNode(
        "layout",
        "wff/complication",
        emptyMap(),
        mapOf("content" to listOf(redSquare("red", 0, 0))),
      )
    val moved = WatchFaceNode("moved", "wff/transform", mapOf("target" to "y", "value" to "150"))
    val slot =
      WatchFaceNode(
        "slot",
        "wff/complication-slot",
        mapOf("slotId" to "2", "x" to "100", "y" to "300", "width" to "50", "height" to "50"),
        mapOf("variants" to listOf(layout, moved)),
      )
    val bytes = runBlocking {
      captureRemoteWatchFace(expandableScene(slot, redSquare("content", 0, 0)), size) {}
    }
    val image = play(bytes)
    assertTrue(image.at(125, 175).isNear(RED), "the slot drew where its transform put it")
    assertTrue(image.at(125, 325).isNear(0xFF000000), "and not where it was authored")
  }

  @Test
  fun aDesignsExpandableSlotGrowsIntoItsCard() {
    val notes = mutableListOf<WatchFaceTreeNote>()
    val slot =
      WatchFaceNode(
        "slot",
        "wff/complication-slot",
        mapOf("slotId" to "2", "x" to "100", "y" to "300", "width" to "50", "height" to "50"),
      )
    val content =
      WatchFaceNode(
        "content",
        "wff/part-draw",
        mapOf(
          "shape" to "RECTANGLE",
          "x" to "0",
          "y" to "0",
          "width" to "50",
          "height" to "50",
          "fillColor" to "#ff00ff00",
        ),
      )
    val root =
      WatchFaceNode(
        "scene",
        "wff/scene",
        mapOf("width" to "450", "height" to "450", "clipShape" to "NONE"),
        mapOf(
          "content" to
            listOf(
              WatchFaceNode(
                "expandable",
                "rc/expandable-slot",
                mapOf(
                  "cardX" to "50",
                  "cardY" to "100",
                  "cardWidth" to "350",
                  "cardHeight" to "200",
                  "cardColor" to "#ff0000ff",
                ),
                mapOf("compact" to listOf(slot), "expanded" to listOf(content)),
              ),
            ),
        ),
      )
    val bytes = runBlocking { captureRemoteWatchFace(root, size) { notes += it } }
    assertTrue(notes.none { "expandable" in it.message }, "$notes")
    assertTrue(play(bytes).at(300, 250).isNear(0xFF000000), "no card at rest")
    val image = play(bytes, expanded)
    assertTrue(image.at(75, 125).isNear(GREEN), "the card's content")
    assertTrue(image.at(300, 250).isNear(BLUE), "the card's panel")
    assertEquals(
      WatchFaceAdaptive(expandable = listOf(WatchFaceAdaptive.Expandable(2, 450))),
      WatchFaceAdaptive.of(root),
      "the host may expand slot 2",
    )
  }

  private fun redSquare(id: String, x: Int, y: Int) =
    WatchFaceNode(
      id,
      "wff/part-draw",
      mapOf(
        "shape" to "RECTANGLE",
        "x" to "$x",
        "y" to "$y",
        "width" to "50",
        "height" to "50",
        "fillColor" to "#ffff0000",
      ),
    )

  private fun expandableScene(slot: WatchFaceNode, content: WatchFaceNode) =
    WatchFaceNode(
      "scene",
      "wff/scene",
      mapOf("width" to "450", "height" to "450", "clipShape" to "NONE"),
      mapOf(
        "content" to
          listOf(
            WatchFaceNode(
              "expandable",
              "rc/expandable-slot",
              mapOf("cardX" to "50", "cardY" to "100", "cardWidth" to "350", "cardHeight" to "200"),
              mapOf("compact" to listOf(slot), "expanded" to listOf(content)),
            ),
          ),
      ),
    )

  private companion object {
    const val RED = 0xFFFF0000
    const val GREEN = 0xFF00FF00
    const val BLUE = 0xFF0000FF
  }
}
