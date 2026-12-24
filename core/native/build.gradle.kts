import org.gradle.api.tasks.Exec

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.pranavplayer.core.nativebridge"
    compileSdk = 36
    ndkVersion = "27.2.12479018"

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

val rustDir = rootProject.file("rust/video_core")
val jniLibsOutDir = layout.projectDirectory.dir("src/main/jniLibs")
val skipRustBuild = providers.gradleProperty("skipRustBuild").map { it.toBoolean() }.orElse(false)

val buildRustNativeLibs by tasks.registering(Exec::class) {
    group = "rust"
    description = "Compiles rust/video_core for arm64-v8a, armeabi-v7a, and x86_64 via cargo-ndk."
    workingDir = rustDir
    onlyIf { !skipRustBuild.get() }

    inputs.dir(rustDir.resolve("src"))
    inputs.file(rustDir.resolve("Cargo.toml"))
    inputs.file(rustDir.resolve(".cargo/config.toml"))
    outputs.dir(jniLibsOutDir)

    commandLine(
        "cargo", "ndk",
        "-t", "arm64-v8a",
        "-t", "armeabi-v7a",
        "-t", "x86_64",
        "-o", jniLibsOutDir.asFile.absolutePath,
        "build", "--release"
    )
}

tasks.named("preBuild") {
    dependsOn(buildRustNativeLibs)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.media3.exoplayer)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
