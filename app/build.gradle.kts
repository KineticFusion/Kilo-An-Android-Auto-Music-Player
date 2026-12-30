plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.example.kilo"
    compileSdk {
        version = release(37)
    }

    buildFeatures {
        prefab = true
    }

    defaultConfig {
        applicationId = "com.example.kilo"
        minSdk = 24
        targetSdk = 37
        versionCode = 392
        versionName = "3.9.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndkVersion = "27.0.12077973"

        // NDK Configuration
        externalNativeBuild {
            cmake {
                cppFlags.add("-std=c++20")
                cppFlags.add("-fexceptions")
                cppFlags.add("-frtti")
                cppFlags.add("-O3")
                cppFlags.add("-ffast-math")
                // 16KB page alignment for Android 15+ (NDK r27 requires explicit linker flag)
                cppFlags.add("-Wl,-z,max-page-size=16384")
                arguments.add("-DANDROID_STL=c++_shared")
            }
        }
    }

    // Per-ABI Split APKs: cuts typical download footprint ~40-50% (arm64-v8a & armeabi-v7a + universal)
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    buildTypes {
        release {
            // Keep the signing identity used by the published 1.5.5 APK so
            // local release builds can update existing KILO installations.
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    externalNativeBuild {
        cmake {
            path("src/main/cpp/CMakeLists.txt")
        }
    }

    // Store native .so libraries uncompressed and 16 KB page-aligned for Android 15+ devices
    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += setOf(
                "org/sqlite/native/**",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "DebugProbesKt.bin"
            )
        }
    }
}

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters.find { it.filterType == com.android.build.api.variant.FilterConfiguration.FilterType.ABI }?.identifier ?: "universal"
            output.outputFileName.set("Kilo-${output.versionName.get()}-${abi}.apk")
        }
    }

    // Note: shredded, unused com.example.kilo.uinavigation2 / ui.theme2 packages
    // are intentionally not part of the app module.
}


    dependencies {
        implementation(platform(libs.androidx.compose.bom))
        implementation(libs.androidx.navigation.compose)
        implementation(libs.androidx.activity.compose)
        implementation(libs.androidx.compose.material3)
        implementation(libs.androidx.compose.ui)
        implementation(libs.androidx.compose.ui.graphics)
        implementation(libs.androidx.compose.ui.tooling.preview)
        implementation(libs.androidx.core.ktx)
        implementation(libs.kotlinx.serialization.json)
        implementation("androidx.appcompat:appcompat:1.7.0")
        implementation(project(":core-streaming"))
        implementation(project(":core-profile"))
        implementation(project(":core-mood"))
        implementation(project(":core-search"))
        implementation(project(":core-ui"))
        implementation(project(":core-androidauto"))
        implementation(project(":core-companion"))
        implementation(project(":core-journeys"))
        implementation(project(":core-sounddna"))
        implementation(project(":core-discoveryradar"))
        implementation(project(":core-timemachine"))
        implementation(project(":core-updates"))
        implementation(project(":core:observability"))
        implementation(project(":playback:prepared"))
        implementation(project(":playback:source"))
        implementation(project(":playback:warmup"))
        implementation(project(":playback:predictor"))
        implementation(project(":playback:stability"))
        implementation(project(":playback:cache"))
        implementation(project(":androidauto:performance"))
        implementation(project(":audioanalysis"))
        implementation(project(":djmode"))
        implementation(project(":songrecognition"))
        implementation(project(":casting"))
        implementation(project(":playbackcache"))
        implementation(project(":buffermanager"))
        implementation(project(":sourceprefetch"))
        implementation(project(":networkmonitor"))
        implementation(project(":playbackrecovery"))
        implementation(project(":playbackoptimization"))
        implementation(project(":karaoke"))
        implementation(libs.androidx.lifecycle.runtime.ktx)
        implementation(libs.androidx.room.runtime)
        implementation(libs.kotlinx.coroutines.core)
        implementation(libs.kotlinx.coroutines.android)
        implementation(libs.timber)
        implementation(libs.androidx.work.runtime)
implementation(libs.androidx.work.runtime.ktx)

    configurations.configureEach {
        exclude(group = "com.intellij", module = "annotations")
    }
        ksp(libs.androidx.room.compiler)
        testImplementation(libs.junit)
        androidTestImplementation(platform(libs.androidx.compose.bom))
        androidTestImplementation(libs.androidx.compose.ui.test.junit4)
        androidTestImplementation(libs.androidx.espresso.core)
        androidTestImplementation(libs.androidx.junit)
        debugImplementation(libs.androidx.compose.ui.test.manifest)
        debugImplementation(libs.androidx.compose.ui.tooling)

        // Additional libraries needed for VYBE / ExoPlayer / Coil / Icons
        implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.5")
        implementation("androidx.datastore:datastore-preferences:1.1.1")
        implementation("androidx.compose.material:material-icons-extended")
        implementation("androidx.webkit:webkit:1.14.0")
        implementation("androidx.browser:browser:1.7.0")
        implementation("androidx.media3:media3-exoplayer:1.11.2")
        implementation("androidx.media3:media3-exoplayer-hls:1.11.2")
        implementation("androidx.media3:media3-exoplayer-dash:1.11.2")
        implementation("androidx.media3:media3-common:1.11.2")
        implementation("androidx.media3:media3-datasource:1.11.2")
        implementation("androidx.media3:media3-datasource-okhttp:1.11.2")
        implementation("androidx.media3:media3-session:1.11.2")
        implementation("androidx.media3:media3-ui:1.11.2")
        implementation("io.coil-kt:coil-compose:2.7.0")
        implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.26.5")
        implementation("com.google.mlkit:translate:17.0.3")
        implementation("com.google.mlkit:language-id:17.0.6")
        implementation(libs.onnxruntime.android)
        // Oboe 1.11.2 for low-latency audio output (native MixBus engine, 16KB ELF aligned)
        implementation(libs.oboe)
    }
