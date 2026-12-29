plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.aamir21007.dolls"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.aamir21007.dolls"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "3.0"
    }

    flavorDimensions += "hands"
    productFlavors {
        // "full" can press buttons through the accessibility service. "lite" leaves that service out, for phones
        // whose Play Protect refuses to install apps that ask for it.
        create("full") { dimension = "hands"; buildConfigField("boolean", "HANDS", "true") }
        create("lite") { dimension = "hands"; buildConfigField("boolean", "HANDS", "false") }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = false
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
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1,*.version,*.kotlin_module}"
        // The speech library travels packed, and as it came.
        jniLibs { useLegacyPackaging = true; keepDebugSymbols += "**/*.so" }
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation("dolls:engine")
    // Ears and voice, all on the phone. tools/parts.py fetches them.
    implementation(files("libs/speech.jar"))
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    // Hands baseline-prof.txt to Android, so that the app runs compiled from early on.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
}
