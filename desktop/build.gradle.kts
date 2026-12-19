import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.3.20"
    id("org.jetbrains.compose") version "1.10.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.20"
    kotlin("plugin.serialization") version "2.3.20"
}

val isCi = providers.environmentVariable("CI")
    .map { it.equals("true", ignoreCase = true) }
    .orElse(false)
    .get()
if (!isCi) {
    val buildRoot = providers.environmentVariable("LOCALAPPDATA")
        .orElse(providers.systemProperty("java.io.tmpdir"))
        .get()
    layout.buildDirectory.set(file("$buildRoot/MijiaACMonitorDesktopBuild"))
}

val rawAppVersion = providers.gradleProperty("appVersion").orElse("1.0.0").get().removePrefix("v")
val normalizedPackageVersion = Regex("""^\d+\.\d+\.\d+""").find(rawAppVersion)?.value ?: "1.0.0"

group = "com.mijia.acmonitor.desktop"
version = normalizedPackageVersion

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("net.java.dev.jna:jna:5.6.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}

compose.desktop {
    application {
        mainClass = "com.mijia.acmonitor.desktop.MainKt"
        jvmArgs(
            "-Xms16m",
            "-Xmx192m",
            "-XX:+UseG1GC",
            "-XX:MinHeapFreeRatio=10",
            "-XX:MaxHeapFreeRatio=20",
            "-XX:G1PeriodicGCInterval=60000",
            "-XX:+UseStringDeduplication",
            "-XX:ReservedCodeCacheSize=64m",
            "-XX:MinMetaspaceFreeRatio=10",
            "-XX:MaxMetaspaceFreeRatio=20",
        )
        nativeDistributions {
            targetFormats(TargetFormat.Exe)
            packageName = "MijiaACMonitor"
            packageVersion = normalizedPackageVersion
            description = "Mijia Air Conditioner Monitor Desktop"
            vendor = "MijiaACMonitor"
            modules("java.instrument", "java.logging", "jdk.unsupported", "jdk.crypto.ec")
            windows {
                menu = true
                shortcut = true
                dirChooser = true
                perUserInstall = true
                menuGroup = "MijiaACMonitor"
                upgradeUuid = "b9e7a4c2-6f31-4d8e-9a52-3c1f8e7d2b40"
            }
        }
    }
}
