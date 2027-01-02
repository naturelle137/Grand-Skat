import java.util.Properties
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Release signing lives outside the repository, see AGENTS.md.
val signingFile = file(
    System.getenv("GRANDSKAT_SIGNING_PROPERTIES")
        ?: "${System.getProperty("user.home")}/Android/keystores/grand-skat.properties",
)
val signing = Properties().apply { if (signingFile.exists()) signingFile.inputStream().use(::load) }

// `-Pgrandskat.abis=x86_64` builds for an emulator only.
val chosenAbis = providers.gradleProperty("grandskat.abis").orNull?.split(',')
val releaseAbis = chosenAbis ?: listOf("arm64-v8a", "armeabi-v7a")
val debugAbis = chosenAbis ?: (releaseAbis + "x86_64")

android {
    namespace = "io.github.naturelle137.grandskat"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "io.github.naturelle137.grandskat"
        minSdk = 26
        targetSdk = 37
        versionCode = 5
        versionName = "0.4.0"
    }

    signingConfigs {
        if (signingFile.exists()) {
            create("release") {
                storeFile = signingFile.resolveSibling(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            ndk.abiFilters += debugAbis
        }
        release {
            // Without it libraries of AndroidX would claim support for x86.
            ndk.abiFilters += releaseAbis
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    androidResources {
        localeFilters += listOf("de", "en")
        // Already compressed; the engine gets the model as one byte array.
        noCompress += listOf("webp")
    }

    packaging {
        // Stored compressed: a third of the download, one copy on old devices.
        jniLibs.useLegacyPackaging = true
    }

    dependenciesInfo {
        includeInApk = false
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

/** Cross-compiles the Rust engine for some ABIs, see engine/build-android.sh. */
@CacheableTask
abstract class BuildEngine @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Input
    abstract val abis: ListProperty<String>

    @get:Input
    abstract val profile: Property<String>

    @get:Input
    abstract val ndkVersion: Property<String>

    @get:Internal
    abstract val script: RegularFileProperty

    @get:Internal
    abstract val ndk: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun build() {
        exec.exec {
            environment("ANDROID_NDK_HOME", ndk.get().asFile.path)
            commandLine(
                listOf(script.get().asFile.path, output.get().asFile.path, profile.get()) + abis.get(),
            )
        }
    }
}

androidComponents {
    onVariants { variant ->
        val release = variant.buildType == "release"
        val name = variant.name.replaceFirstChar(Char::uppercase)
        val task = tasks.register<BuildEngine>("build${name}Engine") {
            val engine = rootProject.layout.projectDirectory.dir("engine")
            sources.from(
                engine.dir("src"),
                engine.file("Cargo.toml"),
                engine.file("Cargo.lock"),
                engine.file("build-android.sh"),
                engine.file("rust-toolchain.toml"),
            )
            script = engine.file("build-android.sh")
            abis = if (release) releaseAbis else debugAbis
            profile = if (release) "release" else "fast"
            ndkVersion = android.ndkVersion
            ndk = sdkComponents.ndkDirectory
        }
        variant.sources.jniLibs?.addGeneratedSourceDirectory(task, BuildEngine::output)
    }
}

// AdpcmTest and LinesTest read the finished recordings.
tasks.withType<Test>().configureEach {
    inputs.files("src/main/assets/sounds", "src/main/assets/voices").withPathSensitivity(PathSensitivity.RELATIVE)
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.runtime)
    implementation(libs.serialization.json)
    testImplementation(libs.junit)
}
