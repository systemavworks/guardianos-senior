plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "es.guardianos.senior"
    compileSdk = 35

    defaultConfig {
        applicationId = "es.guardianos.senior"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        vectorDrawables.useSupportLibrary = true
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-dev"
        }
    }

    sourceSets {
        // Los tests de instrumentacion leen los esquemas exportados para comprobar las migraciones.
        getByName("androidTest").assets.srcDir("${project.projectDir}/schemas")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        // La deuda que ya habia (permisos de ubicacion, atributos de tema por encima de minSdk y
        // features de telefonia) queda congelada aqui para que el CI pueda nacer verde. Cualquier
        // error NUEVO sigue rompiendo el build; los 9 congelados se pagan en los PR de UX y de
        // tecnica.
        baseline = file("lint-baseline.xml")
    }
}

// Room escribe aqui el esquema JSON de cada version de la base de datos. Se versiona en el repo para
// poder escribir migraciones a mano y comprobarlas con MigrationTestHelper.
ksp {
    arg("room.schemaLocation", "${project.projectDir}/schemas")
}

dependencies {
    // Reglas puras compartidas (PIN, firmas, orden de botones) con tests de JVM.
    implementation(project(":core"))

    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.navigation:navigation-compose:2.8.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    
    // Accesos rápidos
    implementation("androidx.core:core-splashscreen:1.0.0")
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    // Carga de imágenes
    implementation("io.coil-kt:coil-compose:2.7.0")
    
    // Camara con lupa (CÁMARA): vista previa, zoom por botones y linterna.
    val camerax = "1.4.0"
    implementation("androidx.camera:camera-core:$camerax")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    // La pantalla de emergencia es lo unico que el mayor tiene que saber usar: se prueba con Compose
    // en el emulador, no a ojo. ui-test-manifest aporta la actividad vacia que monta el contenido.
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.10.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
