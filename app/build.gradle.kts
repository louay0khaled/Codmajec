plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

import java.util.Base64

// Materialize the fixed debug keystore from its committed base64 form.
// The push pipeline carries UTF-8 text only, so the binary keystore cannot
// be committed raw; CI decodes it here at configuration time, before any
// signing happens. Locally the decoded file already exists and is kept.
val storeposDebugKeystore = rootProject.file("debug.keystore")
if (!storeposDebugKeystore.exists()) {
    val b64Text = rootProject.file("debug.keystore.b64").readText().replace(Regex("\\s"), "")
    storeposDebugKeystore.writeBytes(Base64.getDecoder().decode(b64Text))
}

// Materialize the Thmanyah Serif Display fonts (1.4-dev.4 — the owner's
// Thmanyah-only type rule enters the app). Same base64 route as the
// debug keystore above: the push pipeline carries UTF-8 text only, so
// the OTF binaries are committed as .b64 text under app/fonts-b64/
// and decoded here at configuration time into a generated res dir
// (added to the main source set below), so R.font.thmanyah_serif_*
// exist for Compose and for the raster/PDF renderers. Decoded sizes:
// regular 246668, medium 249124, black 247992 bytes.
// dev.6 calibration: only three files are generated — the Light .b64
// REMAINS staged under app/fonts-b64 but is intentionally NOT decoded
// (the app now uses Regular + Medium everywhere, and Black only for
// displaying the shop name — see ui/theme/Type.kt).
val thmanyahFontsResDir = layout.buildDirectory.dir("generated/thmanyahFonts/res").get().asFile
listOf(
    "thmanyah_serif_regular",
    "thmanyah_serif_medium",
    "thmanyah_serif_black"
).forEach { fontName ->
    val outFile = File(thmanyahFontsResDir, "font/$fontName.otf")
    if (!outFile.exists() || outFile.length() == 0L) {
        outFile.parentFile.mkdirs()
        val b64Text = file("fonts-b64/$fontName.b64").readText().replace(Regex("\\s"), "")
        outFile.writeBytes(Base64.getDecoder().decode(b64Text))
    }
}

// Materialize the Pack C «واقعية» sounds (1.4-dev.7): REAL CC0
// recordings (see app/SOUNDS_SOURCES.md, Pack C table). Same route as
// the fonts above — the push pipeline carries UTF-8 text only, so the
// OGG binaries are committed as .b64 text under app/sounds-b64/ and
// decoded here at configuration time into a generated res dir (added
// to the main source set below), so R.raw.snd_c_* exist for
// SoundManager. Packs A/B keep their committed res/raw binaries.
val packCSoundsResDir = layout.buildDirectory.dir("generated/packCSounds/res").get().asFile
listOf(
    "click", "add_to_cart", "sale_complete", "payment", "delete",
    "error", "scan", "print", "backup_done", "unlock"
).forEach { soundName ->
    val outFile = File(packCSoundsResDir, "raw/snd_c_$soundName.ogg")
    if (!outFile.exists() || outFile.length() == 0L) {
        outFile.parentFile.mkdirs()
        val b64Text = file("sounds-b64/snd_c_$soundName.b64").readText().replace(Regex("\\s"), "")
        outFile.writeBytes(Base64.getDecoder().decode(b64Text))
    }
}

android {
    namespace = "com.louay.storepos"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.louay.storepos"
        minSdk = 26
        targetSdk = 34
        versionCode = 43
        // Commercial release "1.4.0" (owner-ordered 2026-11-01): the whole
        // 1.4 round — Gemini AI assistant (BYOK), per-invoice pinned
        // payments («كل شي لحال»), seven full tonal rainbow themes on top
        // of Warm Artisan, real recorded sound Pack C, unified spring
        // motion, rotated-barcode scanning, R8-minified builds, and the
        // re-cut launcher icon (transparent storefront cutout filling the
        // adaptive-icon bounds over a FULLY TRANSPARENT background layer —
        // owner's explicit call, 2026-11-01).
        // Signed locally with the project keystore; CI artifacts stay
        // unsigned. Commercial numbering restarted at "1.1.1" (owner's
        // explicit decision — not a typo for 1.11.x); versionCode rises
        // monotonically.
        versionName = "1.4.0"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        // FIXED debug key (base64 form committed at the project root as
        // debug.keystore.b64, decoded above; standard public Android-debug
        // credentials — NOT a secret). CI runners generate a
        // fresh debug keystore on every run, so without this every CI debug
        // APK carried a different signature and Android refused install-over
        // updates (the owner had to uninstall before every test build).
        // Pinning one keystore makes all debug builds share one signature.
        create("storeposDebug") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            // R8 minify + resource shrinking: smaller, faster-loading release builds.
            // No signingConfig here on purpose — CI artifacts stay unsigned and
            // signing happens externally with the project keystore.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            // dev.6 — owner's standing order: even TEST builds ship
            // R8-minified + resource-shrunk («لو حتى كان بناء تجريبي
            // اضربه بR8 لتوفير باقة الانترنت»): the artifact he
            // downloads over mobile data is release-sized. Same proguard
            // files as the proven commercial release rules. The FIXED
            // storeposDebug signing below is untouched, so these builds
            // keep one signature and install over each other.
            isMinifyEnabled = true
            isShrinkResources = true
            // Run #73's log warned that a DEBUGGABLE build gets no name
            // minification, no optimization and no obfuscation — R8 in
            // name only, hollow against the owner's data-saving order.
            // These artifacts are installed, never debugger-attached,
            // so the debug type ships non-debuggable and R8 runs in
            // full. Name, output path and the fixed signing below are
            // unchanged, so builds still install over each other.
            isDebuggable = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("storeposDebug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    sourceSets {
        getByName("main") {
            // The decoded Thmanyah fonts (see the configuration-time
            // block at the top of this file) join the bundled res.
            res.srcDir(layout.buildDirectory.dir("generated/thmanyahFonts/res"))
            // The decoded Pack C sounds join the same way (1.4-dev.7).
            res.srcDir(layout.buildDirectory.dir("generated/packCSounds/res"))
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")

    // SAF folder access for the automatic backup (v1.10). Declared
    // EXPLICITLY since v1.10.1: nothing in the resolved graph provides
    // androidx.documentfile, so v1.10.0's DocumentFile code had no class
    // to bind to and failed to compile (CI run #27). 1.0.1 is the
    // classic Java API this code was written against (listFiles etc.).
    implementation("androidx.documentfile:documentfile:1.0.1")

    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    // NOTE: no lifecycle-process since v1.9.2 — the lock-on-background
    // observer that used ProcessLifecycleOwner was removed when the owner
    // reversed the lock rule (lock only when the app is CLOSED).

    // Fingerprint unlock (v1.9): the platform biometric prompt. USE_BIOMETRIC
    // is a normal (install-time) permission; no network, no Google services.
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.navigation:navigation-compose:2.7.7")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Background scheduling for the automatic USD exchange-rate refresh
    // (v1.2-dev.2): a 30-minute periodic worker re-runs the hidden-WebView
    // fetcher. 2.9.0 is the current stable WorkManager line compatible
    // with compileSdk 34 / Kotlin 2.0.
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    // Offline barcode scanning (ZXing embedded — no Google services, no network).
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    // Real backdrop blur for the GLASS_PRO theme (v1.7). Pinned to 1.1.1 on
    // purpose: it is the newest Haze 1.x built with Kotlin 2.0.x / Compose 1.7,
    // matching this project's locked toolchain (Kotlin 2.0.20, BOM 2024.09.03);
    // Haze >= 1.2 is built with Kotlin 2.1+ and cannot be read by our compiler.
    // API surface verified against the published AAR before adoption.
    implementation("dev.chrisbanes.haze:haze:1.1.1")
    implementation("dev.chrisbanes.haze:haze-materials:1.1.1")
}
