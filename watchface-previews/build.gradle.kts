import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The watch faces as @Previews: the Pixel Watch face recreations in
// docs/design/pixel-faces/adaptive, each at rest, with the 150 px bottom inset and with a slot
// expanded, played through :watchface-remote and rc-players. compose-preview renders them for every
// PR's before/after comment (.github/workflows/compose-preview.yml). Never published.
plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.compose.multiplatform)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.ktfmt)
  alias(libs.plugins.compose.preview)
}

ktfmt { googleStyle() }

kotlin {
  jvm { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

  sourceSets {
    jvmMain.dependencies {
      implementation(project(":watchface-remote"))
      implementation(project.dependencies.platform(libs.rc.creation.bom))
      implementation(libs.rc.player.compose)
      implementation(libs.rc.player.protocol)
      implementation(libs.kotlinx.serialization.json)
      implementation(libs.compose.multiplatform.ui.tooling.preview)
      implementation(libs.compose.preview.annotations)
      @Suppress("DEPRECATION") implementation(compose.desktop.currentOs)
    }
    // The designs and their sidecars, read as resources: `adaptive/designs/<name>.json`, and the
    // sample images they name beside the original designs.
    jvmMain {
      resources.srcDir(rootProject.layout.projectDirectory.dir("docs/design/pixel-faces"))
      resources.include("adaptive/designs/**", "designs/*.png")
    }
  }
}
