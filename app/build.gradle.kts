import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
val signingFile = rootProject.file("signing/keystore.properties")
val releaseKeys = Properties().apply {
    if (signingFile.isFile) signingFile.inputStream().use { load(it) }
}
android {
    namespace = "com.lexicards.app"
    compileSdk = 35
    packaging { jniLibs.useLegacyPackaging = true }
    defaultConfig {
        applicationId = "com.lexicards.app.next"
        minSdk = 26
        targetSdk = 35
        versionCode = 26
        manifestPlaceholders["appLabel"] = "LexiCards New"
        versionName = "0.16.0"
    }
    buildTypes.getByName("debug") {
        applicationIdSuffix = ".sharepreview"
        manifestPlaceholders["appLabel"] = "LexiCards Share"
    }
    // Never use a disposable CI debug certificate for stable installs.
    buildTypes.create("stable") {
        applicationIdSuffix = ".stable"
        manifestPlaceholders["appLabel"] = "LexiCards"
        isDebuggable = false
        signingConfig = null
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Use Maven Central's canonical endpoint instead of the rate-limited repo1 mirror.
            it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
        }
    }
    if (signingFile.isFile) {
        signingConfigs {
            create("release") {
                storeFile = rootProject.file(releaseKeys.getProperty("storeFile"))
                storeType = releaseKeys.getProperty("storeType", "JKS")
                storePassword = releaseKeys.getProperty("storePassword")
                keyAlias = releaseKeys.getProperty("keyAlias")
                keyPassword = releaseKeys.getProperty("keyPassword")
            }
        }
        buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("release") } }
    }
}
dependencies {
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.activity:activity-ktx:1.10.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}


val dictionaryDir = layout.buildDirectory.dir("generated/lexiAssets")
val buildDictionary by tasks.registering(Exec::class) {
    val script = rootProject.file("tools/build_dictionary.py")
    inputs.file(script)
    inputs.file(rootProject.file("tools/sense_pairs.py"))
    inputs.file(rootProject.file("tools/parts.py"))
    outputs.dir(dictionaryDir)
    commandLine("python3", script.absolutePath, dictionaryDir.get().asFile.absolutePath)
}
android.sourceSets.getByName("stable").assets.srcDir(dictionaryDir)
tasks.matching { it.name == "preStableBuild" || it.name == "mergeStableAssets" }.configureEach {
    dependsOn(buildDictionary)
}
