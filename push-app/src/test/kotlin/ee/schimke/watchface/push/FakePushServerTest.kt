package ee.schimke.watchface.push

import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.watchface.push.data.ApiException
import ee.schimke.watchface.push.data.DefaultJson
import ee.schimke.watchface.push.data.DesignList
import ee.schimke.watchface.push.data.FakePushServer
import ee.schimke.watchface.push.data.HttpPushApi
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient

/** The fake follows the server's access rules: public faces are open, private ones need a link. */
val FakePushServerTest by testSuite {
  testFixture {
    object {
      val pair = fakeServerApi()
      val server = pair.first
      val api = pair.second
    }
  } asContextForEach
    {
      test("anonymous callers see only public designs") {
        assertEquals(server.publicDesigns, api.listDesigns(null))
        assertEquals(server.designs, api.listDesigns(server.deviceToken))
      }

      test("public apks download anonymously and private ones need the token") {
        val file = File.createTempFile("fake", ".apk")
        val aurora = server.designs.first { it.id == "aurora" }
        assertEquals(aurora.sha256, api.downloadApk(null, aurora, file))

        val pulse = server.designs.first { it.id == "pulse" }
        val refused = assertFailsWith<ApiException> { api.downloadApk(null, pulse, file) }
        assertEquals(401, refused.status)
        assertEquals(pulse.sha256, api.downloadApk(server.deviceToken, pulse, file))
        file.delete()
      }

      test("a wrong token is refused even for public designs") {
        assertEquals(401, assertFailsWith<ApiException> { api.listDesigns("revoked") }.status)
      }

      test("extra catalog designs are listed for everyone") {
        val extra = MockWebServer().apply { start() }
        val real = FakeDesigns.sample.copy(id = "real", title = "Real face")
        val body = DefaultJson.encodeToString(DesignList.serializer(), DesignList(listOf(real)))
        repeat(2) { extra.enqueue(MockResponse.Builder().body(body).build()) }
        val fake = FakePushServer(FAKE_HOST, extraCatalogUrl = extra.url("/extra.json").toString())
        val withExtra =
          HttpPushApi("https://$FAKE_HOST", OkHttpClient.Builder().addInterceptor(fake).build())

        assertEquals(fake.publicDesigns + real, withExtra.listDesigns(null))
        assertEquals(fake.designs + real, withExtra.listDesigns(fake.deviceToken))
        extra.close()
      }

      test("without auto approval only an explicit approval links") {
        val fake = FakePushServer(FAKE_HOST, autoApprove = false)
        val manual =
          HttpPushApi("https://$FAKE_HOST", OkHttpClient.Builder().addInterceptor(fake).build())
        val code = manual.createDeviceCode(ee.schimke.watchface.push.data.DeviceCodeRequest())
        repeat(5) { assertEquals("pending", manual.poll(code.code, code.pollSecret).status) }

        fake.approvePending()
        val approved = manual.poll(code.code, code.pollSecret)
        assertEquals("approved", approved.status)
        assertEquals(fake.deviceToken, approved.deviceToken)

        // A new code needs approving again.
        val next = manual.createDeviceCode(ee.schimke.watchface.push.data.DeviceCodeRequest())
        assertEquals("pending", manual.poll(next.code, next.pollSecret).status)
      }
    }
}
