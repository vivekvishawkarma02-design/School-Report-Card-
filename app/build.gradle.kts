import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  fun quoteBuildConfig(v: String): String = "\"${v.replace("\\", "\\\\").replace("\"", "\\\"")}\""

  val appVersionCode = findProperty("APP_VERSION_CODE")?.toString()?.trim()?.toIntOrNull() ?: 1
  val appVersionName = findProperty("APP_VERSION_NAME")?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: "1.0.0"

  // Release and debug CI build the ARM64 decoder. Desktop builds can opt in explicitly.
  val tinyAsrNative = (project.findProperty("tinyAsrNative")?.toString()?.toBoolean()
      ?: (System.getenv("GITHUB_ACTIONS") == "true")) &&
      project.findProperty("offlineAssistant")?.toString() != "false"
  if (tinyAsrNative) {
    val output = project.layout.buildDirectory.dir("tinyasr/jniLibs").get().asFile
    sourceSets.getByName("main").jniLibs.srcDir(output)
    val buildTinyAsr = project.tasks.register<Exec>("buildTinyAsr") {
      inputs.dir(project.file("src/main/cpp"))
      inputs.file(project.rootProject.file("scripts/build-tinyasr.sh"))
      outputs.dir(output)
      commandLine("bash", project.rootProject.file("scripts/build-tinyasr.sh").absolutePath)
    }
    project.tasks.matching { it.name == "preBuild" || (it.name.startsWith("merge") && it.name.endsWith("JniLibFolders")) }
        .configureEach { dependsOn(buildTinyAsr) }
  }

  defaultConfig {
    buildConfigField("boolean", "OFFLINE_ASSISTANT", (project.findProperty("offlineAssistant")?.toString() != "false").toString())
    buildConfigField("boolean", "FEE_CALL_BRIDGE", (project.findProperty("feeCallBridge")?.toString() != "false").toString())
    applicationId = "com.vivek.schoolreportcard"
    minSdk = 24
    targetSdk = 36
    versionCode = appVersionCode
    versionName = appVersionName

    val legalPrivacyPolicyUrl = (System.getenv("LEGAL_PRIVACY_POLICY_URL") ?: findProperty("LEGAL_PRIVACY_POLICY_URL")?.toString()).orEmpty().trim()
    val legalDeleteAccountUrl = (System.getenv("LEGAL_DELETE_ACCOUNT_URL") ?: findProperty("LEGAL_DELETE_ACCOUNT_URL")?.toString()).orEmpty().trim()
    val legalSupportUrl = (System.getenv("LEGAL_SUPPORT_URL") ?: findProperty("LEGAL_SUPPORT_URL")?.toString()).orEmpty().trim()
    buildConfigField("String", "LEGAL_PRIVACY_POLICY_URL", quoteBuildConfig(legalPrivacyPolicyUrl))
    buildConfigField("String", "LEGAL_DELETE_ACCOUNT_URL", quoteBuildConfig(legalDeleteAccountUrl))
    buildConfigField("String", "LEGAL_SUPPORT_URL", quoteBuildConfig(legalSupportUrl))

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    if (!file("google-services.json").exists()) {
      resValue("string", "com.crashlytics.android.build_id", "00000000-0000-0000-0000-000000000000")
    }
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

  val releaseAdmobAppId = (System.getenv("ADMOB_APP_ID") ?: findProperty("ADMOB_APP_ID")?.toString()).orEmpty().trim()
  val releaseAdmobBannerId = (System.getenv("ADMOB_BANNER_ID") ?: findProperty("ADMOB_BANNER_ID")?.toString()).orEmpty().trim()
  val releaseAdmobInterstitialId = (System.getenv("ADMOB_INTERSTITIAL_ID") ?: findProperty("ADMOB_INTERSTITIAL_ID")?.toString()).orEmpty().trim()
  val releaseAdmobRewardedId = (System.getenv("ADMOB_REWARDED_ID") ?: findProperty("ADMOB_REWARDED_ID")?.toString()).orEmpty().trim()
  val releaseAdmobAppOpenId = (System.getenv("ADMOB_APP_OPEN_ID") ?: findProperty("ADMOB_APP_OPEN_ID")?.toString()).orEmpty().trim()
  val releaseAdmobNativeId = (System.getenv("ADMOB_NATIVE_ID") ?: findProperty("ADMOB_NATIVE_ID")?.toString()).orEmpty().trim()

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Real AdMob IDs come strictly from CI/GitHub secrets (never hard-coded or committed).
      // When ADMOB_APP_ID is absent, BuildConfig.ADMOB_APP_ID is empty (disabling all ads in Kotlin),
      // while manifestPlaceholders uses a syntactically valid inert dummy ID so MobileAdsInitProvider
      // never crashes at startup before Kotlin disables the SDK.
      manifestPlaceholders["admobApplicationId"] =
        releaseAdmobAppId.ifBlank { "ca-app-pub-0000000000000000~0000000000" }
      manifestPlaceholders["crashlyticsCollectionEnabled"] = "true"
      buildConfigField("String", "ADMOB_APP_ID", quoteBuildConfig(releaseAdmobAppId))
      buildConfigField("String", "ADMOB_BANNER_ID", quoteBuildConfig(releaseAdmobBannerId))
      buildConfigField("String", "ADMOB_INTERSTITIAL_ID", quoteBuildConfig(releaseAdmobInterstitialId))
      buildConfigField("String", "ADMOB_REWARDED_ID", quoteBuildConfig(releaseAdmobRewardedId))
      buildConfigField("String", "ADMOB_APP_OPEN_ID", quoteBuildConfig(releaseAdmobAppOpenId))
      buildConfigField("String", "ADMOB_NATIVE_ID", quoteBuildConfig(releaseAdmobNativeId))
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Debug and tests use ONLY Google's official TEST ad unit IDs.
      manifestPlaceholders["admobApplicationId"] = "ca-app-pub-3940256099942544~3347511713"
      manifestPlaceholders["crashlyticsCollectionEnabled"] = "false"
      buildConfigField("String", "ADMOB_APP_ID", "\"ca-app-pub-3940256099942544~3347511713\"")
      buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
      buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"ca-app-pub-3940256099942544/1033173712\"")
      buildConfigField("String", "ADMOB_REWARDED_ID", "\"ca-app-pub-3940256099942544/5224354917\"")
      buildConfigField("String", "ADMOB_APP_OPEN_ID", "\"ca-app-pub-3940256099942544/9257395921\"")
      buildConfigField("String", "ADMOB_NATIVE_ID", "\"ca-app-pub-3940256099942544/2247696110\"")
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
    resValues = true
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        it.maxHeapSize = "2g"
        it.systemProperty(
          "robolectric.dependency.repo.url",
          "https://maven-central.storage-download.googleapis.com/maven2"
        )
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Apply Firebase Crashlytics plugin only when google-services.json is present so
// debug/CI builds without google-services.json succeed cleanly while release builds
// process R8 mapping files for Crashlytics deobfuscation.
if (file("google-services.json").exists()) {
  apply(plugin = "com.google.firebase.crashlytics")
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.firebase.functions)
  implementation(libs.firebase.crashlytics)
  implementation(libs.androidx.biometric)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.play.services.ads)
  implementation(libs.user.messaging.platform)
  implementation(libs.android.billing.ktx)
  implementation(libs.firebase.appcheck.playintegrity)
  implementation(libs.firebase.config)
  // implementation(libs.firebase.appcheck.recaptcha)
  // debugImplementation(libs.firebase.appcheck.debug) added below so release APK never ships debug provider
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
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
  debugImplementation(libs.firebase.appcheck.debug)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
