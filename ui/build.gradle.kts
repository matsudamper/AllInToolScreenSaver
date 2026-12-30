plugins {
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.kotlinCompose)
    id("com.android.library")
}

android {
    namespace = "net.matsudamper.allintoolscreensaver.ui"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()
    compileSdkMinor = libs.versions.androidCompileSdkMinor.get().toInt()

    defaultConfig {
        minSdk = 35
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform(libs.androidxComposeBom))
    implementation(libs.androidxUi)
    implementation(libs.androidxUiGraphics)
    implementation(libs.androidxUiToolingPreview)
    implementation(libs.androidxMaterial3)
    implementation(libs.androidxMaterialIconsExtended)
    implementation(libs.androidxFoundationPager)
    implementation(libs.androidxActivityCompose)
    implementation(libs.androidxLifecycleViewmodelCompose)
    implementation(libs.androidxLifecycleRuntimeCompose)
    implementation(libs.androidxNavigation3Ui)
    implementation(libs.androidxNavigation3Runtime)
    implementation(libs.androidxLifecycleViewmodelNavigation3)
    implementation(libs.androidxMaterial3AdaptiveNavigation3)
    implementation(libs.coilCompose)
    implementation(libs.haze)
    implementation(libs.hazeBlur)

    debugImplementation(libs.androidxUiTooling)
    debugImplementation(libs.androidxUiTestManifest)
}
