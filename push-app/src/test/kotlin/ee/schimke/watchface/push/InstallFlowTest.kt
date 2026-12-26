package ee.schimke.watchface.push

import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.watchface.push.data.DeviceInfo
import ee.schimke.watchface.push.data.InstallEvent
import ee.schimke.watchface.push.push.Activation
import ee.schimke.watchface.push.push.BlockReason
import ee.schimke.watchface.push.push.InstallFlow
import ee.schimke.watchface.push.push.InstallPlan
import ee.schimke.watchface.push.push.InstallPlanner
import ee.schimke.watchface.push.push.InstallResult
import ee.schimke.watchface.push.push.PushFailure
import ee.schimke.watchface.push.push.PushFailureKind
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

val InstallFlowTest by testSuite {
  testFixture {
    object {
      val pair = fakeServerApi()

      val server = pair.first

      val api = pair.second

      val aurora = server.designs.first { it.id == "aurora" }

      val pulse = server.designs.first { it.id == "pulse" }

      val future = server.designs.first { it.id == "future" }

      val cache =
        File.createTempFile("cache", "").let { f ->
          f.delete()
          f.mkdirs()
          f.also { it.deleteOnExit() }
        }

      fun flow(pusher: FakePusher) = InstallFlow(api, pusher, cache, device)
    }
  } asContextForEach
    {
      test("installs into free slot and reports telemetry") {
        val pusher = FakePusher(slotLimit = 2)
        val result = flow(pusher).install(server.deviceToken, aurora)

        val success = assertIs<InstallResult.Success>(result)
        assertEquals(InstallPlan.AddToFreeSlot, success.plan)
        assertEquals(aurora.packageName, success.face.packageName)
        assertEquals(1, pusher.pushedBytes.size)
        assertEquals(
          InstallEvent(
            aurora.id,
            aurora.version,
            "installed",
            wearOsApi = 36,
            packageName = aurora.packageName,
            activation = "not_requested",
            deviceModel = "Pixel Watch 3",
            wearOsVersion = "6",
            watchFacePushApiVersion = "1.0.0",
            appVersion = "0.7.0",
          ),
          server.installs.single(),
        )
        assertTrue(cache.listFiles().orEmpty().isEmpty(), "temp APK must be deleted")
      }

      test("single slot needs confirmation then replaces") {
        val pusher = FakePusher(slotLimit = 1)
        flow(pusher).install(server.deviceToken, aurora)

        val unconfirmed = flow(pusher).install(server.deviceToken, pulse)
        assertIs<InstallResult.NeedsReplaceConfirmation>(unconfirmed)
        assertEquals(listOf(aurora.packageName), pusher.slots.map { it.packageName })

        val confirmed = flow(pusher).install(server.deviceToken, pulse, confirmReplace = true)
        val success = assertIs<InstallResult.Success>(confirmed)
        assertIs<InstallPlan.ReplaceOther>(success.plan)
        assertEquals(listOf(pulse.packageName), pusher.slots.map { it.packageName })
        assertEquals(1, pusher.slots.size)
      }

      test("reinstalling same package updates without confirmation") {
        val pusher = FakePusher(slotLimit = 1)
        flow(pusher).install(server.deviceToken, aurora)
        val result = flow(pusher).install(server.deviceToken, aurora)
        assertIs<InstallPlan.UpdateInstalled>(assertIs<InstallResult.Success>(result).plan)
      }

      test("refuses design needing newer wff") {
        val pusher = FakePusher(wffVersion = 4)
        val result = flow(pusher).install(server.deviceToken, future)
        assertEquals(InstallResult.Blocked(BlockReason.WFF_TOO_NEW), result)
        assertTrue(pusher.pushedBytes.isEmpty())
        assertTrue(server.installs.isEmpty())
      }

      test("refuses when push is unsupported") {
        val result = flow(FakePusher(isSupported = false)).install(server.deviceToken, aurora)
        assertEquals(InstallResult.Blocked(BlockReason.PUSH_UNSUPPORTED), result)
      }

      test("refuses package outside marketplace prefix") {
        val bad = aurora.copy(packageName = "com.evil.watchfacepush.aurora")
        val result = flow(FakePusher()).install(server.deviceToken, bad)
        assertEquals(InstallResult.Blocked(BlockReason.BAD_PACKAGE_NAME), result)
      }

      test("checksum mismatch never reaches the push api") {
        server.tamperApk = true
        val pusher = FakePusher()
        val result = flow(pusher).install(server.deviceToken, aurora)
        assertEquals(InstallResult.ChecksumMismatch, result)
        assertTrue(pusher.pushedBytes.isEmpty())
        assertTrue(cache.listFiles().orEmpty().isEmpty())
      }

      test("bad token is reported as unauthorized download") {
        val result = flow(FakePusher()).install("wrong-token", aurora)
        assertEquals(InstallResult.DownloadFailed(true, "HTTP 401"), result)
      }

      test("public design installs without a token and reports nothing") {
        val pusher = FakePusher()
        val result = flow(pusher).install(null, aurora)
        assertIs<InstallResult.Success>(result)
        assertEquals(listOf(aurora.packageName), pusher.slots.map { it.packageName })
        assertTrue(server.installs.isEmpty(), "anonymous installs send no telemetry")
      }

      test("private design needs a linked watch") {
        val pusher = FakePusher()
        val result = flow(pusher).install(null, pulse)
        assertEquals(InstallResult.DownloadFailed(true, "HTTP 401", anonymous = true), result)
        assertTrue(pusher.pushedBytes.isEmpty())
      }

      test("push rejection is mapped and reported") {
        val pusher = FakePusher()
        pusher.nextFailure = PushFailure(PushFailureKind.INVALID_VALIDATION_TOKEN)
        val result = flow(pusher).install(server.deviceToken, aurora)
        assertEquals(
          InstallResult.PushRejected(
            PushFailureKind.INVALID_VALIDATION_TOKEN,
            "INVALID_VALIDATION_TOKEN",
          ),
          result,
        )
        val event = server.installs.single()
        assertEquals("failed", event.result)
        assertEquals("INVALID_VALIDATION_TOKEN", event.errorKind)
        assertEquals(aurora.packageName, event.packageName)
        assertNull(event.activation, "no face was installed to activate")
        assertEquals("Pixel Watch 3", event.deviceModel)
      }

      test("activates when permission granted otherwise leaves to user") {
        val granted = FakePusher(permissionGranted = true)
        val withPermission = flow(granted).install(server.deviceToken, aurora, activate = true)
        assertEquals(Activation.Active, assertIs<InstallResult.Success>(withPermission).activation)
        assertEquals("slot1", granted.activeSlot)

        val denied = FakePusher(permissionGranted = false)
        val without = flow(denied).install(server.deviceToken, aurora, activate = true)
        assertEquals(Activation.NotRequested, assertIs<InstallResult.Success>(without).activation)

        assertEquals(
          listOf("activated" to null, "manual" to "PERMISSION_MISSING"),
          server.installs.map { it.activation to it.activationError },
        )
      }

      test("activating after the install sends a second event") {
        val pusher = FakePusher(permissionGranted = false)
        val installed = flow(pusher).install(server.deviceToken, aurora, activate = false)
        val face = assertIs<InstallResult.Success>(installed).face
        pusher.permissionGranted = true

        val activation = flow(pusher).activate(server.deviceToken, aurora.id, face)
        assertEquals(Activation.Active, activation)
        assertEquals(face.slotId, pusher.activeSlot)
        assertEquals(
          listOf("installed" to "not_requested", "activation" to "activated"),
          server.installs.map { it.result to it.activation },
        )
        val second = server.installs.last()
        assertEquals(face.packageName, second.packageName)
        assertEquals(face.versionCode, second.version)
        assertEquals("0.7.0", second.appVersion)

        pusher.activationFailure = PushFailure(PushFailureKind.INVALID_SLOT)
        assertEquals(
          Activation.Manual(PushFailureKind.INVALID_SLOT),
          flow(pusher).activate(server.deviceToken, aurora.id, face),
        )
        assertEquals(
          "failed" to "INVALID_SLOT",
          server.installs.last().let { it.activation to it.activationError },
        )
      }

      test("a report that throws never fails the install") {
        val throwing =
          object : ee.schimke.watchface.push.data.PushApi by api {
            override suspend fun reportInstall(deviceToken: String?, event: InstallEvent) =
              throw IllegalStateException("server down")
          }
        val result =
          InstallFlow(throwing, FakePusher(), cache, device).install(server.deviceToken, aurora)
        assertIs<InstallResult.Success>(result)
      }

      test("unknown api levels have no wear os version") {
        assertEquals("5.1", DeviceInfo(35).wearOsVersion)
        assertNull(DeviceInfo(99).wearOsVersion)
      }

      test("activation refused falls back to manual") {
        // Install works, but setWatchFaceAsActive is refused (already used once, or another maker's
        // face became active in the meantime).
        val pusher = FakePusher()
        pusher.activationFailure = PushFailure(PushFailureKind.MAX_ACTIVATION_ATTEMPTS)
        val result = flow(pusher).install(server.deviceToken, aurora, activate = true)
        assertEquals(
          Activation.Manual(PushFailureKind.MAX_ACTIVATION_ATTEMPTS),
          assertIs<InstallResult.Success>(result).activation,
        )
        assertEquals("manual", server.installs.single().activation)
        assertEquals("MAX_ACTIVATION_ATTEMPTS", server.installs.single().activationError)
      }

      test("planner prefers free slots and updates") {
        val installed = ee.schimke.watchface.push.push.InstalledFace("s", aurora.packageName, 1)
        val full = ee.schimke.watchface.push.push.PushState(listOf(installed), 0)
        val roomy = ee.schimke.watchface.push.push.PushState(listOf(installed), 1)
        assertTrue(InstallPlanner.hasUpdate(aurora, full)) // installed v1 < design v3
        assertIs<InstallPlan.UpdateInstalled>(InstallPlanner.plan(aurora, full, true, 4))
        assertIs<InstallPlan.ReplaceOther>(InstallPlanner.plan(pulse, full, true, 4))
        assertEquals(InstallPlan.AddToFreeSlot, InstallPlanner.plan(pulse, roomy, true, 4))
      }
    }
}

private val device =
  DeviceInfo(
    wearOsApi = 36,
    deviceModel = "Pixel Watch 3",
    watchFacePushApiVersion = "1.0.0",
    appVersion = "0.7.0",
  )
