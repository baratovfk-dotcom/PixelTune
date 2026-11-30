plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.baratovfk.pixeltune"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.baratovfk.pixeltune"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("PIXELTUNE_KEYSTORE_PATH") ?: "release.keystore")
            storePassword = System.getenv("PIXELTUNE_STORE_PASSWORD")
            keyAlias = System.getenv("PIXELTUNE_KEY_ALIAS")
            keyPassword = System.getenv("PIXELTUNE_KEY_PASSWORD")
        }
    }
    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }
    buildFeatures { compose = true }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    
    // Media3
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
    
    // Lifecycle
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    
    // 👇 ДОБАВЛЕНО: Jetpack Glance для виджета
    implementation("androidx.glance:glance-appwidget:1.1.1")
    
    // 👇 ДОБАВЛЕНО: Корутины (нужны для обновления виджета из сервиса)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    
    debugImplementation("androidx.compose.ui:ui-tooling")
}