plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
}

android {
  namespace = "com.clros"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  val airtelAccessibilityBeta = providers.gradleProperty("airtelAccessibilityBeta")
    .map { it.equals("true", ignoreCase = true) }
    .getOrElse(false)
  val fdroidBuild = providers.gradleProperty("fdroidBuild")
    .map { it.equals("true", ignoreCase = true) }
    .getOrElse(false)
  val onlyUniversalApk = providers.gradleProperty("onlyUniversalApk")
    .map { it.equals("true", ignoreCase = true) }
    .getOrElse(false)
  val airtelBetaVersionNameOverride = providers.gradleProperty("airtelBetaVersionName")
    .map { it.trim() }
    .getOrElse("")
  val standardVersionName = "1.2.13beta"
  val resolvedVersionName = if (airtelAccessibilityBeta) {
    airtelBetaVersionNameOverride.ifEmpty { "1.2.13betaWithAccessability" }
  } else {
    standardVersionName
  }

  defaultConfig {
    applicationId = "mdsfahim.app.clrosphone"
    minSdk = 26
    targetSdk = 36
    versionCode = 76
    versionName = resolvedVersionName

    buildConfigField("boolean", "AIRTEL_ACCESSIBILITY_BETA", airtelAccessibilityBeta.toString())
    buildConfigField("boolean", "FDROID_BUILD", fdroidBuild.toString())
    buildConfigField("String", "SIP_PROVIDER_NAME", "\"CLros Phone\"")
    buildConfigField("String", "SIP_DEFAULT_DOMAIN", "\"sip.example.com\"")
    buildConfigField("int", "SIP_DEFAULT_PORT", "5060")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  if (airtelAccessibilityBeta) {
    sourceSets.getByName("debug").manifest.srcFile("src/airtelAccessibility/AndroidManifest.xml")
    sourceSets.getByName("release").manifest.srcFile("src/airtelAccessibility/AndroidManifest.xml")
    sourceSets.getByName("main").kotlin.directories.add("src/airtelAccessibility/java")
    sourceSets.getByName("main").res.directories.add("src/airtelAccessibility/res")
  } else {
    sourceSets.getByName("main").kotlin.directories.add("src/standardNoAccessibility/java")
  }

  if (fdroidBuild) {
    sourceSets.getByName("main").kotlin.directories.add("src/fdroidNoCallerId/java")
  } else {
    sourceSets.getByName("main").kotlin.directories.add("src/standardCallerId/java")
  }

  androidResources {
    localeFilters += listOf("en")
    // Strip ~9 MB of unused Linphone demo .mkv/.wav sounds while keeping Belr grammars & rootca.pem
    ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:!CVS:!thumbs.db:!picasa.ini:!*~:!*dont_wait_too_long.mkv:!*its_a_game.mkv:!*soft_as_snow.mkv:!*house_keeping.mkv:!*four_hands_together.mkv:!*notes_of_the_optimistic.mkv:!*leaving_dreams.mkv:!*silence.mkv:!*toy-mono.wav:!*hello16000.wav:!*hello8000.wav:!*oldphone-mono.wav:!*incoming_chat.wav:!*ringback.wav"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  val isReleaseTaskRequested = gradle.startParameter.taskNames.any {
    it.contains("release", ignoreCase = true)
  }

  splits {
    abi {
      isEnable = isReleaseTaskRequested
      reset()
      if (!onlyUniversalApk) {
        include("arm64-v8a", "armeabi-v7a")
      }
      isUniversalApk = true
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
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
  packaging {
    jniLibs {
      useLegacyPackaging = true
    }
    resources {
      excludes += setOf(
        "/META-INF/{AL2.0,LGPL2.1}",
        "/META-INF/DEPENDENCIES",
        "/META-INF/LICENSE*",
        "/META-INF/NOTICE*",
        "/META-INF/*.version",
        "/META-INF/proguard/*",
        "DebugProbesKt.bin",
        "kotlin-tooling-metadata.json"
      )
    }
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

ksp {
  arg("room.incremental", "true")
  arg("room.generateKotlin", "true")
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  // implementation(libs.androidx.compose.material.icons.core)
  // implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.core.splashscreen)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.process)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.security.crypto)
  implementation(libs.linphone.sdk.android)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // Uncomment to use Firestore:
  // implementation(libs.firebase.firestore)

  // Uncomment ALL FOUR of the following dependencies together to use Firebase Auth and Google
  // Sign-In via Credential Manager:
  // implementation(libs.firebase.auth)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
