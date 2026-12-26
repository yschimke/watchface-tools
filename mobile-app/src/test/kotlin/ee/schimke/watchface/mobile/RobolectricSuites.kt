package ee.schimke.watchface.mobile

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite

// Registered here rather than beside their contents: Robolectric loads a suite's contents again in
// its
// sandbox, and a `testSuite` property in the same file would be registered a second time.

val FaceWidgetTest by testSuite {
  robolectricTestSuite<FaceWidgetTestContent>(
    "API 36",
    testConfig = TestConfig.robolectric { sdk = 36 },
  )
}
