// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.compose.compiler) apply false
  alias(libs.plugins.kotlin.serialization) apply false
}

val isCi = providers.environmentVariable("CI")
  .map { it.equals("true", ignoreCase = true) }
  .orElse(false)
  .get()
if (!isCi) {
  val buildRoot = providers.environmentVariable("LOCALAPPDATA")
    .orElse(providers.systemProperty("java.io.tmpdir"))
    .get()
  layout.buildDirectory.set(file("$buildRoot/MijiaACMonitorBuild/root"))
}
