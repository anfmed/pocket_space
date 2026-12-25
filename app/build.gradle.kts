plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

val libsDir = file("libs")
val hasBlackBoxAar = libsDir.exists() &&
    (libsDir.listFiles()?.any { it.name.endsWith(".aar", ignoreCase = true) } == true)

android {
    namespace = "com.pocketspace.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pocketspace.app"
        minSdk = 26
        // Target API 28 when Bcore AAR is linked so guest APK dynamic loading works cleanly on Android 14/15
        targetSdk = if (hasBlackBoxAar) 28 else 34
        versionCode = 5
        versionName = "3.0.1"

        buildConfigField("boolean", "BLACKBOX_LINKED", hasBlackBoxAar.toString())

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    sourceSets {
        getByName("main") {
            java.srcDir(if (hasBlackBoxAar) "src/blackbox/java" else "src/standalone/java")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            useLegacyPackaging = true
        }
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = false
        warningsAsErrors = false
        disable += setOf(
            "ObsoleteLintCustomCheck",
            "GradleDependency",
            "OldTargetApi",
            "ExpiredTargetSdkVersion",
            "QueryAllPackagesPermission",
            "RequestInstallPackagesPolicy"
        )
    }
}

dependencies {
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar", "*.jar"))))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    if (hasBlackBoxAar) {
        implementation("androidx.appcompat:appcompat:1.7.0")
        implementation("com.google.android.material:material:1.12.0")
        implementation("org.lsposed.hiddenapibypass:hiddenapibypass:4.3")
    }

    testImplementation(libs.junit)
}
