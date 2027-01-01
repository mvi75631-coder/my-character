import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    jvmToolchain(17)
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    android {
        namespace = "com.mycharacter.app.shared"
        compileSdk = 37
        minSdk = 28

        androidResources {
            enable = true
        }

        withHostTest {}
    }

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(compose.ui)
                implementation(compose.animation)
                implementation(compose.components.resources)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
            }
        }

        val jvmAndAndroidMain by creating {
            dependsOn(commonMain)
            dependencies {
                compileOnly(libs.llama.core)
                compileOnly("org.checkerframework:checker-qual:4.3.1")
                compileOnly("org.jspecify:jspecify:1.0.1")
                implementation(libs.llama.kotlin)
            }
        }

        val jvmMain by getting {
            dependsOn(jvmAndAndroidMain)
            dependencies {
                implementation(libs.llama.core)
                compileOnly("org.checkerframework:checker-qual:4.3.1")
                compileOnly("org.jspecify:jspecify:1.0.1")
            }
        }

        val androidMain by getting {
            dependsOn(jvmAndAndroidMain)
            dependencies {
                implementation(libs.llama.android)
                implementation(libs.androidx.core.ktx)
            }
        }

        val commonTest by getting {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
            }
        }

        val jvmTest by getting {
            dependsOn(commonTest)
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.llama.core)
                implementation("net.ladenthin:llama:${libs.versions.llama.get()}:cpu-windows-x86-64")
            }
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.mycharacter.app.resources"
}
