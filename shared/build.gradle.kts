import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsEnvSpec
import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsPlugin
import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsRootPlugin
import org.jetbrains.kotlin.gradle.targets.js.yarn.YarnPlugin
import org.jetbrains.kotlin.gradle.targets.js.yarn.YarnRootEnvSpec

// Platform-independent logic and configuration shared by the Android app (JVM target)
// and the web app in /web (JS target, compiled to a single ES module).
plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
    }
    js {
        outputModuleName.set("shared")
        nodejs()
        useEsModules()
        binaries.executable()
        generateTypeScriptDefinitions()
    }

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// Use the installed Node.js (and npm/yarn) instead of downloading them: the settings only allow
// the Google and Maven Central repositories.
plugins.withType<NodeJsPlugin> { the<NodeJsEnvSpec>().download.set(false) }
rootProject.plugins.withType<NodeJsRootPlugin> { rootProject.the<NodeJsEnvSpec>().download.set(false) }
rootProject.plugins.withType<YarnPlugin> { rootProject.the<YarnRootEnvSpec>().download.set(false) }

tasks.withType<JavaCompile>().configureEach {
    sourceCompatibility = "11"
    targetCompatibility = "11"
}

// Builds the shared code as an ES module and copies it into the web app (web/js/shared/).
val buildWeb by tasks.registering(Sync::class) {
    group = "web"
    description = "Compiles the shared module to JavaScript and copies it into web/js/shared"
    val compile = tasks.named("compileProductionExecutableKotlinJs")
    dependsOn(compile)
    from(layout.buildDirectory.dir("compileSync/js/main/productionExecutable/kotlin"))
    into(rootProject.layout.projectDirectory.dir("web/js/shared"))
}
