plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.example.b2b"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.example.b2b"
        minSdk = 26
        targetSdk = 36
        versionCode = 21
        versionName = "1.1.1"
        // Bản dogfood trên server giả cài SONG SONG bản production (không xoá phiên đăng nhập production): -PappIdSuffix=.mock (vòng 8).
        providers.gradleProperty("appIdSuffix").orNull?.let { applicationIdSuffix = it }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // Keystore ngoài repo, truyền qua -PreleaseStoreFile… từ `make deploy` (vòng 7).
    val storeFilePath = providers.gradleProperty("releaseStoreFile").orNull
    signingConfigs {
        if (storeFilePath != null) {
            create("release") {
                storeFile = file(storeFilePath)
                storePassword = providers.gradleProperty("releaseStorePassword").orNull
                keyAlias = providers.gradleProperty("releaseKeyAlias").orNull
                keyPassword = providers.gradleProperty("releaseKeyPassword").orNull
            }
        }
    }
    buildTypes {
        release {
            // R8 cho bản phát hành (chuẩn bị Google Play, DECISIONS 2026-10-18); keep rule chỉ thêm cho chỗ vỡ thật.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (storeFilePath != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint {
        warningsAsErrors = false
        abortOnError = true
        checkDependencies = true
        // Phiên bản chốt ở TECHSTACK §4; tra bản mới cần mạng và làm lint chậm hàng chục phút.
        disable += setOf("NewerVersionAvailable", "GradleDependency", "AndroidGradlePluginVersion")
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:network"))
    implementation(project(":core:auth"))
    implementation(project(":core:designsystem"))
    implementation(project(":feature:home"))
    implementation(project(":feature:flightsearch"))
    implementation(project(":feature:flightinfo"))
    implementation(project(":feature:booking"))
    implementation(project(":feature:payment"))
    implementation(project(":feature:ticket"))
    implementation(project(":feature:order"))
    implementation(project(":feature:customer"))
    implementation(project(":feature:finance"))
    implementation(project(":feature:paymentconfig"))
    implementation(project(":feature:accountadmin"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:docs"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.timber)
    ksp(libs.hilt.compiler)
    debugImplementation(libs.compose.ui.test.manifest)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
}
