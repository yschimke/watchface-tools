@file:OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.watchface.remote.generated.AnalogWatchFace
import ee.schimke.watchface.remote.generated.ComponentActivityRings
import ee.schimke.watchface.remote.generated.ComponentArc
import ee.schimke.watchface.remote.generated.ComponentBalanceWheel
import ee.schimke.watchface.remote.generated.ComponentBinaryClock
import ee.schimke.watchface.remote.generated.ComponentCrystalGlare
import ee.schimke.watchface.remote.generated.ComponentCurvedText
import ee.schimke.watchface.remote.generated.ComponentDateWindow
import ee.schimke.watchface.remote.generated.ComponentDayProgressRing
import ee.schimke.watchface.remote.generated.ComponentDaylightDial
import ee.schimke.watchface.remote.generated.ComponentDialVignette
import ee.schimke.watchface.remote.generated.ComponentDiveBezel
import ee.schimke.watchface.remote.generated.ComponentGmtBezel
import ee.schimke.watchface.remote.generated.ComponentGuillocheDial
import ee.schimke.watchface.remote.generated.ComponentHandCap
import ee.schimke.watchface.remote.generated.ComponentHourIndices
import ee.schimke.watchface.remote.generated.ComponentJumpingHour
import ee.schimke.watchface.remote.generated.ComponentLumePlots
import ee.schimke.watchface.remote.generated.ComponentMoonPhase
import ee.schimke.watchface.remote.generated.ComponentNumeralRing
import ee.schimke.watchface.remote.generated.ComponentPointer
import ee.schimke.watchface.remote.generated.ComponentPointerDate
import ee.schimke.watchface.remote.generated.ComponentPolygon
import ee.schimke.watchface.remote.generated.ComponentPowerReserve
import ee.schimke.watchface.remote.generated.ComponentProgressRing
import ee.schimke.watchface.remote.generated.ComponentRailroadTrack
import ee.schimke.watchface.remote.generated.ComponentRepeat
import ee.schimke.watchface.remote.generated.ComponentRetrogradeDay
import ee.schimke.watchface.remote.generated.ComponentScale
import ee.schimke.watchface.remote.generated.ComponentScaleLabels
import ee.schimke.watchface.remote.generated.ComponentSecondsTrail
import ee.schimke.watchface.remote.generated.ComponentSector
import ee.schimke.watchface.remote.generated.ComponentSectorDial
import ee.schimke.watchface.remote.generated.ComponentSegmentTime
import ee.schimke.watchface.remote.generated.ComponentSlotImage
import ee.schimke.watchface.remote.generated.ComponentStopwatchControl
import ee.schimke.watchface.remote.generated.ComponentStyledHands
import ee.schimke.watchface.remote.generated.ComponentStyledSecondsHand
import ee.schimke.watchface.remote.generated.ComponentSubdial
import ee.schimke.watchface.remote.generated.ComponentSunburstDial
import ee.schimke.watchface.remote.generated.ComponentTachymeter
import ee.schimke.watchface.remote.generated.ComponentTickRing
import ee.schimke.watchface.remote.generated.ComponentTimeWords
import ee.schimke.watchface.remote.generated.ComponentTourbillon
import ee.schimke.watchface.remote.generated.ComponentValueText
import ee.schimke.watchface.remote.generated.ComponentWeightedArc
import ee.schimke.watchface.remote.generated.ComponentWordClock
import ee.schimke.watchface.remote.generated.ComponentWorldClock
import ee.schimke.watchface.remote.generated.ComponentWorldTimeRing
import ee.schimke.watchface.remote.generated.DigitalWatchFace
import ee.schimke.watchface.remote.generated.DiveWatchFace
import ee.schimke.watchface.remote.generated.DressWatchFace
import ee.schimke.watchface.remote.generated.LCDWatchFace
import ee.schimke.watchface.remote.generated.RemoteComposeWatchFace
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * The Kotlin compose-ui-builder's `WatchFaceRemoteComposeExporter` writes for its watch face
 * fixtures (copied under `generated/` from the `.rc.kt` goldens under
 * `docs/design/fixtures/ui-builder`) compiles against this library and draws what
 * [RemoteWatchFaceTree] draws for the same design: the source export and the run-time interpreter
 * are one mapping.
 */
val GeneratedSourceTest by testSuite {
  test("the generated analog face matches the interpreter") {
    assertSame(
      "analog",
      runBlocking { captureRemoteWatchFace(size) { AnalogWatchFace() } },
      designTree(catalogDir.resolve("ui-builder/designs/analog-watch-face.json")),
    )
  }

  test("the generated digital face matches the interpreter") {
    assertSame(
      "digital",
      runBlocking { captureRemoteWatchFace(size) { DigitalWatchFace() } },
      designTree(catalogDir.resolve("ui-builder/designs/digital-watch-face.json")),
    )
  }

  test("the generated remote face matches the interpreter") {
    assertSame(
      "remote",
      runBlocking { captureRemoteWatchFace(size) { RemoteComposeWatchFace() } },
      designTree(remoteCatalogDir.resolve("ui-builder/designs/remote-watch-face.json")),
    )
  }

  testSuite("the generated archetype faces match the interpreter") {
    for ((name, face) in
      listOf<Pair<String, @Composable () -> Unit>>(
        "dive-watch-face" to { DiveWatchFace() },
        "dress-watch-face" to { DressWatchFace() },
        "lcd-watch-face" to { LCDWatchFace() },
      )) {
      test("$name $face") {
        assertSame(
          name,
          runBlocking { captureRemoteWatchFace(size) { face() } },
          designTree(remoteCatalogDir.resolve("ui-builder/designs/$name.json")),
        )
      }
    }
  }

  /**
   * One function per `rc/…` component, written by compose-ui-builder from the call the catalog
   * publishes for it (`remoteCompose.call`, from [WatchFaceFeatures]) for a node with no
   * properties: each draws what the interpreter draws for the same node, so the published call and
   * the registry's own draw agree on every parameter and default.
   */
  testSuite("every published call matches the interpreter") {
    val generated =
      mapOf<String, @Composable () -> Unit>(
        "rc/arc" to { ComponentArc() },
        "rc/weighted-arc" to { ComponentWeightedArc() },
        "rc/scale" to { ComponentScale() },
        "rc/scale-labels" to { ComponentScaleLabels() },
        "rc/pointer" to { ComponentPointer() },
        "rc/sector" to { ComponentSector() },
        "rc/value-text" to { ComponentValueText() },
        "rc/slot-image" to { ComponentSlotImage() },
        "rc/polygon" to { ComponentPolygon() },
        "rc/repeat" to { ComponentRepeat() },
        "rc/time-words" to { ComponentTimeWords() },
        "rc/stopwatch-control" to { ComponentStopwatchControl() },
        "rc/progress-ring" to { ComponentProgressRing() },
        "rc/day-progress-ring" to { ComponentDayProgressRing() },
        "rc/seconds-trail" to { ComponentSecondsTrail() },
        "rc/tick-ring" to { ComponentTickRing() },
        "rc/curved-text" to { ComponentCurvedText() },
        "rc/world-clock" to { ComponentWorldClock() },
        "rc/sunburst-dial" to { ComponentSunburstDial() },
        "rc/guilloche-dial" to { ComponentGuillocheDial() },
        "rc/dial-vignette" to { ComponentDialVignette() },
        "rc/sector-dial" to { ComponentSectorDial() },
        "rc/crystal-glare" to { ComponentCrystalGlare() },
        "rc/hour-indices" to { ComponentHourIndices() },
        "rc/numeral-ring" to { ComponentNumeralRing() },
        "rc/railroad-track" to { ComponentRailroadTrack() },
        "rc/lume-plots" to { ComponentLumePlots() },
        "rc/styled-hands" to { ComponentStyledHands() },
        "rc/styled-seconds-hand" to { ComponentStyledSecondsHand() },
        "rc/hand-cap" to { ComponentHandCap() },
        "rc/date-window" to { ComponentDateWindow() },
        "rc/pointer-date" to { ComponentPointerDate() },
        "rc/moon-phase" to { ComponentMoonPhase() },
        "rc/power-reserve" to { ComponentPowerReserve() },
        "rc/retrograde-day" to { ComponentRetrogradeDay() },
        "rc/subdial" to { ComponentSubdial() },
        "rc/tachymeter" to { ComponentTachymeter() },
        "rc/dive-bezel" to { ComponentDiveBezel() },
        "rc/gmt-bezel" to { ComponentGmtBezel() },
        "rc/world-time-ring" to { ComponentWorldTimeRing() },
        "rc/jumping-hour" to { ComponentJumpingHour() },
        "rc/balance-wheel" to { ComponentBalanceWheel() },
        "rc/tourbillon" to { ComponentTourbillon() },
        "rc/segment-time" to { ComponentSegmentTime() },
        "rc/binary-clock" to { ComponentBinaryClock() },
        "rc/word-clock" to { ComponentWordClock() },
        "rc/activity-rings" to { ComponentActivityRings() },
        "rc/daylight-dial" to { ComponentDaylightDial() },
      )

    test("every component is covered") {
      assertEquals(WatchFaceFeatures.components.map { it.id }.toSet(), generated.keys)
    }

    val scene = testFixture {
      designTree(remoteCatalogDir.resolve("ui-builder/designs/remote-watch-face.json"))
    }
    for ((id, call) in generated) {
      test(id) {
        assertSame(
          id,
          captureRemoteWatchFace(size) { call() },
          scene().copy(slots = mapOf("content" to listOf(WatchFaceNode("component", id)))),
          // One call drawn two ways: not a pixel may differ.
          tolerance = 0.0,
        )
      }
    }
  }
}

private val size = 450

private fun play(bytes: ByteArray): ImageBitmap {
  lateinit var image: ImageBitmap
  runSkikoComposeUiTest(Size(size.toFloat(), size.toFloat()), Density(1f)) {
    setContent { FrozenPlayer(bytes) }
    waitForIdle()
    image = onRoot().captureToImage()
  }
  return image
}

/** The share of sampled pixels whose colour differs noticeably between [a] and [b]. */
private fun difference(a: ImageBitmap, b: ImageBitmap): Double {
  val pa = a.toPixelMap()
  val pb = b.toPixelMap()
  var differ = 0
  var total = 0
  for (y in 0 until size step 2) for (x in 0 until size step 2) {
    val ca = pa[x, y]
    val cb = pb[x, y]
    total++
    if (abs(ca.red - cb.red) + abs(ca.green - cb.green) + abs(ca.blue - cb.blue) > 0.15f) differ++
  }
  return differ.toDouble() / total
}

private fun assertSame(
  name: String,
  generated: ByteArray,
  tree: WatchFaceNode,
  tolerance: Double = 0.01,
) {
  val a = play(generated)
  val b = play(runBlocking { captureRemoteWatchFace(tree, size) })
  val d = difference(a, b)
  assertTrue(
    d <= tolerance,
    "$name: generated source and interpreter differ on ${"%.2f".format(d * 100)}%",
  )
}
