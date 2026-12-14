import java.io.StringReader
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.devspot"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.devspot"
        // Keep the app installable on commonly used Android versions.
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        val localPropertiesText = providers
            .fileContents(rootProject.layout.projectDirectory.file("local.properties"))
            .asText
            .orElse("")
            .get()
        val localProps = Properties().apply {
            if (localPropertiesText.isNotEmpty()) {
                load(StringReader(localPropertiesText))
            }
        }
        val apiBaseUrl = providers.gradleProperty("devspotApiBaseUrl")
            .orElse(localProps.getProperty("devspotApiBaseUrl") ?: "")
            .get()
            .trim()
            .let { url ->
                when {
                    url.isEmpty() -> ""
                    url.endsWith("/") -> url
                    else -> "$url/"
                }
            }
        buildConfigField(
            "String",
            "API_BASE_URL",
            "\"${apiBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\""
        )
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.11.0")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("org.osmdroid:osmdroid-android:6.1.20")

    // 2. Coroutines (Xử lý bất đồng bộ đa luồng cho Kotlin)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3")

    // 3. Glide (Load ảnh/avatar từ URL siêu tốc)
    implementation("com.github.bumptech.glide:glide:4.16.0")
    annotationProcessor("com.github.bumptech.glide:compiler:4.16.0")

    // 4. ViewModel & LiveData (Chuẩn MVVM của Google)
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.6.2")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.6.2")
}

val devEnvScriptPath = rootProject.file("scripts/prepare-dev-env.ps1").absolutePath
val devEnvRootPath = rootProject.projectDir.absolutePath
val shouldRunDevEnv = providers.gradleProperty("devspotAutoStart")
    .map { it.equals("true", ignoreCase = true) }
    .orElse(false)
    .get() &&
    System.getProperty("os.name").lowercase().contains("windows") &&
    rootProject.file("scripts/prepare-dev-env.ps1").exists()

val prepareDevEnv = tasks.register<Exec>("prepareDevEnv") {
    enabled = shouldRunDevEnv
    outputs.upToDateWhen { false }
    isIgnoreExitValue = true
    commandLine(
        "powershell.exe",
        "-NoProfile",
        "-ExecutionPolicy",
        "Bypass",
        "-File",
        devEnvScriptPath,
        "-ProjectRoot",
        devEnvRootPath
    )
}

tasks.matching { it.name == "preDebugBuild" }.configureEach {
    dependsOn(prepareDevEnv)
}
