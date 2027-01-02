plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}
android {
    namespace = "com.acm.app"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.acm.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 100 + (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0)
        versionName = "0.27"
    }
    // Fixed signing key (committed) so every build can be installed over the previous one.
    signingConfigs {
        create("accora") {
            storeFile = file("accora.jks")
            storePassword = "accora123"
            keyAlias = "accora"
            keyPassword = "accora123"
        }
    }
    buildTypes {
        debug { signingConfig = signingConfigs.getByName("accora") }
        release {
            signingConfig = signingConfigs.getByName("accora")
            isMinifyEnabled = false
        }
    }
    lint { checkReleaseBuilds = false; abortOnError = false }
    // logo packs are already compressed and are read by offset
    androidResources { noCompress += "bin" }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("sh.calvin.reorderable:reorderable:2.4.0")
    ksp("androidx.room:room-compiler:2.6.1")
}
