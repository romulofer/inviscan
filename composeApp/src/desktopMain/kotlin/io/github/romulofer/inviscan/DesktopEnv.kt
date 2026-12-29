package io.github.romulofer.inviscan

import io.github.romulofer.inviscan.platform.JvmAesGcmCipher
import io.github.romulofer.inviscan.platform.JvmFileSystem
import io.github.romulofer.inviscan.platform.JvmHttpTransport
import io.github.romulofer.inviscan.platform.JvmProcessRunner
import io.github.romulofer.inviscan.platform.JvmSystemDnsResolver
import io.github.romulofer.inviscan.platform.JvmToolPlatform
import io.github.romulofer.inviscan.platform.Notifier
import io.github.romulofer.inviscan.platform.Os
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.PropertiesKeyValueStore
import io.github.romulofer.inviscan.util.Abi
import java.io.File

class DesktopEnv : PlatformEnv {
    private val osName = System.getProperty("os.name").lowercase()
    private val arch = System.getProperty("os.arch").lowercase()
    private val arm = arch.contains("aarch64") || arch.contains("arm64")
    private val home = System.getProperty("user.home")

    override val os: Os = when {
        osName.contains("win") -> Os.Windows
        osName.contains("mac") || osName.contains("darwin") -> Os.Macos
        else -> Os.Linux
    }

    override val abi: Abi = when (os) {
        Os.Windows -> if (arm) Abi.WindowsArm64 else Abi.WindowsX64
        Os.Macos -> if (arm) Abi.MacosArm64 else Abi.MacosX64
        else -> if (arm) Abi.LinuxArm64 else Abi.LinuxX64
    }

    override val documentsDir: String = File(home, "Documents").takeIf { it.isDirectory }?.path ?: home

    override val supportDir: String = when (os) {
        Os.Windows -> File(System.getenv("APPDATA") ?: "$home/AppData/Roaming", "inviscan").path
        Os.Macos -> File(home, "Library/Application Support/inviscan").path
        else -> File(System.getenv("XDG_DATA_HOME") ?: "$home/.local/share", "inviscan").path
    }

    override val tempDir: String = System.getProperty("java.io.tmpdir")
    override val executableDir: String? = System.getProperty("compose.application.resources.dir")
    override val workingDir: String = System.getProperty("user.dir")
    override val androidNativeLibDir: String? = null
}

fun createDesktopContainer(env: PlatformEnv, notifier: Notifier): AppContainer = AppContainer(
    env = env,
    fs = JvmFileSystem(),
    processes = JvmProcessRunner(),
    http = JvmHttpTransport(),
    toolPlatform = JvmToolPlatform(),
    prefs = PropertiesKeyValueStore(File(env.supportDir, "preferences.properties")),
    systemDns = JvmSystemDnsResolver(),
    cipher = JvmAesGcmCipher(),
    notifier = notifier,
)
