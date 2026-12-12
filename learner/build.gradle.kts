plugins { id("com.android.application") version "8.7.3" }
android {
 namespace = "fr.sdinahet.k16learner"
 compileSdk = 35
 defaultConfig { applicationId = "fr.sdinahet.k16learner"; minSdk = 29; targetSdk = 29; versionCode = 2; versionName = "0.2.0" }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
