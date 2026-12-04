plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.neckfors.alert"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.neckfors.alert"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "1.0"
    }
    buildTypes {
        release {
            // Signed with the builder's own debug key, so anyone can build an installable copy.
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.junit)
}
