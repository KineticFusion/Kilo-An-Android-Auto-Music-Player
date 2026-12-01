plugins { alias(libs.plugins.android.library) }

android {
    namespace = "com.example.kilo.mood"
    compileSdk { version = release(37) }
    defaultConfig { minSdk = 24 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    api(project(":core-companion"))
    api(project(":audioanalysis"))
    api(project(":core-streaming"))
    api(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.coroutines.android)
    api(libs.timber)
}
