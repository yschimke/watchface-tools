package ee.schimke.watchface.push

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite

// Registered here rather than beside their contents: Robolectric loads a suite's contents again in
// its
// sandbox, and a `testSuite` property in the same file would be registered a second time.

val OpensAtTitleTest by testSuite {
  robolectricTestSuite<OpensAtTitleTestContent>(
    "API 36",
    testConfig =
      TestConfig.robolectric {
        sdk = 36
        qualifiers = "w227dp-h227dp-round-xhdpi"
      },
  )
}

val PlayGraphicsTest by testSuite {
  robolectricTestSuite<PlayIconContent>("icon", testConfig = TestConfig.robolectric { sdk = 36 })
  robolectricTestSuite<FeatureGraphicContent>(
    "feature graphic",
    testConfig =
      TestConfig.robolectric {
        sdk = 36
        qualifiers = "w1024dp-h500dp-mdpi"
      },
  )
}

val ScreenshotTest by testSuite {
  robolectricTestSuite<LinkScreenshotContent>(
    "w227dp-h340dp",
    testConfig =
      TestConfig.robolectric {
        sdk = 36
        qualifiers = "w227dp-h340dp-round-xhdpi"
      },
  )
  robolectricTestSuite<ServerScreenshotContent>(
    "w227dp-h400dp",
    testConfig =
      TestConfig.robolectric {
        sdk = 36
        qualifiers = "w227dp-h400dp-round-xhdpi"
      },
  )
  robolectricTestSuite<TallScreenshotContent>(
    "w227dp-h560dp",
    testConfig =
      TestConfig.robolectric {
        sdk = 36
        qualifiers = "w227dp-h560dp-round-xhdpi"
      },
  )
  robolectricTestSuite<FirstViewportScreenshotContent>(
    "w227dp-h227dp",
    testConfig =
      TestConfig.robolectric {
        sdk = 36
        qualifiers = "w227dp-h227dp-round-xhdpi"
      },
  )
}

val ScreenGalleryTest by testSuite {
  for ((size, display) in listOf("small" to "w192dp-h192dp", "large" to "w227dp-h227dp")) {
    robolectricTestSuite<ScreenGalleryContent>(
      size,
      arguments = arrayOf(size),
      testConfig =
        TestConfig.robolectric {
          sdk = 36
          qualifiers = "$display-round-xhdpi"
        },
    )
  }
}
