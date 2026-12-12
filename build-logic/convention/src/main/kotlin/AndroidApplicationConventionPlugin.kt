import com.android.build.api.dsl.ApplicationExtension
import io.github.alokdebnath.parlo.buildlogic.configureApplication
import io.github.alokdebnath.parlo.buildlogic.library
import io.github.alokdebnath.parlo.buildlogic.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")
        extensions.configure<ApplicationExtension> { configureApplication(this) }
        dependencies {
            add("testImplementation", libs.library("junit4"))
        }
    }
}
