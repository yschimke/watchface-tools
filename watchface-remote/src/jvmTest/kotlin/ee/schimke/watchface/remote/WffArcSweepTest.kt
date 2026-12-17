package ee.schimke.watchface.remote

import kotlin.test.Test
import kotlin.test.assertEquals

class WffArcSweepTest {
  @Test fun anArcAcrossTwelveSweepsForward() = assertEquals(120f, wffArcSweep(300f, 60f))

  @Test
  fun counterClockwiseSweepsAreNegative() {
    assertEquals(-270f, wffArcSweep(0f, 90f, clockwise = false))
    assertEquals(-120f, wffArcSweep(60f, 300f, clockwise = false))
  }

  @Test
  fun aWholeTurnIsAWholeTurn() {
    assertEquals(360f, wffArcSweep(0f, 360f))
    assertEquals(-360f, wffArcSweep(0f, 360f, clockwise = false))
  }
}
