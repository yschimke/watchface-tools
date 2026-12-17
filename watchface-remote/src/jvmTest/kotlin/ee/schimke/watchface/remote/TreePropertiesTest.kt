package ee.schimke.watchface.remote

import kotlin.test.Test
import kotlin.test.assertEquals

class TreePropertiesTest {
  private val context =
    TreeContext(Configurations.from(WatchFaceNode("s", "wff/scene")), onNote = {})

  @Test
  fun aSetPropertyWinsOverAnImportedExtra() {
    val node =
      WatchFaceNode(
        "p",
        "wff/part-draw",
        mapOf("x" to "40", "wffExtras" to """{"x":"[EXPR]","y":"7"}"""),
      )
    val props = context.props(node)
    assertEquals("40", props["x"])
    assertEquals("7", props["y"])
  }

  @Test
  fun hourFormatForcesTheHourField() {
    assertEquals("HH:mm", WatchFaceTime.withHourFormat("hh:mm", "24"))
    assertEquals("hh:mm", WatchFaceTime.withHourFormat("HH:mm", "12"))
    assertEquals("hh:mm", WatchFaceTime.withHourFormat("hh:mm", "SYNC_TO_DEVICE"))
    assertEquals("HH 'h'", WatchFaceTime.withHourFormat("hh 'h'", "24"))
  }

  @Test
  fun alphaFadesAColour() {
    assertEquals(0x80FF0000, fade(0xFFFF0000, 128f / 255f))
    assertEquals(0xFFFF0000, fade(0xFFFF0000, 1f))
  }
}
