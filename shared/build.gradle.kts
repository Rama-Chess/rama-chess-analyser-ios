import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("multiplatform")
    kotlin("plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    // The Android app moved to Kotlin 2.4, where break / continue inside inline lambdas is standard;
    // Kotlin 2.1 has it behind this flag.
    compilerOptions { freeCompilerArgs.add("-Xnon-local-break-continue") }

    // Desktop is here only so the shared screens can be compiled and looked at on the Windows laptop.
    jvm("desktop")

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(compose.components.resources)
            // BackHandler for Compose Multiplatform (androidx.compose.ui.backhandler).
            implementation("org.jetbrains.compose.ui:ui-backhandler:1.8.2")
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
            // The real multiplatform annotations; a stand-in with the same names breaks the iOS link.
            implementation("androidx.annotation:annotation:1.9.1")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
            implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.6.2")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
            implementation("io.ktor:ktor-client-core:3.1.3")
            implementation("io.coil-kt.coil3:coil-compose:3.2.0")
            implementation("io.coil-kt.coil3:coil-svg:3.2.0")
            implementation("io.coil-kt.coil3:coil-network-ktor3:3.2.0")
            implementation("dev.chrisbanes.haze:haze:1.6.10")
            
            
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
                // CIO, not OkHttp: the real okhttp3 classes would clash with the offline okhttp3 stand-ins in commonMain.
                implementation("io.ktor:ktor-client-cio:3.1.3")
            }
        }
        iosMain.dependencies {
            implementation("io.ktor:ktor-client-darwin:3.1.3")
        }
    }
}

// The generated resources class is com.ramachess.app.res.Res (see com/ramachess/app/R.kt and
// com.ramachess.platform.RES_PACKAGE, which must name the same package).
compose.resources {
    publicResClass = true
    packageOfResClass = "com.ramachess.app.res"
    generateResClass = always
}

compose.desktop {
    application {
        mainClass = "com.ramachess.app.DesktopMainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Exe)
            packageName = "RamaChessAnalyser"
            packageVersion = "1.0.0"
        }
    }
}
