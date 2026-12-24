plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val fltrAwayDir = layout.buildDirectory.dir("generated/fltrAway/jniLibs")
val fltrMobileAar = layout.buildDirectory.file("generated/fltrMobile/fltrmobile.aar")

android {
    namespace = "org.ascensionassociation.fltr"
    // 37.1: Compose 1.13 requires compiling against it. targetSdk (below)
    // is what changes runtime behavior.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "org.ascensionassociation.fltr"
        minSdk = 26
        // Android 17: the app needs ACCESS_LOCAL_NETWORK ("Nearby devices")
        // to reach the appliance, as it only talks to the home network.
        targetSdk = 37
        versionCode = 82
        versionName = "0.6.12"
    }

    // Release signing comes from Gradle properties kept outside the repo
    // (e.g. ~/.gradle/gradle.properties): fltrKeystore, fltrKeystorePassword,
    // fltrKeyAlias, fltrKeyPassword. Without them the release APK is unsigned.
    val keystore = providers.gradleProperty("fltrKeystore").orNull
    if (keystore != null) {
        signingConfigs.create("release") {
            storeFile = file(keystore)
            storePassword = providers.gradleProperty("fltrKeystorePassword").get()
            keyAlias = providers.gradleProperty("fltrKeyAlias").get()
            keyPassword = providers.gradleProperty("fltrKeyPassword").get()
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // fltr-away runs as a program, so Android must unpack it to the
        // app's native library directory, where programs may run.
        jniLibs.useLegacyPackaging = true
    }

    sourceSets.getByName("main").jniLibs.directories.add(fltrAwayDir.get().asFile.path)
}

// fltr-away, the app's way to its appliance away from home: plain Go,
// built by tools/build-fltr-away.sh from the FLTR-appliance commit in
// tools/appliance.version, for arm64 phones.
val buildFltrAway by tasks.registering(Exec::class) {
    val script = rootProject.file("tools/build-fltr-away.sh")
    inputs.file(script)
    inputs.file(rootProject.file("tools/appliance.version"))
    inputs.property("localAppliance", providers.environmentVariable("FLTR_APPLIANCE_DIR").orElse(""))
    outputs.dir(fltrAwayDir)
    commandLine("sh", script.path, fltrAwayDir.get().asFile.path)
}
tasks.named("preBuild") { dependsOn(buildFltrAway) }

// The on-device filter for Roaming protection (FLTR 0.6.3): FLTR-appliance's
// mobile/ package at the same commit, bound by gomobile into an AAR by
// tools/build-fltr-mobile.sh. It needs the NDK in the Android SDK.
val buildFltrMobile by tasks.registering(Exec::class) {
    val script = rootProject.file("tools/build-fltr-mobile.sh")
    inputs.file(script)
    inputs.file(rootProject.file("tools/appliance.version"))
    inputs.property("localAppliance", providers.environmentVariable("FLTR_APPLIANCE_DIR").orElse(""))
    outputs.file(fltrMobileAar)
    val sdk = androidComponents.sdkComponents.sdkDirectory
    doFirst { environment("ANDROID_HOME", sdk.get().asFile.path) }
    commandLine("sh", script.path, fltrMobileAar.get().asFile.path)
}

dependencies {
    implementation(files(fltrMobileAar).builtBy(buildFltrMobile))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.zxing.android.embedded)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
}
