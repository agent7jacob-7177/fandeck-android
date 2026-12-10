plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.android.lint)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kover)
}

// ADR 0002 (in tech-updates-android): iOS 18 minimum.
private val iosMinVersion = "18.0"

kotlin {
    compilerOptions {
        // expect object (Room's database constructor) is Beta.
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = "com.code7.fandeck.shared"
        compileSdk {
            version =
                release(37) {
                    minorApiLevel = 1
                }
        }
        minSdk = 26

        // Packages the Compose resources (strings) and the card font as Android resources/assets.
        androidResources {
            enable = true
        }

        withHostTest {
            // Room, DataStore and the image loader's tests run on Robolectric.
            isIncludeAndroidResources = true
        }

        lint {
            abortOnError = true
        }
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.compilerOptions {
            freeCompilerArgs.add("-Xoverride-konan-properties=osVersionMin.${target.konanTarget.name}=$iosMinVersion")
        }
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            api(libs.androidx.room.runtime)
            api(libs.androidx.datastore.preferences)
            api(libs.coil.compose)
            implementation(libs.coil.network.ktor3)

            api(libs.compose.mp.runtime)
            api(libs.compose.mp.foundation)
            api(libs.compose.mp.material3)
            api(libs.compose.mp.ui)
            api(libs.compose.mp.resources)
            implementation(libs.compose.mp.ui.tooling.preview)
            api(libs.jetbrains.lifecycle.viewmodel.compose)
            implementation(libs.jetbrains.lifecycle.runtime.compose)
            implementation(libs.jetbrains.navigation.compose)
        }
        androidMain.dependencies {
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.androidx.room.ktx)
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(libs.androidx.sqlite.bundled)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.turbine)
            implementation(libs.robolectric)
            implementation(libs.androidx.test.core)
            implementation(libs.androidx.test.ext.junit)
            implementation(libs.androidx.room.testing)
            implementation(libs.okhttp.mockwebserver3)
        }
    }
}

dependencies {
    // Room's generated DAOs and database constructor, per target.
    listOf("kspAndroid", "kspIosArm64", "kspIosSimulatorArm64").forEach { add(it, libs.androidx.room.compiler) }
}

compose.resources {
    // Public so the app's UI tests can look up the same strings.
    publicResClass = true
    packageOfResClass = "com.code7.fandeck.resources"
    // One copy of the card font: Android loads it as a font resource (R.font, as before the port), iOS as
    // a Compose resource from the same folder.
    customDirectory(
        sourceSetName = "iosMain",
        directoryProvider = provider { layout.projectDirectory.dir("src/androidMain/res") },
    )
}

room {
    // Moved from app/schemas: same files, same identity hashes (MigrationTest reads them from here).
    schemaDirectory("$projectDir/schemas")
}

ktlint {
    version.set(libs.versions.ktlint)
    filter {
        // Room's KSP output (per target) and the Compose resource accessors are generated code.
        exclude { it.file.path.contains("${File.separator}build${File.separator}generated${File.separator}") }
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.files("config/detekt/detekt.yml"))
    source.setFrom(
        "src/commonMain/kotlin",
        "src/commonTest/kotlin",
        "src/androidMain/kotlin",
        "src/androidHostTest/kotlin",
        "src/iosMain/kotlin",
        "src/iosTest/kotlin",
    )
}

kover {
    // The root `koverVerifyApp` (CI) runs this module's check too: the same data+domain rule the app had.
    currentProject { createVariant("app") { add("android") } }
    reports {
        filters {
            includes { packages("com.code7.fandeck.data", "com.code7.fandeck.domain") }
            excludes {
                annotatedBy("*Generated*")
                classes("*_Impl", "*_Impl\$*", "*\$\$serializer", "*Dao_Impl*", "*Constructor")
                annotatedBy("androidx.room.Database")
            }
        }
        variant("app") {
            verify { rule("data+domain line coverage") { minBound(70) } }
        }
    }
}
