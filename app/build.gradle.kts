plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android { namespace = "org.piclock.beta"; compileSdk = 35
 defaultConfig { applicationId = "org.piclock.beta"; minSdk = 29; targetSdk = 35; versionCode = 1; versionName = "0.1.0-beta" }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
}
