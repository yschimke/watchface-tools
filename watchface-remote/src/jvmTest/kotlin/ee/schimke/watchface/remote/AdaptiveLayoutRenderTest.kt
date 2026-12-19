package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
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
import ee.schimke.composeai.rcplayer.runtime.RcNamedValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * Phase 1 of `docs/design/adaptive-layout.md`: the bottom-inset state. A host sets
 * `watchface.inset.bottom` and groups move into their pose, from the composables and from a design
 * tree. The host's value is set before the first frame here, so the document opens in the pose
 * (Remote Compose animates only later changes); the motion itself is the player's tween.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class AdaptiveLayoutRenderTest {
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

  private fun inset(height: Float) = mapOf(WatchFaceStates.INSET_BOTTOM to height)

  private fun ImageBitmap.isRed(x: Int, y: Int): Boolean {
    val c = toPixelMap()[x, y]
    return c.red > 0.8f && c.green < 0.2f && c.blue < 0.2f
  }

  private fun ImageBitmap.litIn(x: IntRange, y: IntRange): Int {
    val pixels = toPixelMap()
    var lit = 0
    for (px in x) for (py in y) {
      val c = pixels[px, py]
      if (c.red + c.green + c.blue > 0.2f) lit++
    }
    return lit
  }

  @Composable
  private fun Square() {
    WatchFacePartDraw(WatchFaceShape.RECTANGLE, 0f, 0f, 50f, 50f, fill = WatchFacePaint.fill(RED))
  }

  /** A 50 x 50 square at (100, 300) that rises to y 150 in the bottom inset. */
  private fun risingSquare(windowStart: Float = 0f) = capture {
    val inset = WatchFaceStates.insetBottom()
    WatchFaceGroup(
      x = 100f,
      y = 300f,
      width = 50f,
      height = 50f,
      poses = listOf(WatchFacePose(inset, y = 150f, windowStart = windowStart)),
    ) {
      Square()
    }
  }

  @Test
  fun aGroupStaysAtRestWithoutAnInset() {
    val image = play(risingSquare())
    assertTrue(image.isRed(125, 325), "the square is at rest")
    assertTrue(!image.isRed(125, 175), "and not in its inset pose")
  }

  @Test
  fun aGroupMovesIntoItsPoseWhenTheHostClaimsTheBottom() {
    val image = play(risingSquare(), inset(150f))
    assertTrue(image.isRed(125, 175), "the square rose to its inset pose")
    assertTrue(!image.isRed(125, 325), "and left the strip")
  }

  @Test
  fun aSmallerInsetMovesTheGroupThatShareOfTheWay() {
    // Half the authored 150: stage 0.5, and smoothstep(0.5) is 0.5, so y = 225.
    val image = play(risingSquare(), inset(75f))
    assertTrue(image.isRed(125, 250), "the square is halfway")
    assertTrue(!image.isRed(125, 215) && !image.isRed(125, 285), "and only halfway")
  }

  @Test
  fun aPoseWaitsForItsWindow() {
    // A window from 0.5: half the inset has not reached it, so the square is still at rest.
    val image = play(risingSquare(windowStart = 0.5f), inset(75f))
    assertTrue(image.isRed(125, 325), "the square waits for its window")
  }

  @Test
  fun aPoseFadesItsGroupOut() {
    val faded = capture {
      val inset = WatchFaceStates.insetBottom()
      WatchFaceGroup(
        x = 100f,
        y = 300f,
        width = 50f,
        height = 50f,
        poses = listOf(WatchFacePose(inset, alpha = 0f)),
      ) {
        Square()
      }
    }
    assertTrue(play(faded).isRed(125, 325), "opaque at rest")
    assertTrue(!play(faded, inset(150f)).isRed(125, 325), "gone in the inset")
    val half = play(faded, inset(75f)).toPixelMap()[125, 325]
    assertTrue(half.red in 0.3f..0.7f, "half faded halfway: ${half.red}")
  }

  @Test
  fun aDesignsStateVariantFadesItsGroup() {
    val (bytes, notes) = treeFace(mapOf("state" to "inset.bottom", "alpha" to "0"))
    assertEquals(emptyList(), notes)
    assertTrue(play(bytes).isRed(125, 325), "opaque at rest")
    assertTrue(!play(bytes, inset(100f)).isRed(125, 325), "faded out in the inset")
  }

  @Test
  fun anEarlierStateHoldsALaterOneBack() {
    // Both states fully on: the first pose wins outright, and the second adds nothing.
    val first = WatchFaceState("first", 1f.rf)
    val second = WatchFaceState("second", 1f.rf)
    val image =
      play(
        capture {
          WatchFaceGroup(
            x = 100f,
            y = 300f,
            width = 50f,
            height = 50f,
            poses = listOf(WatchFacePose(first, y = 150f), WatchFacePose(second, y = 50f)),
          ) {
            Square()
          }
        },
      )
    assertTrue(image.isRed(125, 175), "the first state's pose")
    assertTrue(!image.isRed(125, 75) && !image.isRed(125, 325), "no blend past it")
  }

  private fun expanded(slot: Int) = mapOf(WatchFaceStates.expandedName(slot) to 1f)

  /** A square at (100, 300) that rises to y 150 while slot 2 is expanded, gated as [states] are. */
  private fun expandingSquare(states: (WatchFaceState) -> WatchFaceState = { it }) = capture {
    val expand = states(WatchFaceStates.expanded(slot = 2))
    WatchFaceGroup(
      x = 100f,
      y = 300f,
      width = 50f,
      height = 50f,
      poses = listOf(WatchFacePose(expand, y = 150f)),
    ) {
      Square()
    }
  }

  @Test
  fun aGroupMovesWhileItsSlotIsExpanded() {
    val bytes = expandingSquare()
    assertTrue(play(bytes).isRed(125, 325), "at rest")
    assertTrue(play(bytes, expanded(2)).isRed(125, 175), "risen while slot 2 is expanded")
    assertTrue(play(bytes, expanded(3)).isRed(125, 325), "another slot's update leaves it be")
  }

  @Test
  fun anInsetOutranksAnExpandedSlotEvenWithoutAPose() {
    // The square has no inset pose, but an inset outranks slot 2: it yields, back to rest.
    val bytes = expandingSquare { expand ->
      WatchFaceStates.prioritized(WatchFaceStates.insetBottom(), expand)[1]
    }
    assertTrue(play(bytes, expanded(2)).isRed(125, 175), "risen while only slot 2 is expanded")
    assertTrue(
      play(bytes, expanded(2) + inset(150f)).isRed(125, 325),
      "back at rest while the inset is on",
    )
  }

  private fun scene(vararg content: WatchFaceNode) =
    WatchFaceNode(
      "scene",
      "wff/scene",
      mapOf("width" to "450", "height" to "450", "clipShape" to "NONE"),
      mapOf("content" to content.toList()),
    )

  private fun treeFace(
    vararg variants: Map<String, String>,
  ): Pair<ByteArray, List<WatchFaceTreeNote>> {
    val notes = mutableListOf<WatchFaceTreeNote>()
    val root =
      scene(
        WatchFaceNode("states", "rc/layout-states", mapOf("insetBottom" to "100")),
        WatchFaceNode(
          "group",
          "wff/group",
          emptyMap(),
          mapOf(
            "content" to
              listOf(
                WatchFaceNode(
                  "square",
                  "wff/part-draw",
                  mapOf(
                    "shape" to "RECTANGLE",
                    "x" to "100",
                    "y" to "300",
                    "width" to "50",
                    "height" to "50",
                    "fillColor" to "#ffff0000",
                  ),
                ),
              ) +
                variants.mapIndexed { i, variant ->
                  WatchFaceNode("variant$i", "rc/state-variant", variant)
                },
          ),
        ),
      )
    val bytes = runBlocking { captureRemoteWatchFace(root, size) { notes += it } }
    return bytes to notes
  }

  @Test
  fun aDesignsStateVariantMovesItsGroup() {
    val (bytes, notes) = treeFace(mapOf("state" to "inset.bottom", "y" to "-150"))
    assertEquals(emptyList(), notes)
    // The design authors its pose for a 100 px strip, so 100 is the whole pose.
    val image = play(bytes, inset(100f))
    assertTrue(image.isRed(125, 175), "the group rose by its pose")
    assertTrue(play(bytes).isRed(125, 325), "and rests where it was drawn")
  }

  @Test
  fun aDesignsStateVariantMovesItsGroupWhileItsSlotIsExpanded() {
    val (bytes, notes) = treeFace(mapOf("state" to "complication.2.expanded", "y" to "-150"))
    assertEquals(emptyList(), notes)
    assertTrue(play(bytes, expanded(2)).isRed(125, 175), "the group rose by its pose")
    assertTrue(play(bytes).isRed(125, 325), "and rests where it was drawn")
  }

  @Test
  fun aDesignsInsetOutranksItsExpandedSlot() {
    // Slot 2's pose is listed first, but an inset ranks above an expanded slot: with both on, the
    // group takes its inset pose alone.
    val (bytes, notes) =
      treeFace(
        mapOf("state" to "complication.2.expanded", "y" to "-250"),
        mapOf("state" to "inset.bottom", "y" to "-150"),
      )
    assertEquals(emptyList(), notes)
    assertTrue(play(bytes, expanded(2)).isRed(125, 75), "slot 2's pose alone")
    val both = play(bytes, expanded(2) + inset(100f))
    assertTrue(both.isRed(125, 175), "the inset's pose wins")
    assertTrue(!both.isRed(125, 75) && !both.isRed(125, 325), "with no blend of the two")
  }

  @Test
  fun aStateVariantForAnUnknownStateIsNoted() {
    val (bytes, notes) = treeFace(mapOf("state" to "expanded.2", "y" to "-150"))
    assertEquals(listOf("no layout state `expanded.2`"), notes.map { it.message }.distinct())
    assertTrue(play(bytes, inset(100f)).isRed(125, 325), "the group stays at rest")
  }

  @Test
  fun theAdaptiveTemplateClearsTheBottomStrip() {
    val notes = mutableListOf<WatchFaceTreeNote>()
    val design = designTree(remoteCatalogDir.resolve("ui-builder/designs/adaptive-watch-face.json"))
    val bytes = runBlocking { captureRemoteWatchFace(design, size) { notes += it } }
    // The complication's provider data is a preview stand-in, noted as everywhere else.
    assertTrue(notes.none { "state" in it.message || "unknown" in it.message }, "$notes")
    // The step count's card at rest sits at y 318..388; in the inset, nothing draws below y 300
    // inside the ring.
    val strip = 160..290 to 305..395
    assertTrue(play(bytes).litIn(strip.first, strip.second) > 100, "the card draws at rest")
    val inset = play(bytes, inset(150f))
    assertEquals(0, inset.litIn(strip.first, strip.second), "nothing is left in the strip")
    assertTrue(inset.litIn(160..290, 222..292) > 100, "the card rose above it")
  }

  private companion object {
    const val RED = 0xFFFF0000
  }
}
