import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

val appVersion = "2.0.0"
val appVersionCode = 2

/** Gera `AppInfo.VERSION`: o código comum não enxerga o `versionName` nem a versão do pacote desktop. */
val generateAppInfo by tasks.registering {
    val version = appVersion
    val out = layout.buildDirectory.dir("generated/appInfo")
    inputs.property("version", version)
    outputs.dir(out)
    doLast {
        val file = out.get().file("io/github/romulofer/inviscan/AppInfo.kt").asFile
        file.parentFile.mkdirs()
        file.writeText("package io.github.romulofer.inviscan\n\nobject AppInfo {\n    const val VERSION = \"$version\"\n}\n")
    }
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    compilerOptions {
        optIn.addAll("kotlin.time.ExperimentalTime", "kotlin.uuid.ExperimentalUuidApi")
    }

    sourceSets {
        val desktopMain by getting
        // Código JVM (processos, arquivos, HTTP) compartilhado entre Android e desktop.
        val jvmCommon by creating { dependsOn(commonMain.get()) }
        androidMain.get().dependsOn(jvmCommon)
        desktopMain.dependsOn(jvmCommon)

        commonMain { kotlin.srcDir(generateAppInfo) }
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(libs.material.icons.extended)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
            implementation(libs.androidx.work.runtime)
        }
        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
        }
    }
}

android {
    namespace = "io.github.romulofer.inviscan"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.romulofer.inviscan"
        minSdk = 24
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersion
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // As ferramentas são executadas a partir de nativeLibraryDir: as .so precisam ser extraídas do APK.
        jniLibs.useLegacyPackaging = true
    }
    // Wordlist do ffuf (appResources/common/wordlists/ffuf/wordlist.txt) vai como asset e é copiada no 1º uso.
    sourceSets["main"].assets.srcDir("appResources/common")
    // O plugin do Android não enxerga os recursos do código comum (regras de tecnologia).
    sourceSets["main"].resources.srcDir("src/commonMain/resources")
    // Assinatura do release via ambiente (CI); sem as variáveis o APK sai sem assinar.
    val keystorePath = System.getenv("INVISCAN_KEYSTORE")
    if (keystorePath != null) {
        signingConfigs {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("INVISCAN_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("INVISCAN_KEY_ALIAS")
                keyPassword = System.getenv("INVISCAN_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

compose.desktop {
    application {
        mainClass = "io.github.romulofer.inviscan.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Msi, TargetFormat.Dmg)
            packageName = "inviscan"
            packageVersion = appVersion
            description = "Subdomain reconnaissance GUI for pentests and bug bounty."
            vendor = "romulofer"
            licenseFile.set(rootProject.file("LICENSE"))
            modules("java.prefs", "jdk.unsupported")
            // appResources/common/** vai para compose.application.resources.dir (wordlist do ffuf).
            appResourcesRootDir.set(project.layout.projectDirectory.dir("appResources"))
            linux {
                iconFile.set(project.file("src/desktopMain/resources/inviscan.png"))
                appCategory = "net"
                menuGroup = "Network"
            }
            windows {
                iconFile.set(project.file("icons/inviscan.ico"))
                menu = true
                menuGroup = "InviScan"
                shortcut = true
                // Não mudar: é por ele que o .msi novo substitui o instalado.
                upgradeUuid = "1d6cfe78-573b-4a71-9f2a-69c61e93b180"
            }
            macOS {
                iconFile.set(project.file("icons/inviscan.icns"))
                bundleID = "io.github.romulofer.inviscan"
            }
        }
    }
}
