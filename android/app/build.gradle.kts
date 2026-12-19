// VoiceMaude — module applicatif.
// Versions Compose/BOM alignées sur Androcord (gradle/libs.versions.toml vérifié
// le 09/12/2026 : compose-bom 2026.06.01, material3 1.5.0-alpha14,
// material-icons 1.7.8, navigation-compose 2.9.8, activity-compose 1.13.0,
// splashscreen 1.2.0, coroutines 1.11.0, kotlin 2.3.21, shizuku 13.1.5).
// EXCEPTION 09/12/2026 : core-ktx 1.18.0 et lifecycle 2.10.0 au lieu de
// 1.19.0 / 2.11.0 — ces dernieres exigent compileSdk 37, et la plateforme
// android-37 n'existe pas sur le runner (que android-37.0/37.1/37.2).
// compileSdk 36 / targetSdk 36, AGP 9.4.1, Gradle 9.6.1.
// Moteur natif : bloc externalNativeBuild/CMake repris tel quel de l'amont.

plugins {
    id("com.android.application") version "9.4.1"
    // AGP 9.0+ integre Kotlin : le plugin org.jetbrains.kotlin.android
    // est interdit (run 48414839493). Seul le plugin compose reste.
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21"
}

android {
    namespace = "com.joynix28.voicemaude"
    compileSdk = 36
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "com.joynix28.voicemaude"
        minSdk = 26
        targetSdk = 36
        versionCode = 20
        versionName = "2.0.0"
        ndk {
            abiFilters += "arm64-v8a"
        }
        // Chemins des dépendances natives, fournis par -P au build (amont).
        // Valeurs vides = build natif en échec explicite, jamais silencieux.
        externalNativeBuild {
            cmake {
                arguments(
                    "-DPOCKETFFT_ROOT=${providers.gradleProperty("pocketfftRoot").getOrElse("")}",
                    "-DRNNOISE_ROOT=${providers.gradleProperty("rnnoiseRoot").getOrElse("")}",
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                )
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true // Fichiers AIDL amont (IVirtualMicRoute) conservés.
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        jvmToolchain(17)
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            freeCompilerArgs.addAll(
                "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
                "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            )
        }
    }
}

dependencies {
    // AndroidX core
    implementation("androidx.core:core-ktx:1.18.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.navigation:navigation-compose:2.9.8")

    // Compose — BOM en verrouille les versions ; material3 épinglé hors BOM
    // (la BOM 2026.06.01 contraint encore material3 à 1.4.0, qui n'expose pas
    // la surface Expressive en public — cf. commentaire du catalogue Androcord).
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3:1.5.0-alpha14")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.graphics:graphics-shapes:1.0.1")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.runtime:runtime")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // XML : le thème de lancement (Theme.VoiceMaude) hérite de
    // Theme.Material3.DayNight.NoActionBar — fourni par Material Components,
    // pas par Compose. Sans cette dépendance AAPT échoue au link
    // (« resource style/Theme.Material3.DayNight.NoActionBar not found »).
    implementation("com.google.android.material:material:1.14.0")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // Tests unitaires JVM (packs de voix, breath gate) : org.json est
    // stubbé dans l'android.jar des tests locaux.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")

    // Shizuku — liaison privilégiée du micro virtuel (amont, version conservée).
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}
