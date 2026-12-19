package ee.schimke.watchface.remote

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import ee.schimke.composeai.rcplayer.compose.LocalRcTimeSource
import ee.schimke.composeai.rcplayer.compose.RcComposePlayer
import ee.schimke.composeai.rcplayer.runtime.RcNamedValue
import ee.schimke.composeai.rcplayer.runtime.RcTimeSnapshot
import ee.schimke.composeai.rcplayer.runtime.RcTimeSource

/**
 * The time every test face is played at: 10:08:32, the hands' customary pose, on a fixed day. A
 * frozen clock keeps two captures of a face with a sweeping second hand comparable, and the renders
 * stable from run to run.
 */
private val frozenClock =
  object : RcTimeSource {
    private val epochMillis = 1_766_052_512_000L // 2025-12-18T10:08:32Z

    override fun currentTimeMillis(): Long = epochMillis

    override fun snapshot(epochMillis: Long): RcTimeSnapshot =
      RcTimeSnapshot(
        epochMillis = epochMillis,
        year = 2025,
        month = 12,
        dayOfMonth = 18,
        dayOfYear = 352,
        hour = 10,
        minute = 8,
        second = 32,
        isoDayOfWeek = 4,
        offsetSeconds = 0,
      )
  }

/** [RcComposePlayer] at the [frozenClock]. */
@Composable
internal fun FrozenPlayer(bytes: ByteArray) {
  CompositionLocalProvider(LocalRcTimeSource provides frozenClock) {
    RcComposePlayer(bytes, Modifier.fillMaxSize())
  }
}

/** [RcComposePlayer] at the [frozenClock], with the host's [namedValues] (`USER:<name>`). */
@Composable
internal fun FrozenPlayer(bytes: ByteArray, namedValues: SnapshotStateMap<String, RcNamedValue>) {
  CompositionLocalProvider(LocalRcTimeSource provides frozenClock) {
    RcComposePlayer(bytes, Modifier.fillMaxSize(), namedValues = namedValues)
  }
}

/** A clock stopped at noon UTC on [year]-[month]-[day]. */
internal fun clockAt(year: Int, month: Int, day: Int): RcTimeSource {
  val date = java.time.LocalDate.of(year, month, day)
  val epochMillis = date.atTime(12, 0).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
  return object : RcTimeSource {
    override fun currentTimeMillis(): Long = epochMillis

    override fun snapshot(epochMillis: Long): RcTimeSnapshot =
      RcTimeSnapshot(
        epochMillis = epochMillis,
        year = year,
        month = month,
        dayOfMonth = day,
        dayOfYear = date.dayOfYear,
        hour = 12,
        minute = 0,
        second = 0,
        isoDayOfWeek = date.dayOfWeek.value,
        offsetSeconds = 0,
      )
  }
}

/** [RcComposePlayer] at [clock]. */
@Composable
internal fun PlayerAt(clock: RcTimeSource, bytes: ByteArray) {
  CompositionLocalProvider(LocalRcTimeSource provides clock) {
    RcComposePlayer(bytes, Modifier.fillMaxSize())
  }
}
