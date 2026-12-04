plugins {
  `kotlin-dsl`
}

group = "com.justread.buildlogic"

kotlin {
  jvmToolchain(17)
}

dependencies {
  compileOnly(libs.android.gradlePlugin)
  compileOnly(libs.kotlin.gradlePlugin)
  compileOnly(libs.room.gradlePlugin)
  compileOnly(libs.ksp.gradlePlugin)
}

tasks {
  validatePlugins {
    enableStricterValidation = true
    failOnWarning = true
  }
}

gradlePlugin {
  plugins {
    register("jvmLibrary") {
      id = "justread.jvm.library"
      implementationClass = "JvmLibraryConventionPlugin"
    }
    register("androidLibrary") {
      id = "justread.android.library"
      implementationClass = "AndroidLibraryConventionPlugin"
    }
    register("androidRoom") {
      id = "justread.android.room"
      implementationClass = "AndroidRoomConventionPlugin"
    }
  }
}
