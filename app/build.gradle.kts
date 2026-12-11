plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val externalBuildOutput = providers.gradleProperty("glass.buildOutput").orNull
if (externalBuildOutput != null) {
    layout.buildDirectory.set(file("$externalBuildOutput/build"))
}

android {
    namespace = "com.glasscomponents.android"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.glasscomponents.android"
        minSdk = 26
        targetSdk = 34
        versionCode = providers.gradleProperty("glass.versionCode").getOrElse("3").toInt()
        versionName = providers.gradleProperty("glass.versionName").getOrElse("0.1.2")
    }

    buildTypes {
        debug {
            isDebuggable = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui:1.7.8")
    implementation("androidx.compose.foundation:foundation:1.7.8")
    implementation("androidx.compose.material3:material3:1.3.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
}
