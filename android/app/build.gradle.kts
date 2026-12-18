import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.android)
  alias(libs.plugins.kotlin.compose)
}

// The public token, and the URLs of a Transact you run yourself, from `local.properties`. See
// Settings.kt.
val localProperties =
    Properties().apply {
      rootProject.file("local.properties").takeIf { it.exists() }?.reader()?.use(::load)
    }

fun local(name: String): String = "\"${localProperties.getProperty(name, "")}\""

android {
  namespace = "financial.atomic.examples.paymentshub"
  compileSdk = 36

  defaultConfig {
    applicationId = "financial.atomic.examples.paymentshub"
    minSdk = 23
    targetSdk = 36
    versionCode = 1
    versionName = "1.0"
    buildConfigField("String", "ATOMIC_PUBLIC_TOKEN", local("atomic.publicToken"))
    buildConfigField("String", "ATOMIC_TRANSACT_URL", local("atomic.transactUrl"))
    buildConfigField("String", "ATOMIC_API_URL", local("atomic.apiUrl"))
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }

dependencies {
  implementation(libs.transact)

  implementation(platform(libs.compose.bom))
  implementation(libs.compose.material3)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.viewmodel.ktx)

  // Company logos.
  implementation(libs.coil.compose)
  implementation(libs.coil.network.okhttp)
}
