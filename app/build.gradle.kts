plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.roborazzi)
}

android {
  namespace = "com.cboyxd.gitlab"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.cboyxd.gitlab"
    minSdk = 24
    targetSdk = 36
    versionCode = 8
    versionName = "1.6.1"
    // The launcher label; the debug build type replaces it.
    manifestPlaceholders["appLabel"] = "@string/app_name"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    // The GitHub build may ask Android directly to stop optimizing the app's battery use. A
    // future Google Play flavor sets this to false (Play restricts that request) and removes the
    // REQUEST_IGNORE_BATTERY_OPTIMIZATIONS permission; see docs/notifications.md.
    buildConfigField("boolean", "REQUEST_BATTERY_EXEMPTION", "true")
  }

  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // A separate app, "GitLab (debug)" (com.cboyxd.gitlab.debug): it installs beside a release
      // install and never takes its place or blocks its next update. See docs/releases.md.
      applicationIdSuffix = ".debug"
      versionNameSuffix = "-debug"
      manifestPlaceholders["appLabel"] = "GitLab (debug)"
      // Keep local installs updateable; clean checkouts use Android's generated debug key.
      signingConfig = signingConfigs.getByName(
        if (rootProject.file("debug.keystore").isFile) "debugConfig" else "debug"
      )
    }
    // CI only (.github/workflows/ci.yml, job minified-smoke): the release build's R8 and resource
    // shrinking and rules, with a throwaway debug signature and its own application ID, so the
    // hosted emulator can run the minified app. Release signing and packaging are unchanged.
    create("smoke") {
      initWith(getByName("release"))
      applicationIdSuffix = ".smoke"
      versionNameSuffix = "-smoke"
      manifestPlaceholders["appLabel"] = "GitLab (smoke)"
      signingConfig = signingConfigs.getByName("debug")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        it.maxHeapSize = "2g"
        if (System.getenv("GITHUB_ACTIONS") == "true") it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.biometric)
  implementation(libs.androidx.browser)
  implementation(libs.androidsvg)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.coil.compose)
  implementation(libs.coil.svg)
  implementation(libs.jetbrains.markdown)
  implementation(libs.highlights)
  implementation(libs.converter.moshi)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi)
  implementation(libs.okhttp)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation("com.squareup.okhttp3:mockwebserver:${libs.versions.okhttp.get()}")
  testImplementation("com.squareup.okhttp3:okhttp-tls:${libs.versions.okhttp.get()}")
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.roborazzi.junit.rule)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  androidTestImplementation(libs.androidx.uiautomator)
  androidTestImplementation("com.squareup.okhttp3:mockwebserver:${libs.versions.okhttp.get()}")
  androidTestImplementation("com.squareup.okhttp3:okhttp-tls:${libs.versions.okhttp.get()}")
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.moshi.kotlin.codegen)
}
