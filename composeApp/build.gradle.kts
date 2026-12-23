import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeHotReload)
}

kotlin {
    jvm()
    
    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation("org.jetbrains.kotlinx:kotlinx-collections-immutable:0.4.0")
            implementation(compose.materialIconsExtended)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutinesSwing)
        }
    }
}

tasks.withType<Test> {
    systemProperty("java.awt.headless", "true")
    // Keep tests away from the real saves
    systemProperty("user.home", layout.buildDirectory.dir("test-home").get().asFile.absolutePath)
}

compose.desktop {
    application {
        mainClass = "de.luca.dnd_fight_manager_kmp.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "DnD-Fight-Manager-KMP"
            packageVersion = "1.4.1"

            windows {
                iconFile.set(project.file("src/jvmMain/composeResources/files/icon.ico"))
                menuGroup = "DnD-Fight-Manager-KMP"
                shortcut = true
            }

            linux {
                iconFile.set(project.file("src/jvmMain/composeResources/files/icon.ico"))
                menuGroup = "DnD-Fight-Manager-KMP"
                shortcut = true
            }
        }
    }
}
