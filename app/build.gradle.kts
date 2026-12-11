plugins { id("com.android.application") version "8.7.3"; id("org.jetbrains.kotlin.android") version "2.0.21" }
android {
 namespace = "fr.sdinahet.k16remote"
 compileSdk = 35
 defaultConfig { applicationId = "fr.sdinahet.k16remote"; minSdk = 23; targetSdk = 34; versionCode = 1; versionName = "0.1.0" }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
}
