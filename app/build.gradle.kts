import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

composeCompiler {
    // Skip re-running a composable when its inputs are the same objects as last time, even
    // for types Compose cannot prove immutable (lists of games). Less work per frame.
    enableStrongSkippingMode = true
}

android {
    namespace = "com.glyph.launcher"
    compileSdk = 35

    // ⬇️ Disable splits to fix "AAB Crash" (Force Universal install)
    bundle {
        language { enableSplit = false }
        density { enableSplit = false }
        abi { enableSplit = false }
    }

    defaultConfig {
        applicationId = "com.glyph.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "1.0.6"

        // GitHub repository ("owner/name") whose releases the in-app updater installs.
        buildConfigField("String", "UPDATE_REPO", "\"Supermedo/RomVeil\"")

        // Scraper API keys — set in Settings or leave empty
        buildConfigField("String", "THEGAMESDB_API_KEY", "\"\"")
        buildConfigField("String", "RAWG_API_KEY", "\"\"")
        buildConfigField("String", "MOBYGAMES_API_KEY", "\"\"")

        // Twitch (Retrosm) — from local.properties so client ID/secret are never committed. Settings shows "Default" only (no keys shown).
        // Add to local.properties: twitch.client.id=your_id  and  twitch.client.secret=your_secret
        val localProperties = Properties()
        rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { localProperties.load(it) }
        // Values may be written with or without surrounding quotes in local.properties.
        fun localProp(key: String): String =
            (localProperties.getProperty(key) ?: "").trim().removeSurrounding("\"").replace("\"", "\\\"")
        val twitchClientId = localProp("twitch.client.id")
        val twitchClientSecret = localProp("twitch.client.secret")
        val ssDevId = localProp("screenscraper.dev.id")
        val ssDevPass = localProp("screenscraper.dev.password")

        buildConfigField("String", "TWITCH_CLIENT_ID", "\"$twitchClientId\"")
        buildConfigField("String", "TWITCH_CLIENT_SECRET", "\"$twitchClientSecret\"")
        buildConfigField("String", "SCREEN_SCRAPER_DEV_ID", "\"$ssDevId\"")
        buildConfigField("String", "SCREEN_SCRAPER_DEV_PASSWORD", "\"$ssDevPass\"")
    }

    signingConfigs {
        create("release") {
            val keystoreConfigFile = rootProject.file("keystore.properties")
            if (keystoreConfigFile.exists()) {
                val keyProps = Properties()
                keyProps.load(keystoreConfigFile.inputStream())
                keyAlias = keyProps.getProperty("keyAlias")
                keyPassword = keyProps.getProperty("keyPassword")
                storeFile = keyProps.getProperty("storeFile")?.let { file(it) }
                storePassword = keyProps.getProperty("storePassword")
            }
        }
    }

    buildTypes {
        release {
            // Only sign with the release key when keystore.properties exists; otherwise the
            // build would fail with a null storeFile. Unsigned release APKs can be signed later.
            if (rootProject.file("keystore.properties").exists()) {
                signingConfig = signingConfigs.getByName("release")
            }

            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
        buildConfig = true
    }

    lint {
        abortOnError = false
    }

    testOptions {
        unitTests {
            // Robolectric needs the merged resources to draw Compose screens.
            isIncludeAndroidResources = true
            // Screenshot renders only run when asked for:
            //   ./gradlew testDebugUnitTest -Pscreenshots=<output folder>
            val screenshotsDir = providers.gradleProperty("screenshots").orNull
            all { test ->
                if (screenshotsDir != null) {
                    test.systemProperty("romveil.screenshots", screenshotsDir)
                    test.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                }
            }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.datastore.preferences)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.ui.tooling)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    implementation(libs.hilt.navigation.compose)

    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)

    // Image
    implementation(libs.coil.compose)
    implementation(libs.androidx.palette)

    // Serialization
    implementation(libs.kotlinx.serialization.json)

    // Tests
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.test.manifest)
}
