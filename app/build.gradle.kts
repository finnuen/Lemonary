import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
}

val versionProps = Properties().apply {
  val file = rootProject.file("version.properties")
  if (file.exists()) file.inputStream().use { load(it) }
}
val appVersion = versionProps.getProperty("VERSION", "0.1")
val appVersionCode = versionProps.getProperty("VERSION_CODE", "1").toInt()

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
  if (keystorePropsFile.isFile) keystorePropsFile.inputStream().use { load(it) }
}
val hasReleaseKeystore = keystorePropsFile.isFile
val releaseStorePath = keystoreProps.getProperty("storeFile", "")
val releaseStorePassword = keystoreProps.getProperty("storePassword", "")
val releaseKeyAlias = keystoreProps.getProperty("keyAlias", "")
val releaseKeyPassword = keystoreProps.getProperty("keyPassword", "")

android {
  namespace = "com.finnuen.lemonary"
  compileSdk = 37

  defaultConfig {
    applicationId = "com.finnuen.lemonary"
    minSdk = 26
    targetSdk = 36
    versionCode = appVersionCode
    versionName = appVersion
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    if (hasReleaseKeystore) {
      create("release") {
        storeFile = rootProject.file(releaseStorePath)
        storePassword = releaseStorePassword
        keyAlias = releaseKeyAlias
        keyPassword = releaseKeyPassword
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      if (hasReleaseKeystore) {
        signingConfig = signingConfigs.getByName("release")
      }
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

gradle.taskGraph.whenReady {
  val releaseRequested = allTasks.any { task ->
    task.name.contains("Release") &&
      (task.name.startsWith("assemble") || task.name.startsWith("bundle") || task.name.startsWith("package"))
  }
  if (releaseRequested) {
    if (!hasReleaseKeystore) {
      throw GradleException(
        "Release signing requires keystore.properties at the repository root " +
          "(copy keystore.properties.example and point storeFile at the release keystore).",
      )
    }
    val missing = buildList {
      if (releaseStorePath.isBlank()) add("storeFile")
      if (releaseStorePassword.isBlank()) add("storePassword")
      if (releaseKeyAlias.isBlank()) add("keyAlias")
      if (releaseKeyPassword.isBlank()) add("keyPassword")
    }
    if (missing.isNotEmpty()) {
      throw GradleException("keystore.properties is missing required values: ${missing.joinToString(", ")}")
    }
    if (!rootProject.file(releaseStorePath).isFile) {
      throw GradleException("Release keystore file not found: $releaseStorePath")
    }
  }
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)

  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.foundation)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)

  implementation(libs.coil.compose)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.androidx.webkit)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.androidx.swipe.refresh.layout)

  debugImplementation(libs.androidx.compose.ui.tooling)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
