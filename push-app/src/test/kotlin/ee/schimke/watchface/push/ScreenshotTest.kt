package ee.schimke.watchface.push

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.MaterialTheme
import de.infix.testBalloon.framework.core.JUnit4RulesContext
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import ee.schimke.watchface.push.data.FakePushServer
import ee.schimke.watchface.push.data.PreviewArt
import ee.schimke.watchface.push.link.LinkState
import ee.schimke.watchface.push.push.InstalledFace
import ee.schimke.watchface.push.push.PushState
import ee.schimke.watchface.push.ui.DesignDetailScreen
import ee.schimke.watchface.push.ui.DesignListScreen
import ee.schimke.watchface.push.ui.LinkScreen
import ee.schimke.watchface.push.ui.LocalPreviewPainter
import ee.schimke.watchface.push.ui.ServerScreen
import java.io.File

/**
 * Renders the Wear screens on a round 227dp display. Always asserts the screens compose; writes
 * PNGs to `-PscreenshotDir=<dir>` when given (used for the PR screenshots), and the square Play
 * Store shots to `-PplayGraphicsDir=<dir>` (see [PlayGraphicsTest]).
 */
/** The Compose rule, sample data and screenshot writer each of these tests starts with. */
internal class Screens : JUnit4RulesContext() {
  val rule = rule(createComposeRule())

  val server = FakePushServer(FAKE_HOST, previewPng = PreviewArt::render)

  val designs = server.designs

  val aurora = designs[0]

  val singleSlotFull =
    PushState(listOf(InstalledFace("slot1", designs[1].packageName, 1)), remainingSlots = 0)

  val publicDesigns = server.publicDesigns

  fun shot(
    name: String,
    dir: String = System.getProperty("screenshotDir").orEmpty(),
    content: @Composable () -> Unit,
  ) {
    rule.setContent {
      val painters = remember {
        designs.associate {
          val bytes = PreviewArt.render(it.title)
          it.id to
            BitmapPainter(BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap())
        }
      }
      CompositionLocalProvider(LocalPreviewPainter provides { painters.getValue(it.id) }) {
        MaterialTheme { AppScaffold { content() } }
      }
    }
    repeat(5) {
      rule.waitForIdle()
      Thread.sleep(100)
    }
    if (dir.isNotEmpty()) {
      File(dir).mkdirs()
      File(dir, "$name.png").outputStream().use {
        rule
          .onRoot()
          .captureToImage()
          .asAndroidBitmap()
          .compress(
            android.graphics.Bitmap.CompressFormat.PNG,
            100,
            it,
          )
      }
    }
  }

  @Composable
  fun PublicList() =
    DesignListScreen(
      state = ee.schimke.watchface.push.DesignsState.Ready(publicDesigns, singleSlotFull),
      accountName = null,
      server = "https://ui.coo.ee",
      deviceWff = 4,
      pushSupported = true,
      onOpen = {},
      onRefresh = {},
      onUnlink = {},
      linked = false,
    )

  // Play Store Wear screenshots must be square (1:1, at least 384px). These use the class's
  // 227dp round display (454px at xhdpi), so each shows the screen's first viewport. Play orders
  // the listing's screenshots by file name.
  fun playShot(name: String, content: @Composable () -> Unit) =
    shot(name, dir = PlayGraphics.dir("wear-screenshots"), content = content)
}

internal class LinkScreenshotContent :
  RobolectricTestSuiteContent({
    testFixture { Screens() } asContextForEach
      {
        test("link") {
          shot("link") {
            LinkScreen(
              LinkState.Waiting("AB7K-92QX", "https://ui.coo.ee/link?code=AB7K-92QX"),
              server = "https://ui.coo.ee",
              onRetry = {},
              onChangeServer = {},
            )
          }
        }
      }
  })

internal class ServerScreenshotContent :
  RobolectricTestSuiteContent({
    testFixture { Screens() } asContextForEach
      {
        test("server") {
          shot("server") {
            ServerScreen(
              current = "https://faces.example.org",
              presets = listOf("https://ui.coo.ee", "https://preview.coo.ee"),
              onSelect = { true },
              onDone = {},
            )
          }
        }
      }
  })

internal class TallScreenshotContent :
  RobolectricTestSuiteContent({
    testFixture { Screens() } asContextForEach
      {
        test("list") {
          shot("list") {
            DesignListScreen(
              state = ee.schimke.watchface.push.DesignsState.Ready(designs, singleSlotFull),
              accountName = "demo@example.com",
              server = "https://ui.coo.ee",
              deviceWff = 4,
              pushSupported = true,
              onOpen = {},
              onRefresh = {},
              onUnlink = {},
            )
          }
        }

        test("public list") {
          shot("public-list") { PublicList() }
        }

        test("detail replaces single slot") {
          shot("detail-replace") {
            DesignDetailScreen(
              design = aurora,
              push = singleSlotFull,
              deviceWff = 4,
              pushSupported = true,
              install = InstallUi.Idle,
              onInstall = {},
              onRequestActivation = {},
              onDismissResult = {},
            )
          }
        }

        test("detail needs newer wff") {
          shot("detail-wff") {
            DesignDetailScreen(
              design = designs[2],
              push = singleSlotFull,
              deviceWff = 4,
              pushSupported = true,
              install = InstallUi.Idle,
              onInstall = {},
              onRequestActivation = {},
              onDismissResult = {},
            )
          }
        }
      }
  })

internal class FirstViewportScreenshotContent :
  RobolectricTestSuiteContent({
    testFixture { Screens() } asContextForEach
      {
        /** What an unlinked watch opens on: the first viewport of the round display. */
        test("public first screen") {
          shot("public-first-screen") { PublicList() }
        }

        test("play list") {
          playShot("1-list") {
            DesignListScreen(
              state = ee.schimke.watchface.push.DesignsState.Ready(designs, singleSlotFull),
              accountName = "demo@example.com",
              server = "https://ui.coo.ee",
              deviceWff = 4,
              pushSupported = true,
              onOpen = {},
              onRefresh = {},
              onUnlink = {},
            )
          }
        }

        test("play detail") {
          playShot("2-detail") {
            DesignDetailScreen(
              design = aurora,
              push = PushState(emptyList(), remainingSlots = 1),
              deviceWff = 4,
              pushSupported = true,
              install = InstallUi.Idle,
              onInstall = {},
              onRequestActivation = {},
              onDismissResult = {},
            )
          }
        }

        test("play link") {
          playShot("3-link") {
            LinkScreen(
              LinkState.Waiting("AB7K-92QX", "https://ui.coo.ee/link?code=AB7K-92QX"),
              server = "https://ui.coo.ee",
              onRetry = {},
              onChangeServer = {},
            )
          }
        }
      }
  })

// Tall viewport so the whole scrolling column is visible in one image.
private const val TALL = "w227dp-h560dp-round-xhdpi"
