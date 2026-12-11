plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firefox's translator engine (mozilla/translations inference/, v0.6.0; scripts/fetch-deps.sh pins the commit).
val bergamotSrc = rootProject.file("third_party/translations/inference").absolutePath

android {
    namespace = "com.markin.tirgum"
    compileSdk = 36
    ndkVersion = "28.2.13676358"

    buildFeatures {
        aidl = true
        compose = true
    }

    defaultConfig {
        // Forkgram binds to the package of Offline Translator (F-Droid): this app takes its place.
        applicationId = "dev.davidv.translator"
        minSdk = 33
        targetSdk = 36
        // Above F-Droid's Offline Translator (322), so its client does not offer that app over this one.
        versionCode = 10013
        versionName = "1.0.12"
        ndk { abiFilters += listOf("arm64-v8a") }
        externalNativeBuild {
            cmake {
                arguments += listOf("-DCMAKE_BUILD_TYPE=Release", "-DBERGAMOT_SRC=$bergamotSrc")
                cppFlags += "-O3"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // For one phone: signed with the debug key (~/.android/debug.keystore) so adb can install it.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    externalNativeBuild {
        cmake {
            path("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // HostTranslateTest: -Phost.lib=<dir of scripts/host_jni.sh> -Phost.models=<dir with heen/ and enru/> -Phost.texts=<dir with the news texts>
        unitTests.all { test ->
            project.findProperty("host.models")?.let { test.systemProperty("host.models", it) }
            project.findProperty("host.texts")?.let { test.systemProperty("host.texts", it) }
            project.findProperty("host.lib")?.let {
                test.systemProperty("java.library.path", it)
                // the engine sets its own signal handlers over Java's; libjsig chains them
                val jsig = "${System.getProperty("java.home")}/lib/libjsig"
                if (System.getProperty("os.name").startsWith("Mac")) test.environment("DYLD_INSERT_LIBRARIES", "$jsig.dylib")
                else test.environment("LD_PRELOAD", "$jsig.so")
                test.jvmArgs("-Dstdout.encoding=UTF-8")
            }
            test.outputs.upToDateWhen { false }
            test.testLogging { showStandardStreams = true }
        }
    }

    lint { checkReleaseBuilds = false }

    packaging { jniLibs { useLegacyPackaging = true } }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.12.4")
    testImplementation("junit:junit:4.13.2")
}
