plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.example.kilo.playbackrecovery"
    compileSdk { version = release(37) }
    defaultConfig { minSdk = 24 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation("androidx.media3:media3-common:1.11.2")
    implementation(project(":buffermanager"))
    implementation(project(":networkmonitor"))
    implementation(project(":playbackcache"))
}
