import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(17)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(compose.runtime)
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.ui)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.llama.core)
    runtimeOnly("net.ladenthin:llama:${libs.versions.llama.get()}:cpu-windows-x86-64")
    runtimeOnly("net.ladenthin:llama:${libs.versions.llama.get()}:vulkan-windows-x86-64")
}

compose.desktop {
    application {
        mainClass = "com.mycharacter.app.desktop.MainKt"
        javaHome = System.getenv("JDK17_HOME") ?: "C:\\Program Files\\Eclipse Adoptium\\jdk-17.0.21.10002-hotspot"
        jvmArgs += listOf("-Xmx2048m", "-Dfile.encoding=UTF-8")

        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "My Character"
            packageVersion = "1.0.2"
            description = "My Character - Offline Local AI Character Chat"
            vendor = "My Character"
            includeAllModules = true

            windows {
                menuGroup = "My Character"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "8d3e4c2a-59b6-4f7c-b3b1-5d9b8f3d42a1"
                iconFile.set(project.file("src/main/resources/app_icon.ico"))
            }
        }
    }
}
