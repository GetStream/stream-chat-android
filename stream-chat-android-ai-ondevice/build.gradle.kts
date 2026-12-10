import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.stream.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "io.getstream.chat.android.ai.ondevice"

    defaultConfig {
        minSdk = libs.versions.aiOnDeviceMinSdk.get().toInt()
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        freeCompilerArgs.addAll(
            listOf(
                "-progressive",
                "-Xconsistent-data-class-copy-visibility",
                "-Xexplicit-api=strict",
            ),
        )
    }
}

dependencies {
    detektPlugins(libs.detekt.formatting)

    // Flow is part of this module's API.
    api(libs.kotlinx.coroutines.core)
    implementation(libs.mlkit.genai.prompt)
    constraints {
        implementation(libs.guava) {
            because("ML Kit GenAI, through kotlinx-coroutines-guava, asks for a Guava affected by GHSA-xxph-c9ww-hj94")
        }
    }

    testImplementation(libs.junit)
}
