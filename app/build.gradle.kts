import java.net.HttpURLConnection
import java.net.URL

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.kapt")
}

android {
    namespace = "ir.carprice.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "ir.automa.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 14
        versionName = "0.1.14"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            if (providers.gradleProperty("sideBySide").orNull == "true") {
                applicationIdSuffix = ".preview"
            }
        }
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }

    // Font binaries are not committed. Gradle downloads the OFL-licensed Vazir at build time.
    sourceSets.getByName("main").res.srcDir(layout.buildDirectory.dir("generated/vazir/res"))
}

val fontsDir = layout.buildDirectory.dir("generated/vazir/res/font")
val prepareVazirFonts = tasks.register("prepareVazirFonts") {
    outputs.dir(fontsDir)
    doLast {
        val dir = fontsDir.get().asFile
        dir.mkdirs()
        listOf("Regular", "Medium", "Bold").forEach { weight ->
            val target = dir.resolve("vazir_${weight.lowercase()}.ttf")
            if (target.exists() && target.length() > 1_000) return@forEach
            val url = URL("https://raw.githubusercontent.com/Ariodaad/vazir-font/f5ff585f177b9af396bcc8e53b56c700717a5628/dist/Vazir-$weight.ttf")
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            try {
                require(connection.responseCode == 200) { "Vazir download failed: ${connection.responseCode}" }
                connection.inputStream.use { input -> target.outputStream().use { input.copyTo(it) } }
                require(target.length() > 1_000) { "Font file unexpectedly small" }
            } finally {
                connection.disconnect()
            }
        }
    }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(prepareVazirFonts) }

// Every Gradle JVM test is provider-offline, even if the shell exports live-test flags.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    environment("CARPRICE_OFFLINE_TESTS", "1")
    environment("CARPRICE_LIVE_TESTS", "0")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.04.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.room:room-runtime:2.7.1")
    implementation("androidx.room:room-ktx:2.7.1")
    kapt("androidx.room:room-compiler:2.7.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
