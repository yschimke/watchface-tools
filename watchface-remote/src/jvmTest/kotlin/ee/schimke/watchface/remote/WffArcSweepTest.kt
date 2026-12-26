package ee.schimke.watchface.remote

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals

val WffArcSweepTest by testSuite {
  test("an arc across twelve sweeps forward") {
    assertEquals(120f, wffArcSweep(300f, 60f))
  }

  test("counter clockwise sweeps are negative") {
    assertEquals(-270f, wffArcSweep(0f, 90f, clockwise = false))
    assertEquals(-120f, wffArcSweep(60f, 300f, clockwise = false))
  }

  test("a whole turn is a whole turn") {
    assertEquals(360f, wffArcSweep(0f, 360f))
    assertEquals(-360f, wffArcSweep(0f, 360f, clockwise = false))
  }
}
