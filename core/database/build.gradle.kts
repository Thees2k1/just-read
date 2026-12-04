plugins {
  alias(libs.plugins.justread.android.library)
  alias(libs.plugins.justread.android.room)
}

android {
  namespace = "com.justread.core.database"
  testOptions {
    unitTests.isIncludeAndroidResources = true
  }
}

dependencies {
  implementation(project(":core:model"))
  implementation(libs.kotlinx.coroutines.core)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.androidx.test.core)
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.sqlite.bundled.jvm)
}
