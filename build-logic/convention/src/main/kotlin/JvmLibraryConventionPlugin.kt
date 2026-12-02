import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

/** Convention plugin for pure Kotlin JVM modules (e.g., `:core:model`). */
class JvmLibraryConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    with(target) {
      pluginManager.apply("org.jetbrains.kotlin.jvm")
      extensions.configure<KotlinJvmProjectExtension> {
        jvmToolchain(17)
      }
    }
  }
}
