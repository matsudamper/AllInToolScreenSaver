plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.kotlinCompose)
    id("com.google.protobuf") version "0.10.1"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0"
}

val ciDebugKeystorePath = System.getenv("DEBUG_KEYSTORE_PATH")
val ciDebugKeystoreFile = ciDebugKeystorePath?.let { file(it) }
val useCiDebugKeystore = ciDebugKeystoreFile != null && ciDebugKeystoreFile.exists()

android {
    namespace = "net.matsudamper.allintoolscreensaver"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()
    compileSdkMinor = libs.versions.androidCompileSdkMinor.get().toInt()

    defaultConfig {
        applicationId = "net.matsudamper.allintoolscreensaver"
        minSdk = 35
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (useCiDebugKeystore) {
            create("debugCi") {
                storeFile = ciDebugKeystoreFile
                storePassword = System.getenv("DEBUG_KEYSTORE_PASSWORD") ?: "android"
                keyAlias = System.getenv("DEBUG_KEY_ALIAS") ?: "androiddebugkey"
                keyPassword = System.getenv("DEBUG_KEY_PASSWORD") ?: "android"
            }
        }
    }

    buildTypes {
        debug {
            if (useCiDebugKeystore) {
                signingConfig = signingConfigs.getByName("debugCi")
            }
        }

        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (useCiDebugKeystore) {
                signingConfig = signingConfigs.getByName("debugCi")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
    }

    packaging {
        resources {
            excludes += "META-INF/LICENSE.md"
            excludes += "META-INF/LICENSE-notice.md"
        }
    }

    testOptions {
        @Suppress("UnstableApiUsage")
        managedDevices {
            allDevices {
                maybeCreate<com.android.build.api.dsl.ManagedVirtualDevice>("pixel9api35").apply {
                    device = "Pixel 9"
                    apiLevel = 35
                    systemImageSource = "aosp"
                }
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

protobuf {
    protoc {
        artifact = "com.google.protobuf:protoc:4.37.1"
    }
    generateProtoTasks {
        all().forEach { task ->
            task.builtins {
                create("java") {
                    option("lite")
                }
                create("kotlin") {
                    option("lite")
                }
            }
        }
    }
}

dependencies {
    implementation(project(":ui"))
    implementation(platform(libs.kotlinxCoroutinesBom))
    implementation(platform(libs.androidxComposeBom))
    implementation(libs.androidxUi)
    implementation(libs.androidxUiGraphics)
    implementation(libs.androidxUiToolingPreview)
    implementation(libs.androidxMaterial3)
    implementation(libs.androidxCoreKtx)
    implementation(libs.androidxLifecycleRuntimeKtx)
    implementation(libs.androidxLifecycleRuntimeCompose)
    implementation(libs.androidxActivityCompose)
    implementation(libs.androidxDocumentfile)
    implementation(libs.androidxExifinterface)
    implementation(libs.androidxLifecycleViewmodelCompose)
    implementation(libs.androidxDatastore)
    implementation(libs.haze)

    implementation(libs.protobufKotlinLite)
    implementation(libs.koinAndroid)
    implementation(libs.koinAndroidxCompose)

    implementation(libs.androidxNavigation3Ui)
    implementation(libs.androidxNavigation3Runtime)
    implementation(libs.androidxLifecycleViewmodelNavigation3)
    implementation(libs.kotlinxSerializationCore)

    implementation(libs.androidxMaterial3AdaptiveNavigation3)

    implementation(libs.mlkitFaceDetection)
    implementation(libs.onnxruntimeAndroid)

    testImplementation(libs.junit4)

    androidTestImplementation(platform(libs.androidxComposeBom))
    androidTestImplementation(libs.androidxJunit)
    androidTestImplementation(libs.androidxEspressoCore)
    androidTestImplementation(libs.androidxUiTestJunit4)
    androidTestImplementation(libs.coroutinesTest)
    androidTestImplementation(libs.koinTest)

    debugImplementation(libs.androidxUiTooling)
    debugImplementation(libs.androidxUiTestManifest)
}
