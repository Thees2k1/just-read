plugins {
  alias(libs.plugins.justread.android.library)
  alias(libs.plugins.kotlin.serialization)
}

android {
  namespace = "com.justread.core.data"
  testOptions {
    unitTests.isIncludeAndroidResources = true
  }
}

dependencies {
  implementation(project(":core:model"))
  implementation(project(":core:database"))
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.pdfbox.android)
  implementation(libs.androidx.work.runtime.ktx)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.androidx.test.core)
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.work.testing)
  testImplementation(libs.androidx.sqlite.bundled.jvm)
}
