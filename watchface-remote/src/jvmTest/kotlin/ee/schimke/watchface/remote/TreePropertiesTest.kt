package ee.schimke.watchface.remote

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals

val TreePropertiesTest by testSuite {
  test("a set property wins over an imported extra") {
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

  test("hour format forces the hour field") {
    assertEquals("HH:mm", WatchFaceTime.withHourFormat("hh:mm", "24"))
    assertEquals("hh:mm", WatchFaceTime.withHourFormat("HH:mm", "12"))
    assertEquals("hh:mm", WatchFaceTime.withHourFormat("hh:mm", "SYNC_TO_DEVICE"))
    assertEquals("HH 'h'", WatchFaceTime.withHourFormat("hh 'h'", "24"))
  }

  test("alpha fades a colour") {
    assertEquals(0x80FF0000, fade(0xFFFF0000, 128f / 255f))
    assertEquals(0xFFFF0000, fade(0xFFFF0000, 1f))
  }
}

private val context = TreeContext(Configurations.from(WatchFaceNode("s", "wff/scene")), onNote = {})
