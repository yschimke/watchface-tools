package ee.schimke.watchface.remote

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

val WatchFaceComponentsTest by testSuite {
  test("the catalog is a superset of the wff catalog") {
    val builder =
      Json.parseToJsonElement(catalogDir.resolve("ui-builder.json").readText()).jsonObject
    val wffIds = builder.getValue("statusSemantics").jsonObject.getValue("builtins").jsonObject.keys
    val missing = wffIds - WatchFaceComponents.all.map { it.id }.toSet()
    assertTrue(
      missing.isEmpty(),
      "the wff-watchface catalog has components this one lacks: $missing",
    )
    assertEquals(
      wffIds,
      WatchFaceComponents.wff.map { it.id }.toSet(),
      "every wff/ entry here is a wff-watchface builtin",
    )
  }

  test("the registry is exactly the remote catalog") {
    val builder =
      Json.parseToJsonElement(remoteCatalogDir.resolve("ui-builder.json").readText()).jsonObject
    val ids = builder.getValue("statusSemantics").jsonObject.getValue("builtins").jsonObject.keys
    assertEquals(ids, WatchFaceComponents.all.map { it.id }.toSet())
  }

  test("ids are unique and prefixed by support") {
    val ids = WatchFaceComponents.all.map { it.id }
    assertEquals(ids.size, ids.toSet().size)
    WatchFaceComponents.all.forEach {
      val remoteOnly =
        it.support == WatchFaceComponents.Support.REMOTE_ONLY ||
          it.support == WatchFaceComponents.Support.REMOTE_ONLY_DROPPED_IN_WFF
      assertEquals(remoteOnly, it.id.startsWith(WatchFaceComponents.REMOTE_PREFIX), it.id)
      assertEquals(remoteOnly, it.wffElement == null, it.id)
    }
  }

  test("a face with a remote only component no longer exports to wff") {
    assertTrue(WatchFaceComponents.exportsToWff(listOf("wff/scene", "wff/part-draw")))
    assertFalse(WatchFaceComponents.exportsToWff(listOf("wff/scene", "rc/progress-ring")))
  }

  test("a face with layout states still exports to wff at rest") {
    assertTrue(
      WatchFaceComponents.exportsToWff(
        listOf("wff/scene", "wff/group", "rc/layout-states", "rc/state-variant"),
      ),
    )
  }
}
