plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val appVersion: String = providers.gradleProperty("APP_VERSION").get()
// Signier-Schlüssel liegt außerhalb des Repos.
val keystoreFile: String? = providers.gradleProperty("VDTANK_KEYSTORE_FILE").orNull

android {
    namespace = "com.paeffgen.vdtank"
    compileSdk { version = release(37) }
    defaultConfig {
        applicationId = "com.paeffgen.vdtank"
        minSdk = 26
        targetSdk = 37
        versionName = appVersion
        versionCode = appVersion.split(".").map(String::toInt).let { (a, b, c) -> a * 10_000 + b * 100 + c }
    }
    signingConfigs {
        if (keystoreFile != null) create("release") {
            storeFile = file(keystoreFile)
            storePassword = providers.gradleProperty("VDTANK_KEYSTORE_PASSWORD").get()
            keyAlias = "vdtank"
            keyPassword = providers.gradleProperty("VDTANK_KEYSTORE_PASSWORD").get()
        }
    }
    buildTypes { release { signingConfig = signingConfigs.findByName("release") } }
    // Nur die Prozessoren echter Handys, sonst bläht die Texterkennung das Paket auf
    defaultConfig { ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

// Treiber ohne die eine Klasse, die unter Android nicht läuft (Ersatz: src/main/java/org/postgresql/util)
val pgTreiber: Configuration by configurations.creating
val treiberFuerAndroid = tasks.register<Jar>("treiberFuerAndroid") {
    archiveFileName.set("postgresql-android.jar")
    from({ pgTreiber.map { zipTree(it) } })
    exclude("org/postgresql/util/PGPropertyMaxResultBufferParser*.class", "META-INF/versions/**", "META-INF/*.SF", "META-INF/*.RSA")
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    // PostgreSQL-Treiber; die 42.2-Reihe läuft auf Android
    pgTreiber("org.postgresql:postgresql:42.2.29") { isTransitive = false }
    implementation(files(treiberFuerAndroid))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
