import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeCompile

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.jetbrainsCompose)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.jetbrains.kotlin.serialization)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.google.services)
}

kotlin {
    androidTarget {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
        }
        androidInstrumentedTest.dependencies {
            implementation("androidx.compose.ui:ui-test-junit4:1.9.0")
            implementation("androidx.test:runner:1.7.0")
            implementation("androidx.test.espresso:espresso-core:3.7.0")
        }
        androidMain.dependencies {
            implementation("com.google.android.play:review:2.0.2")
            implementation("com.google.android.play:app-update:2.1.0")
            implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
            implementation(libs.androidx.camera.camera2)
            implementation(libs.androidx.camera.lifecycle)
            implementation(libs.androidx.camera.view)
            implementation(libs.mlkit.`object`.detection)
            implementation(libs.mlkit.image.labeling)
            implementation("androidx.credentials:credentials:1.3.0")
            implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
            implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
            implementation(compose.preview)
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.splashscreen)
            implementation(libs.koin.android)
            implementation(libs.koin.androidx.compose)
            implementation(libs.ktor.client.okhttp)
            implementation(project.dependencies.platform(libs.firebase.bom))
            implementation(libs.firebase.firestore)
            implementation(libs.firebase.analytics)
            implementation(libs.firebase.auth)
            implementation(libs.firebase.messaging)
            implementation(libs.firebase.storage.ktx)
            implementation(libs.firebase.appcheck.playintegrity)
        }
        
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.jetbrains.compose.navigation)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.bundles.ktor)
            implementation(libs.bundles.coil)
            implementation(libs.qrose)
            implementation(libs.maplibre.compose)
        }
        
        iosMain.dependencies {
            implementation(libs.firebase.gitlive.auth)
            implementation(libs.firebase.gitlive.firestore)
            implementation(libs.firebase.gitlive.storage)
        }
        nativeMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
    }
}

val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("keystore.properties")
val hasReleaseSigning = keystorePropertiesFile.exists()

if (hasReleaseSigning) {
    keystoreProperties.load(keystorePropertiesFile.inputStream())
}

android {
    namespace = "com.good4"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        applicationId = "com.good4"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = providers.gradleProperty("good4.versionCode")
            .map { it.toInt() }
            .orElse(29)
            .get()
        versionName = providers.gradleProperty("good4.versionName")
            .orElse("1.3.1")
            .get()
    }

    flavorDimensions += "env"
    productFlavors {
        create("staging") {
            dimension = "env"
            applicationIdSuffix = ".test"
            buildConfigField("boolean", "USE_FIREBASE_EMULATORS", providers.gradleProperty("good4.useFirebaseEmulators").orElse("true").get())
            buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"${providers.gradleProperty("good4.firebaseEmulatorHost").orElse("10.0.2.2").get()}\"")
            versionNameSuffix = "-test"
            buildConfigField("boolean", "EMAIL_VERIFICATION_REQUIRED", "true")
            buildConfigField("String", "FIREBASE_ENVIRONMENT", "\"good4tr-test\"")
        }
        create("prod") {
            dimension = "env"
            buildConfigField("boolean", "USE_FIREBASE_EMULATORS", "false")
            buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"10.0.2.2\"")
            buildConfigField("boolean", "EMAIL_VERIFICATION_REQUIRED", "true")
            buildConfigField("String", "FIREBASE_ENVIRONMENT", "\"good4tr-v2\"")
        }
    }

    signingConfigs {
        // Shared debug key: its SHA-1 is registered in Firebase, so Google sign-in works in
        // debug builds on every developer machine. Not a release key; safe to keep in the repo.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            if (hasReleaseSigning) {
                storeFile = rootProject.file(keystoreProperties["storeFile"] as String)
                storePassword = keystoreProperties["storePassword"] as String
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
            }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        getByName("debug") {
            buildConfigField("boolean", "SIMULATE_APP_UPDATE",
                providers.gradleProperty("good4.simulateAppUpdate").orElse("true").get())
        }
        getByName("release") {
            buildConfigField("boolean", "SIMULATE_APP_UPDATE", "false")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    debugImplementation(compose.uiTooling)
    debugImplementation(libs.firebase.appcheck.debug)
    "prodImplementation"(platform(libs.firebase.bom))
}

composeCompiler {
    stabilityConfigurationFiles.add(project.layout.projectDirectory.file("compose_compiler_config.conf"))
}

// A persisted SDK opt-in must not enable collection in emulator or production debug builds.
androidComponents {
    onVariants { variant ->
        val staging = variant.productFlavors.any { it.second == "staging" }
        val emulator = staging && variant.buildType == "debug" &&
            providers.gradleProperty("good4.useFirebaseEmulators").orElse("true").get().toBoolean()
        variant.manifestPlaceholders.put("analyticsDeactivated", (emulator || (!staging && variant.buildType == "debug")).toString())
    }
}

// String record offsets are compiled into native code. Track the records too,
// so a changed resource file cannot be paired with a cached native compilation.
val composeStringRecords = layout.buildDirectory.dir("generated/compose/resourceGenerator/preparedResources")
tasks.withType<KotlinNativeCompile>().configureEach {
    if (name.startsWith("compileKotlin")) {
        inputs.files(composeStringRecords.map { fileTree(it).include("**/*.cvr") })
            .withPropertyName("composeStringRecords")
            .withPathSensitivity(PathSensitivity.RELATIVE)
    }
}
