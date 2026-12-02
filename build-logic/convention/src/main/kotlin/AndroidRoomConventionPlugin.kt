import androidx.room.gradle.RoomExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.getByType

/** Convention plugin configuring Room, KSP, schema export, and bundled SQLite. */
class AndroidRoomConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    with(target) {
      pluginManager.apply("androidx.room")
      pluginManager.apply("com.google.devtools.ksp")

      extensions.configure<RoomExtension> {
        schemaDirectory("$projectDir/schemas")
      }

      val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
      dependencies {
        add("api", libs.findLibrary("androidx-room-runtime").get())
        add("implementation", libs.findLibrary("androidx-room-ktx").get())
        add("implementation", libs.findLibrary("androidx-sqlite-bundled").get())
        add("ksp", libs.findLibrary("androidx-room-compiler").get())
        add("testImplementation", libs.findLibrary("androidx-room-testing").get())
      }
    }
  }
}
