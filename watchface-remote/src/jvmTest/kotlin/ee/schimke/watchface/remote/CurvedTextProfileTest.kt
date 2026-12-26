package ee.schimke.watchface.remote

import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.composeai.rcplayer.protocol.RcDocumentCodec
import ee.schimke.composeai.rcplayer.protocol.RcDrawTextAnchored
import ee.schimke.composeai.rcplayer.protocol.RcDrawTextOnCircle
import ee.schimke.composeai.rcplayer.protocol.RcOperation
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * Curved text is one `DrawTextOnCircle` under [WatchFaceProfiles.STANDARD], and a glyph at a time
 * under [WatchFaceProfiles.PORTABLE], which holds exactly what a released AndroidX player reads.
 */
val CurvedTextProfileTest by testSuite {
  test("standard writes the legend as one text on circle") {
    val ops = capture(WatchFaceProfiles.STANDARD) { RemoteCurvedText("TACHYMETER") }
    assertEquals(1, ops.count { it is RcDrawTextOnCircle })
    assertEquals(0, ops.count { it is RcDrawTextAnchored })
  }

  test("portable falls back to a glyph at a time") {
    val ops = capture(WatchFaceProfiles.PORTABLE) { RemoteCurvedText("TACHYMETER") }
    assertEquals(0, ops.count { it is RcDrawTextOnCircle })
    assertEquals("TACHYMETER".length, ops.count { it is RcDrawTextAnchored })
  }

  test("the tachymeter follows the profile too") {
    val standard = capture(WatchFaceProfiles.STANDARD) { RemoteTachymeterScale() }
    val portable = capture(WatchFaceProfiles.PORTABLE) { RemoteTachymeterScale() }
    assertEquals(1, standard.count { it is RcDrawTextOnCircle })
    assertTrue(portable.none { it is RcDrawTextOnCircle })
  }
}

private fun capture(
  profile: ee.schimke.composeai.rccreation.common.Profile,
  content: @androidx.compose.runtime.Composable () -> Unit,
): List<RcOperation> =
  RcDocumentCodec.decode(
      runBlocking { captureRemoteWatchFace(profile = profile) { RemoteWatchFace { content() } } },
    )
    .operations
