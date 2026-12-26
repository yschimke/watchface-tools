import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.compose.multiplatform)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.ktfmt)
  alias(libs.plugins.testballoon)
  id("watchface.maven-publishing")
}

description =
  "Watch face components as Remote Compose composables: every Watch Face Format element, plus " +
    "components only Remote Compose can draw, authored on rc-players' Compose Multiplatform " +
    "creation API and captured to a .rc document (JVM and Kotlin/Wasm)."

ktfmt { googleStyle() }

kotlin {
  explicitApi()

  // The same Java 17 floor as wff-core: compose-ui-builder's server-side runtime consumes it.
  jvm { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

  @OptIn(ExperimentalWasmDsl::class) wasmJs { browser() }

  sourceSets {
    commonMain.dependencies {
      api(project.dependencies.platform(libs.rc.creation.bom))
      api(libs.rc.creation.compose)
      @Suppress("DEPRECATION") api(compose.runtime)
    }
    commonTest.dependencies {
      implementation(libs.kotlin.test)
      implementation(libs.testballoon.framework.core)
    }
    jvmTest.dependencies {
      implementation(libs.rc.player.compose)
      implementation(libs.rc.player.protocol)
      implementation(libs.kotlinx.coroutines.test)
      implementation(libs.kotlinx.serialization.json)
      @Suppress("DEPRECATION") implementation(compose.desktop.currentOs)
      @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class) @Suppress("DEPRECATION")
      implementation(compose.uiTest)
    }
  }
}

// Render evidence: `-Pwatchface.remote.renders=<dir>` makes the JVM tests write the PNGs they play.
tasks.named<Test>("jvmTest") {
  providers.gradleProperty("watchface.remote.renders").orNull?.let {
    systemProperty("watchface.remote.renders", rootProject.file(it).absolutePath)
  }
  // The Pixel face recreations (PixelRecreationRenderTest): `-Pwatchface.pixel.renders=<dir>`
  // writes their PNGs and notes; `-Pwatchface.pixel.designs=<dir>` reads designs from elsewhere.
  val pixelDesigns =
    rootProject.file(
      providers.gradleProperty("watchface.pixel.designs").orNull
        ?: "docs/design/pixel-faces/designs",
    )
  systemProperty("watchface.pixel.designs", pixelDesigns.absolutePath)
  inputs
    .dir(pixelDesigns)
    .optional()
    .withPropertyName("pixelDesigns")
    .withPathSensitivity(PathSensitivity.RELATIVE)
  providers.gradleProperty("watchface.pixel.renders").orNull?.let {
    systemProperty("watchface.pixel.renders", rootProject.file(it).absolutePath)
  }
  // `-Pwatchface.features.update` rewrites ui-builder-catalog-remote/features.json from the
  // registry.
  if (providers.gradleProperty("watchface.features.update").isPresent) {
    systemProperty("watchface.features.update", "true")
  }
}

// The tests are JVM-only (they play captures with the CMP player over Skiko); there is nothing to
// run in a browser, and the Compose plugin otherwise asks for a Wasm executable to host ui-test.
// The Wasm target is still compiled by `check` and by CI's `compileKotlinWasmJs`.
tasks
  .matching {
    it.name == "checkComposeUiTestConfigurationForWasmJs" || it.name == "wasmJsBrowserTest"
  }
  .configureEach { enabled = false }
