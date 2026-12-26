package ee.schimke.watchface.push

import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.watchface.push.push.WffSupport
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

val PushConstantsTest by testSuite {
  test("package prefix follows the watch face push naming rule") {
    assertEquals("ee.schimke.watchface.push.watchfacepush.", PushConstants.PACKAGE_PREFIX)
    assertTrue(PushConstants.isValidFacePackage("ee.schimke.watchface.push.watchfacepush.aurora_2"))
    assertFalse(PushConstants.isValidFacePackage("ee.schimke.watchface.push.watchfacepush."))
    assertFalse(PushConstants.isValidFacePackage("ee.schimke.watchface.push.watchfacepush.a.b"))
    assertFalse(PushConstants.isValidFacePackage("com.other.watchfacepush.aurora"))
  }

  test("wff version follows documented api levels") {
    assertEquals(0, WffSupport.maxVersionForSdk(32))
    assertEquals(1, WffSupport.maxVersionForSdk(33))
    assertEquals(3, WffSupport.maxVersionForSdk(35))
    assertEquals(4, WffSupport.maxVersionForSdk(36))
  }
}
