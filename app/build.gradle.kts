plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.ereaderjf"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.ereaderjf"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        // Rama experimento/androidx-pdf: el debug se instala como app aparte
        // (com.ereaderjf.pdfx) con sus propios datos, sin tocar la app normal.
        debug {
            applicationIdSuffix = ".pdfx"
            versionNameSuffix = "-pdfx"
        }
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
    }
    // MigrationTestHelper lee los esquemas exportados como assets del test
    // instrumentado para poder crear una base de datos en una versión antigua.
    sourceSets {
        getByName("androidTest") {
            assets.srcDir("$projectDir/schemas")
        }
    }
}

// Room escribe aquí un JSON por versión de la base de datos (app/schemas,
// versionado en git). Sirve para comparar esquemas y para que
// MigrationTestHelper pueda recrear versiones antiguas en los tests.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.room.testing)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.readium.shared)
    implementation(libs.readium.streamer)
    implementation(libs.readium.navigator)
    implementation(libs.readium.adapter.pdfium)
    // Visor que usa el adaptador de Readium por dentro; solo llega en runtime.
    // Se declara para poder usar su API pública (avance suave en PDF). Debe
    // tener la MISMA versión que resuelve el adaptador (ver AGENTS.md).
    implementation(libs.androidpdfviewer)
    // Experimento: visor PDF de Jetpack (minSdk 28). Solo se usa tras comprobar
    // en tiempo de ejecución que el teléfono es compatible (ver AndroidManifest).
    implementation(libs.androidx.pdf.viewer)
    implementation(libs.androidx.pdf.document.service)
    implementation(libs.coil.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.lifecycle.runtime.compose)
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
}