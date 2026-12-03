plugins { id("com.android.application"); kotlin("android") }

android {
    namespace = "ir.om.highlight"
    compileSdk = 34
    defaultConfig {
        applicationId = "ir.om.highlight"
        minSdk = 24
        targetSdk = 33
        versionCode = 3
        versionName = "1.1"
    }
    buildTypes {
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    sourceSets["main"].java.srcDirs("src/main/java", "../engine/src/main/kotlin")
    packaging {
        resources.excludes += setOf(
            "META-INF/*.kotlin_module",
            // BouncyCastle post-quantum tables are only needed for encrypted/signed PDFs.
            "org/bouncycastle/**",
        )
    }
}

dependencies {
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.core:core-ktx:1.13.1")
}
