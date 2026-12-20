package ee.schimke.watchface.remote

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
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * A design's editing states played by rc-player, the editor's values set before the first frame so
 * each frame shows a settled pose: the session's pose, a setting's pose, and the focused slot's
 * highlight (§5.3).
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class EditingRenderTest {
  private val size = 450

  private fun play(root: WatchFaceNode, values: Map<String, Float> = emptyMap()): ImageBitmap {
    val bytes = runBlocking { captureRemoteWatchFace(root, size) {} }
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

  private fun ImageBitmap.at(x: Int, y: Int): Color = toPixelMap()[x, y]

  private fun Color.isNear(argb: Long): Boolean {
    val other = Color(argb)
    return abs(red - other.red) < 0.05f &&
      abs(green - other.green) < 0.05f &&
      abs(blue - other.blue) < 0.05f
  }

  private fun square(id: String, x: Int, y: Int, color: String) =
    WatchFaceNode(
      id,
      "wff/part-draw",
      mapOf(
        "shape" to "RECTANGLE",
        "x" to "$x",
        "y" to "$y",
        "width" to "50",
        "height" to "50",
        "fillColor" to color,
      ),
    )

  private fun pose(state: String, vararg values: Pair<String, String>) =
    WatchFaceNode("pose-$state", "rc/state-variant", mapOf("state" to state) + values)

  /** A 450 px group holding a red square at (100, 100), posed as [poses] say. */
  private fun group(vararg poses: WatchFaceNode) =
    WatchFaceNode(
      "group",
      "wff/group",
      mapOf("x" to "0", "y" to "0", "width" to "450", "height" to "450"),
      mapOf("content" to listOf(square("red", 100, 100, "#ffff0000")) + poses),
    )

  /** Slot [slotId] at ([x], 300), 50 x 50, drawing a green square, with [variants]. */
  private fun slot(slotId: Int, x: Int, vararg variants: WatchFaceNode) =
    WatchFaceNode(
      "slot-$slotId",
      "wff/complication-slot",
      mapOf("slotId" to "$slotId", "x" to "$x", "y" to "300", "width" to "50", "height" to "50"),
      mapOf(
        "variants" to
          listOf(
            WatchFaceNode(
              "layout-$slotId",
              "wff/complication",
              emptyMap(),
              mapOf("content" to listOf(square("green-$slotId", 0, 0, "#ff00ff00"))),
            ),
          ) + variants,
      ),
    )

  private fun scene(vararg content: WatchFaceNode) =
    WatchFaceNode(
      "scene",
      "wff/scene",
      mapOf("width" to "450", "height" to "450", "clipShape" to "NONE"),
      mapOf("content" to content.toList()),
    )

  private val editing = mapOf(WatchFaceStates.EDITING to 1f)

  @Test
  fun anEditingPoseHoldsForTheWholeSession() {
    val face = scene(group(pose("editing", "alpha" to "0")))
    assertTrue(play(face).at(125, 125).isNear(RED), "at rest")
    assertTrue(play(face, editing).at(125, 125).isNear(BLACK), "faded while the editor is open")
  }

  @Test
  fun aSettingsPoseIsOnOnlyForItsSetting() {
    val face = scene(group(pose("editing.setting.1", "alpha" to "0")))
    val setting = WatchFaceStates.EDITING_SETTING
    assertTrue(play(face, editing + (setting to 0f)).at(125, 125).isNear(RED), "another setting")
    assertTrue(play(face, editing + (setting to 1f)).at(125, 125).isNear(BLACK), "its setting")
    assertTrue(play(face, mapOf(setting to 1f)).at(125, 125).isNear(RED), "no session open")
  }

  /** A 450 px group [id] holding a red square at ([x], 100), posed as [poses] say. */
  private fun groupAt(id: String, x: Int, vararg poses: WatchFaceNode) =
    WatchFaceNode(
      id,
      "wff/group",
      mapOf("x" to "0", "y" to "0", "width" to "450", "height" to "450"),
      mapOf(
        "content" to
          listOf(square("$id-red", x, 100, "#ffff0000")) +
            poses.map { it.copy(id = "$id-${it.id}") },
      ),
    )

  @Test
  fun aSettingsPoseWorksBesideASessionPose() {
    // Both: hidden for the session, shown again for setting 1. Setting only: hidden for setting 1.
    // Session only: hidden for the whole session.
    val face =
      scene(
        groupAt(
          "both",
          50,
          pose("editing", "alpha" to "0"),
          pose("editing.setting.1", "alpha" to "255"),
        ),
        groupAt("setting", 200, pose("editing.setting.1", "alpha" to "0")),
        groupAt("session", 350, pose("editing", "alpha" to "0")),
      )
    val setting = WatchFaceStates.EDITING_SETTING
    val zero = play(face, editing + (setting to 0f))
    assertTrue(zero.at(75, 125).isNear(BLACK), "both: the session pose")
    assertTrue(zero.at(225, 125).isNear(RED), "setting only: not its setting")
    assertTrue(zero.at(375, 125).isNear(BLACK), "session only")
    val one = play(face, editing + (setting to 1f))
    assertTrue(one.at(75, 125).isNear(RED), "both: its setting's pose wins")
    assertTrue(one.at(225, 125).isNear(BLACK), "setting only: its setting")
    assertTrue(one.at(375, 125).isNear(BLACK), "session only: still the session's pose")
  }

  @Test
  fun theOrderOfANodesVariantsDoesNotMatter() {
    // The inset's variant first: the session and setting poses still work, and the inset still
    // moves the node when the editor is closed.
    val face =
      scene(
        groupAt(
          "mixed",
          100,
          pose("inset.bottom", "y" to "-100"),
          pose("editing", "alpha" to "0"),
          pose("editing.setting.1", "alpha" to "255"),
        ),
      )
    val setting = WatchFaceStates.EDITING_SETTING
    assertTrue(play(face, editing + (setting to 0f)).at(125, 125).isNear(BLACK), "the session pose")
    assertTrue(play(face, editing + (setting to 1f)).at(125, 125).isNear(RED), "setting 1's pose")
    val inset = play(face, mapOf(WatchFaceStates.INSET_BOTTOM to 150f))
    assertTrue(inset.at(125, 25).isNear(RED), "risen for the inset with the editor closed")
  }

  @Test
  fun theFocusedSlotIsRingedAndOthersAreNot() {
    val face = scene(group(pose("editing", "alpha" to "128")), slot(2, 100), slot(3, 300))
    // Slot 2's centre is (125, 325): its 4 px ring is centred 25 x 1.08 + 6 - 2 out, at (156, 325).
    val focused = play(face, editing + (WatchFaceStates.EDITING_SLOT to 2f))
    assertTrue(focused.at(156, 325).isNear(WHITE), "slot 2's ring")
    assertTrue(focused.at(356, 325).isNear(BLACK), "no ring round slot 3")
    assertTrue(focused.at(125, 325).isNear(GREEN), "slot 2 still draws")
    val moved = play(face, editing + (WatchFaceStates.EDITING_SLOT to 3f))
    assertTrue(moved.at(156, 325).isNear(BLACK), "the focus moved on")
    assertTrue(moved.at(356, 325).isNear(WHITE), "slot 3's ring")
    assertTrue(play(face).at(156, 325).isNear(BLACK), "no ring with no session open")
  }

  @Test
  fun aFaceThatTakesNoPartInEditingDrawsNoRing() {
    val face = scene(slot(2, 100))
    val focused = play(face, editing + (WatchFaceStates.EDITING_SLOT to 2f))
    assertTrue(focused.at(156, 325).isNear(BLACK), "$focused")
  }

  @Test
  fun anEditHighlightRestylesTheRing() {
    val ring =
      WatchFaceNode(
        "ring",
        "rc/edit-highlight",
        mapOf("color" to "#ff0000ff", "padding" to "16"),
      )
    val face = scene(group(pose("editing", "alpha" to "128")), slot(2, 100, ring))
    val focused = play(face, editing + (WatchFaceStates.EDITING_SLOT to 2f))
    // 25 x 1.08 + 16 - 2: the ring runs through (166, 325) in blue, and not at the default radius.
    assertTrue(focused.at(166, 325).isNear(BLUE), "the slot's own ring")
    assertTrue(focused.at(156, 325).isNear(BLACK), "not the default one")
  }

  @Test
  fun editingOutranksTheInset() {
    // The square rises 100 px for the inset; while the editor is open, the inset waits.
    val face = scene(group(pose("inset.bottom", "y" to "-100"), pose("editing", "alpha" to "255")))
    val inset = mapOf(WatchFaceStates.INSET_BOTTOM to 150f)
    assertTrue(play(face, inset).at(125, 25).isNear(RED), "risen for the inset")
    val both = play(face, inset + editing)
    assertTrue(both.at(125, 125).isNear(RED), "at rest while editing")
    assertTrue(both.at(125, 25).isNear(BLACK), both.toString())
  }

  private companion object {
    const val RED = 0xFFFF0000
    const val GREEN = 0xFF00FF00
    const val BLUE = 0xFF0000FF
    const val WHITE = 0xFFFFFFFF
    const val BLACK = 0xFF000000
  }
}
