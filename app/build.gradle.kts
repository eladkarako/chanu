import buildlogic.GenerateLanguageResources
import com.android.build.api.variant.FilterConfiguration.FilterType.ABI
import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Keep every Gradle output for this module under <repo>/build/app instead of
// app/build. The release mirror then lives next to it in <repo>/build/release.
layout.buildDirectory.set(rootProject.layout.projectDirectory.dir("build/app"))


// ============================================================================
// SUPPORTED LANGUAGES
// ============================================================================

// The task lives in buildSrc so Gradle can instantiate it; it scans the
// values-* folders and writes both the settings list and the platform
// per-app language configuration.
val generateLanguageResources =
    tasks.register<GenerateLanguageResources>("generateLanguageResources") {
        group = "build"
        description = "Generates the supported-language list from the values-* folders."
        resDirectory.set(layout.projectDirectory.dir("src/main/res"))
        outputDirectory.set(layout.buildDirectory.dir("generated/languages/res"))
    }


// ============================================================================
// VERSION CONFIGURATION
// ============================================================================

fun parseAndValidateVersion(versionString: String): Triple<Int, Int, Int> {
    println("[VERSION] parseAndValidateVersion versionString:${versionString}")

    val parts = versionString.split(".").map(String::toInt)

    require(parts.size == 3) {
        "version.txt must have three parts (major.minor.patch), got: ${versionString}"
    }
    println("[VERSION] Parts: major=${parts[0]}, minor=${parts[1]}, patch=${parts[2]}")

    require(parts.all { it >= 0 }) {
        "All version parts must be non-negative"
    }
    println("[VERSION] All parts are non-negative [OK]")

    require(parts[1] in 0..99 && parts[2] in 0..99) {
        "Minor and patch must be 0-99, got: ${parts[1]}.${parts[2]}"
    }
    println("[VERSION] Minor and patch in valid range (0-99) [OK]")

    return Triple(parts[0], parts[1], parts[2])
}

fun calculateBaseVersionCode(major: Int, minor: Int, patch: Int): Int {
    println("[VERSION] calculateBaseVersionCode major:${major}, minor:${minor}, patch:${patch}")

    val baseVersionCode = major * 10_000 + minor * 100 + patch
    println("[VERSION] Base version code: ${baseVersionCode}")

    // The ABI suffix is appended per output in androidComponents below, so the
    // final code is baseVersionCode * 10 + suffix.
    require(baseVersionCode in 1..210_000_000) {
        "Generated versionCode is outside Android's supported range: ${baseVersionCode}"
    }
    println("[VERSION] Base version code is within valid range [OK]")

    return baseVersionCode
}

val versionFile = rootProject.file("version.txt")
require(versionFile.exists()) {
    "version.txt not found at ${versionFile.absolutePath}"
}
val appVersionName = versionFile.readText().trim()
println("[VERSION] got version name string from /version.txt, content: ${appVersionName}")

println("[VERSION] ============================================")
val (versionMajor, versionMinor, versionPatch) = parseAndValidateVersion(appVersionName)
val baseVersionCode = calculateBaseVersionCode(versionMajor, versionMinor, versionPatch)
println("[VERSION] ============================================\n")


// ============================================================================
// KEYSTORE CONFIGURATION
// ============================================================================

data class KeystoreConfig(
    val storeFile: String,
    val storePassword: String,
    val keyAlias: String,
    val keyPassword: String,
)

fun loadKeystoreConfig(): KeystoreConfig? {
    println("[KEYSTORE] ============================================")
    println("[KEYSTORE] Loading keystore configuration...")

    val properties = Properties()
    val propertiesFile = rootProject.file("keystore.properties")

    if (propertiesFile.exists()) {
        println("[KEYSTORE] Found keystore.properties file: ${propertiesFile.absolutePath}")
        FileInputStream(propertiesFile).use(properties::load)
        println("[KEYSTORE] Loaded properties from file")
    } else {
        println("[KEYSTORE] keystore.properties file not found, trying environment variables")
    }

    fun getValue(propertyKey: String, envKey: String): String? {
        val fromFile = properties.getProperty(propertyKey)
        if (fromFile != null) {
            println("[KEYSTORE] Found '${propertyKey}' in './keystore.properties' file")
            return fromFile
        }

        val fromEnv = System.getenv(envKey)
        if (fromEnv != null) {
            println("[KEYSTORE] Found '${envKey}' in environment variables")
            return fromEnv
        }

        println("[KEYSTORE] '${propertyKey}' / '${envKey}' not found anywhere")
        return null
    }

    val storeFile = getValue("storeFile", "CHANU_STORE_FILE")
    if (storeFile == null) {
        println("[KEYSTORE] Keystore file not configured. Using debug signing for release builds.")
        println("[KEYSTORE] ============================================\n")
        return null
    }
    println("[KEYSTORE] Keystore file configured: ${storeFile}")

    val storePassword = getValue("storePassword", "CHANU_STORE_PASSWORD")
    require(storePassword != null) {
        "storePassword not found in keystore.properties or CHANU_STORE_PASSWORD env var"
    }
    println("[KEYSTORE] Keystore password configured [OK]")

    val keyAlias = getValue("keyAlias", "CHANU_KEY_ALIAS")
    require(keyAlias != null) {
        "keyAlias not found in keystore.properties or CHANU_KEY_ALIAS env var"
    }
    println("[KEYSTORE] Key alias configured: ${keyAlias} [OK]")

    val keyPassword = getValue("keyPassword", "CHANU_KEY_PASSWORD")
    require(keyPassword != null) {
        "keyPassword not found in keystore.properties or CHANU_KEY_PASSWORD env var"
    }
    println("[KEYSTORE] Key password configured [OK]")

    println("[KEYSTORE] All keystore credentials loaded successfully [OK]")
    println("[KEYSTORE] ============================================\n")

    return KeystoreConfig(
        storeFile = storeFile,
        storePassword = storePassword,
        keyAlias = keyAlias,
        keyPassword = keyPassword,
    )
}

val keystoreConfig = loadKeystoreConfig()


// ============================================================================
// ANDROID CONFIGURATION
// ============================================================================

android {
    namespace = "com.karako.chanu"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.karako.chanu"
        minSdk = 24
        targetSdk = 37
        versionCode = baseVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        println("[ANDROID] App configured: version=${appVersionName} (base code=${baseVersionCode})")

        vectorDrawables.useSupportLibrary = true
    }

    splits {
        abi {
            println("[ANDROID] ABI splits enabled: armeabi-v7a, arm64-v8a, x86, x86_64")
            println("[ANDROID] Universal APK enabled for all architectures")

            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    signingConfigs {
        if (keystoreConfig != null) {
            println("[SIGNING] Creating release signing config with keystore credentials")

            create("release") {
                storeFile = rootProject.file(keystoreConfig.storeFile)
                storePassword = keystoreConfig.storePassword
                keyAlias = keystoreConfig.keyAlias
                keyPassword = keystoreConfig.keyPassword

                enableV1Signing = true
                enableV2Signing = true
            }

            val releaseConfig = signingConfigs.getByName("release")
            println("[SIGNING] Validating release signing config...")
            check(releaseConfig.storeFile != null) { "[SIGNING] storeFile is NULL" }
            println("[SIGNING] [OK] storeFile: ${releaseConfig.storeFile}")
            println("[SIGNING] [OK] storePassword: [REDACTED]")
            println("[SIGNING] [OK] keyAlias: ${releaseConfig.keyAlias}")
            println("[SIGNING] [OK] keyPassword: [REDACTED]")
            println("[SIGNING] Release signing config created [OK]")
        } else {
            println("[SIGNING] No keystore configured. Release builds will use debug signing.")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            isMinifyEnabled = false
        }
        release {
            println("[BUILD] Configuring release build type...")

            isMinifyEnabled = true
            println("[BUILD] Minification enabled")

            // Resource shrinking removes strings, colours, dimensions and
            // drawables that no reachable code references. It needs R8's
            // minification pass above, so the two always travel together.
            isShrinkResources = true
            println("[BUILD] Resource shrinking enabled")

            signingConfig = if (keystoreConfig != null) {
                println("[BUILD] Using release signing config")
                signingConfigs.getByName("release")
            } else {
                println("[BUILD] Keystore not configured, falling back to debug signing")
                signingConfigs.getByName("debug")
            }

            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            println("[BUILD] ProGuard rules configured")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
        println("[COMPILE] Java compatibility set to VERSION_17")
    }


    buildFeatures {
        // ChanHttpClient reports BuildConfig.VERSION_NAME in its User-Agent.
        buildConfig = true
    }

    androidResources {
        // Keep every translation that actually ships. localeFilters matches
        // exact resource tags, so regional folders need their full tag: a bare
        // "es" filter would drop values-es-rMX. Hebrew keeps the legacy "iw"
        // qualifier.
        localeFilters += listOf(
            "ar", "de", "en", "en-rAU", "en-rCA", "en-rGB", "en-rIE", "en-rIN",
            "en-rNZ", "en-rSG", "en-rZA", "es", "es-rES", "es-rMX", "fr",
            "fr-rCA", "hi", "it", "iw", "ja", "ko", "nl", "pl", "pt", "pt-rBR",
            "pt-rPT", "ro", "ru", "sv", "tr", "uk", "vi", "zh", "zh-rCN",
        )
    }

    packaging {
        resources {
            println("[PACKAGING] Excluding license and metadata files")
            excludes += setOf(
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/DEPENDENCIES",
                "META-INF/*.kotlin_module",
                "META-INF/*.version",
                "META-INF/version-control-info.textproto",
                "META-INF/com/android/build/gradle/app-metadata.properties",
            )
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}


// ============================================================================
// ABI-SPECIFIC VERSION CODES
// ============================================================================

val universalCode = 0

val abiCodes = mapOf(
    "armeabi-v7a" to 1,
    "arm64-v8a" to 2,
    "x86" to 3,
    "x86_64" to 4,
)

println("[ABI] ============================================")
println("[ABI] Setting up ABI-specific version codes...")

val seenReleaseCodes = mutableMapOf<Int, String>()

androidComponents {
    onVariants { variant ->
        variant.sources.res?.addGeneratedSourceDirectory(
            generateLanguageResources,
            GenerateLanguageResources::outputDirectory,
        )

        println("[VERSION] variant=${variant.name}, buildType=${variant.buildType}, outputs=${variant.outputs.size}, base=${baseVersionCode}")

        variant.outputs.forEach { output ->
            val abi = output.filters.find { it.filterType == ABI }?.identifier
            val label: String
            val suffix: Int

            if (abi == null) {
                label = "universal"
                suffix = universalCode
            } else {
                label = abi
                suffix = abiCodes[abi]
                    ?: throw GradleException("[VERSION] ABI '${abi}' has no entry in abiCodes")
            }

            val code = baseVersionCode * 10 + suffix
            output.versionCode.set(code)

            // Duplicate check only for release builds, since debug and release
            // are never uploaded together and may share codes safely.
            if (variant.buildType == "release") {
                val previous = seenReleaseCodes.put(code, "${variant.name}/${label}")
                if (previous != null) {
                    throw GradleException("[VERSION] Duplicate versionCode ${code}: ${previous} and ${variant.name}/${label}")
                }
            }

            println("[VERSION] ${variant.name}/${label}: versionCode=${code} (base=${baseVersionCode}, suffix=${suffix})")
        }
    }
}

println("[ABI] ============================================\n")


// ============================================================================
// DEPENDENCIES
// ============================================================================

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.androidx.core)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.loader)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.viewpager2)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(libs.androidx.drawerlayout)
    implementation(libs.androidx.localbroadcastmanager)
    implementation(libs.androidx.legacy.support.v4)

    implementation(libs.glide)
    annotationProcessor(libs.glide.compiler)
    implementation(libs.glide.okhttp3)

    implementation(libs.okhttp)
    implementation(libs.okhttp.brotli)
    debugImplementation(libs.okhttp.logging)

    implementation(libs.jackson.databind)

    implementation(libs.cronet)

    implementation(libs.commons.io)
    implementation(libs.commons.lang3)

    implementation(libs.kotlinx.coroutines.android)
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.4.21")

    // Pure JVM tests for request building and small data helpers.
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    // On-device tests use the real Android runtime and the bundled network stack.
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
}


// ============================================================================
// RELEASE ARTIFACTS
// ============================================================================

// Mirror release APKs and bundles into <repo>/build/release for easy access.
val collectReleaseArtifacts = tasks.register<Copy>("collectReleaseArtifacts") {
    group = "build"
    description = "Copies release APKs and AABs into <repo>/build/release."
    from(layout.buildDirectory.dir("outputs/apk/release")) { include("*.apk") }
    from(layout.buildDirectory.dir("outputs/bundle/release")) { include("*.aab") }
    into(rootProject.layout.projectDirectory.dir("build/release"))
}

tasks.matching { it.name == "assembleRelease" || it.name == "bundleRelease" }
    .configureEach { finalizedBy(collectReleaseArtifacts) }
