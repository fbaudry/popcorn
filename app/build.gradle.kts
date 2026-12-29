plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

val footballApiKey = providers.environmentVariable("POPCORN_API_FOOTBALL_KEY").orElse("")
val sportsListingsKey = providers.environmentVariable("POPCORN_SPORTS_LISTINGS_KEY").orElse("123")
val sportsPreviewAt = providers.environmentVariable("POPCORN_SPORTS_PREVIEW_AT").orElse("")

val licV3Fields = listOf("LICV3_URL", "ENCRYPTION_KEY_PHP", "ENCRYPTION_IV_PHP")
val licV3Values = providers.fileContents(rootProject.layout.projectDirectory.file(".env.build"))
    .asText.getOrElse("")
    .lineSequence()
    .mapNotNull { line ->
        val name = line.substringBefore('=', "").trim()
        if (name !in licV3Fields) return@mapNotNull null
        val value = line.substringAfter('=').trim()
        name to value.removeSurrounding("\"").removeSurrounding("'")
    }.toMap()

// Only the generated reference belongs in the APK. The source CSVs and tooling stay outside.
val tvResources = layout.buildDirectory.dir("generated/tvResources")
val prepareTvReference = tasks.register<Sync>("prepareTvReference") {
    from(rootProject.file("referentiel-tv/referentiel-tv.json"))
    into(tvResources)
}

// Media3 ships the FFmpeg extension as source only. Keep its JNI and Java code together.
val ffmpegOutput = layout.buildDirectory.dir("generated/ffmpeg")
val buildFfmpeg = tasks.register<Exec>("buildFfmpeg") {
    val script = rootProject.file("scripts/build-ffmpeg.sh")
    val versions = listOf(libs.versions.media3, libs.versions.ffmpeg, libs.versions.ndk, libs.versions.cmake)
        .map { it.get() }
    inputs.file(script)
    inputs.property("versions", versions)
    outputs.dir(ffmpegOutput)
    commandLine("bash", script, androidComponents.sdkComponents.sdkDirectory.get().asFile, ffmpegOutput.get().asFile)
    args(versions)
}
tasks.named("preBuild") { dependsOn(prepareTvReference, buildFfmpeg) }

android {
    namespace = "com.popcorn.live"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.popcorn.live"
        minSdk = 23
        targetSdk = 36
        versionCode = 18
        versionName = "0.1.17"
        buildConfigField("String", "FOOTBALL_API_KEY", footballApiKey.get().asBuildConfigString())
        buildConfigField("String", "SPORTS_LISTINGS_KEY", sportsListingsKey.get().asBuildConfigString())
        buildConfigField("String", "SPORTS_PREVIEW_AT", "\"\"")
        licV3Fields.forEach { name ->
            buildConfigField("String", name, licV3Values[name].orEmpty().asBuildConfigString())
        }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        debug {
            isDebuggable = false
            buildConfigField("String", "SPORTS_PREVIEW_AT", sportsPreviewAt.get().asBuildConfigString())
        }
    }

    compileOptions {
        // Coil's HTTP cache strategy uses java.time on Fire OS 6.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions.unitTests.isIncludeAndroidResources = true
    sourceSets.getByName("main") {
        resources.directories.add(tvResources.get().asFile.path)
        java.directories.add(ffmpegOutput.get().dir("java").asFile.path)
        jniLibs.directories.add(ffmpegOutput.get().dir("jniLibs").asFile.path)
        assets.directories.add(ffmpegOutput.get().dir("assets").asFile.path)
    }
    sourceSets.getByName("androidTest").assets.directories.add("$projectDir/schemas")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    compileOnly(libs.checker.qual)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.tv.material)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.okhttp)
    implementation(libs.jsoup)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.network.cache.control)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    ksp(libs.room.compiler)

    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.room.testing)
}

private fun String.asBuildConfigString(): String =
    "\"" + replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\""
