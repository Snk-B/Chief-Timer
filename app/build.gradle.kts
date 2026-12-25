import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

/**
 * Release signing is optional and stays OUTSIDE the project (never commit it). Put storeFile,
 * storePassword, keyAlias and keyPassword in ~/.android-signing/chieftimer/keystore.properties,
 * or pass another file with -PchieftimerSigning=<path to keystore.properties>.
 * Without one, assembleRelease builds an unsigned APK. See "Building from source" in the README.
 */
val signingPropsFile: File = (findProperty("chieftimerSigning") as String?)?.let(::File)
    ?: File(System.getProperty("user.home"), ".android-signing/chieftimer/keystore.properties")
val signingProps: Properties? = signingPropsFile.takeIf { it.isFile }?.let { f ->
    Properties().apply { f.inputStream().use(::load) }
}

android {
    namespace = "com.snkb.chieftimer"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.snkb.chieftimer"
        minSdk = 26
        targetSdk = 37
        // GitHub Actions passes the next release number (-PappVersionName=2.4 -PappVersionCode=204, from the
        // newest CT tag), so dev and release builds count upward together. The values below are only used
        // Releases are named CT<versionName> (CT2.4 ... CT4.3.0, CT4.3.1).
        versionCode = (findProperty("appVersionCode") as String?)?.toInt() ?: 40600
        versionName = (findProperty("appVersionName") as String?) ?: "4.6.0"
        // Shown in crash reports (crash/CrashReporter.kt). R8 runs without obfuscation (-dontobfuscate).
        manifestPlaceholders["r8"] = "on (no-obfuscate)"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // One fixed key for every Chief Timer debug build (CI and local).
        create("fixedDebug") {
            storeFile = rootProject.file("app/chieftimer-debug.keystore")
            storePassword = "chieftimer"
            keyAlias = "chieftimer"
            keyPassword = "chieftimer"
        }
        if (signingProps != null) {
            create("release") {
                storeFile = File(signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs.getByName("fixedDebug")
        }
        release {
            // Without keystore.properties Gradle builds app-release-unsigned.apk, which phones refuse to install.
            signingConfig = signingConfigs.findByName("release")
            // R8 shrinking & Compose/lambda optimization are enabled with -dontobfuscate + -dontrepackage
            // in keepRules/rules.keep, keeping stack traces readable and avoiding cross-package access issues.
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.datastore.preferences)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
/**
 * `./gradlew archiveRelease` = assembleRelease, then copies app-release.apk to ChiefTimer-<version>.apk
 * in the project root. R8 runs with -dontobfuscate, so stack traces remain readable as-is.
 */
abstract class ArchiveReleaseTask : DefaultTask() {
    @get:InputFile abstract val apk: RegularFileProperty
    @get:OutputFile abstract val apkOut: RegularFileProperty

    @TaskAction
    fun archive() {
        apk.get().asFile.copyTo(apkOut.get().asFile, overwrite = true)
        logger.lifecycle("APK -> ${apkOut.get().asFile}")
    }
}

val releaseVersion = android.defaultConfig.versionName!!
tasks.register<ArchiveReleaseTask>("archiveRelease") {
    dependsOn("assembleRelease")
    apk.set(layout.buildDirectory.file("outputs/apk/release/app-release.apk"))
    apkOut.set(rootProject.layout.projectDirectory.file("ChiefTimer-$releaseVersion.apk"))
}
