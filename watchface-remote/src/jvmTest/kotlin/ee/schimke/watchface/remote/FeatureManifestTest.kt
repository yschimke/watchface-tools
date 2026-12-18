package ee.schimke.watchface.remote

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * `ui-builder-catalog-remote/features.json` is [WatchFaceFeatures] written out: what `generate.py`
 * builds the `rc-watchface` catalog's `rc/…` builtins from, each with the call a source exporter
 * writes for it. Rewrite it with `./gradlew :watchface-remote:jvmTest -Pwatchface.features.update`.
 */
class FeatureManifestTest {
  private val file = remoteCatalogDir.resolve("features.json")

  private fun manifest(): String {
    val json = Json { prettyPrint = true }
    val root = buildJsonObject {
      put(
        "\$comment",
        "GENERATED from WatchFaceFeatures by FeatureManifestTest; do not edit. Rewrite with " +
          "./gradlew :watchface-remote:jvmTest -Pwatchface.features.update",
      )
      put("groups", JsonArray(WatchFaceFeatures.componentGroups.map(::JsonPrimitive)))
      put(
        "features",
        JsonArray(
          WatchFaceFeatures.components.map { feature ->
            buildJsonObject {
              put("id", feature.id)
              put("displayName", feature.displayName)
              put("group", feature.group)
              put("composable", "ee.schimke.watchface.remote.${feature.composable}")
              put("description", feature.description)
              put("seenOn", JsonArray(feature.seenOn.map(::JsonPrimitive)))
              put(
                "properties",
                JsonArray(
                  feature.properties.map { p ->
                    buildJsonObject {
                      put("name", p.name)
                      put("jsonType", p.type.jsonType)
                      p.default?.let { put("default", it) }
                      put("notes", p.notes)
                      if (p.allowedValues.isNotEmpty()) {
                        put("allowedValues", JsonArray(p.allowedValues.map(::JsonPrimitive)))
                      }
                    }
                  },
                ),
              )
              put("call", call(feature.call))
            }
          },
        ),
      )
    }
    return json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), root) + "\n"
  }

  /** A [WatchFaceFeatures.RemoteCall] as the catalog publishes it for source exporters. */
  private fun call(call: WatchFaceFeatures.RemoteCall) = buildJsonObject {
    put("function", call.function)
    put("imports", JsonArray(call.imports.map(::JsonPrimitive)))
    put(
      "arguments",
      JsonArray(
        call.arguments.map { p ->
          buildJsonObject {
            put("parameter", p.parameter)
            put("property", p.name)
            put("value", p.argument.wire)
            p.default?.let { put("default", it) }
            p.template?.let { put("template", it) }
            p.min?.let { put("min", it) }
            p.max?.let { put("max", it) }
            p.trueWhen?.let { put("trueWhen", it) }
          }
        },
      ),
    )
  }

  @Test
  fun theCatalogManifestIsTheRegistry() {
    val expected = manifest()
    if (System.getProperty("watchface.features.update") == "true") file.writeText(expected)
    assertEquals(
      expected,
      if (file.exists()) file.readText() else "",
      "features.json is stale: run ./gradlew :watchface-remote:jvmTest -Pwatchface.features.update",
    )
  }
}
