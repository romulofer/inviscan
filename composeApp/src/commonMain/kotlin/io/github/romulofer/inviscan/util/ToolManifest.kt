package io.github.romulofer.inviscan.util

/** Formato do asset publicado na release. */
enum class ArchiveType { TarGz, Zip, Raw }

/** Combinação plataforma+arquitetura para a qual há um asset. */
enum class Abi { LinuxX64, LinuxArm64, MacosX64, MacosArm64, WindowsX64, WindowsArm64, AndroidArm64 }

/** Um asset específico para uma combinação plataforma+arquitetura. */
data class ToolAsset(
    /** Nome do arquivo na release (usado para montar a URL de download). */
    val fileName: String,
    /** Como descompactar. [ArchiveType.Raw] = o próprio asset já é o binário. */
    val type: ArchiveType,
    /** sha256 esperado do asset baixado (hex minúsculo, 64 chars). */
    val sha256: String,
    /** Caminho do binário dentro do arquivo. Nulo quando [type] é raw. */
    val pathInArchive: String? = null,
    /**
     * Sobrescreve o `owner/name` do [ToolSpec]. Usado quando o asset é hospedado
     * num repositório diferente do upstream (ex.: binários android compilados por
     * nós e publicados no release do InviScan).
     */
    val repo: String? = null,
    /** Sobrescreve a tag do [ToolSpec]. Ver [repo]. */
    val tag: String? = null,
)

/** Especificação de download de uma ferramenta, com versão fixada. */
data class ToolSpec(
    /** `owner/name` no GitHub. */
    val repo: String,
    /** Tag da release fixada (ex.: `v2.16.0`). */
    val tag: String,
    /** Asset por Abi. Abis ausentes = ferramenta indisponível naquela plataforma. */
    val assets: Map<Abi, ToolAsset>,
) {
    fun assetForAbi(abi: Abi): ToolAsset? = assets[abi]

    fun downloadUrl(asset: ToolAsset): String {
        val r = asset.repo ?: repo
        val t = asset.tag ?: tag
        return "https://github.com/$r/releases/download/$t/${asset.fileName}"
    }
}

/**
 * Ferramentas sem suporte no Android. No Android as ferramentas são
 * empacotadas no APK (jniLibs), não baixadas; gowitness fica de fora por
 * depender de Chrome headless. O nuclei aumentaria o APK em mais de 40 MB e o
 * naabu é só para desktop.
 */
val androidUnsupportedTools = setOf("gowitness", "naabu", "nuclei")

/** Repositório que hospeda os binários android compilados por nós. */
private const val ANDROID_HOST_REPO = "romulofer/inviscan"

/** Tag do release do InviScan que hospeda os binários android. */
private const val ANDROID_HOST_TAG = "android-tools-1"

/**
 * Versões fixadas, com sha256 de cada asset. Os binários android são
 * compilados por nós (`tool/build_android_tools.sh` no app Flutter) e
 * publicados no release do InviScan, então sua versão só muda quando forem
 * recompilados e republicados; podem ficar atrás das versões desktop.
 *
 * Notas de arquitetura:
 * - assetfinder v0.1.1 e httprobe v0.2 não publicam builds arm64; macOS arm64
 *   usa o binário darwin amd64 (requer Rosetta em Apple Silicon) e linux arm64
 *   fica sem asset.
 * - Nenhuma das ferramentas publica build android upstream. Os assets
 *   `Abi.AndroidArm64` são compilados por nós (NDK, bionic PIE) e hospedados no
 *   release do InviScan. gowitness fica de fora do android (depende de Chrome
 *   headless).
 * - httpx, naabu e nuclei não publicam build windows arm64.
 */
val toolManifest: Map<String, ToolSpec> = mapOf(
    "subfinder" to ToolSpec(
        repo = "projectdiscovery/subfinder",
        tag = "v2.17.0",
        assets = mapOf(
            Abi.LinuxX64 to ToolAsset(
                fileName = "subfinder_2.17.0_linux_amd64.zip",
                type = ArchiveType.Zip,
                sha256 = "a39c3e5c7a26ef3c430915c4d6cbf7716a00f26769a75e9405aba796142eba37",
                pathInArchive = "subfinder",
            ),
            Abi.LinuxArm64 to ToolAsset(
                fileName = "subfinder_2.17.0_linux_arm64.zip",
                type = ArchiveType.Zip,
                sha256 = "24913d49dddc1d3a5e99a4a7580da5be980959b9415b96f52c4f7f4124392190",
                pathInArchive = "subfinder",
            ),
            Abi.MacosX64 to ToolAsset(
                fileName = "subfinder_2.17.0_macOS_amd64.zip",
                type = ArchiveType.Zip,
                sha256 = "75bf5990b409c6fd1116c81cd64fbdfd2cfd5bfb1f43542035b42344cb9fdffa",
                pathInArchive = "subfinder",
            ),
            Abi.MacosArm64 to ToolAsset(
                fileName = "subfinder_2.17.0_macOS_arm64.zip",
                type = ArchiveType.Zip,
                sha256 = "012d6ff91ef932ac6d1a321fb5735cf1412168d163e6adbc6cbe5fc42fe03c3b",
                pathInArchive = "subfinder",
            ),
            Abi.WindowsX64 to ToolAsset(
                fileName = "subfinder_2.17.0_windows_amd64.zip",
                type = ArchiveType.Zip,
                sha256 = "a3fd612928d591fb31c1e59a2e06055e364421ba32251e553073f5673a2d3103",
                pathInArchive = "subfinder.exe",
            ),
            Abi.WindowsArm64 to ToolAsset(
                fileName = "subfinder_2.17.0_windows_arm64.zip",
                type = ArchiveType.Zip,
                sha256 = "579f8dc7b5bb3da01672fb8b48ba1c232002fe20d1f22d3ddf4b952790f65fe9",
                pathInArchive = "subfinder.exe",
            ),
            Abi.AndroidArm64 to ToolAsset(
                fileName = "subfinder-android-arm64",
                type = ArchiveType.Raw,
                sha256 = "5414f5b1c3602dd5b9fa01ed2b4d3fca4495a2cd597792a8d111d0537357d2bd",
                repo = ANDROID_HOST_REPO,
                tag = ANDROID_HOST_TAG,
            ),
        ),
    ),
    "assetfinder" to ToolSpec(
        repo = "tomnomnom/assetfinder",
        tag = "v0.1.1",
        assets = mapOf(
            Abi.LinuxX64 to ToolAsset(
                fileName = "assetfinder-linux-amd64-0.1.1.tgz",
                type = ArchiveType.TarGz,
                sha256 = "a7c61fe7b8ac16b35b94c1967dfabe0a536efd04283a3764226b30ff75472b20",
                pathInArchive = "assetfinder",
            ),
            Abi.MacosX64 to ToolAsset(
                fileName = "assetfinder-darwin-amd64-0.1.1.tgz",
                type = ArchiveType.TarGz,
                sha256 = "881279aa0edbd2983c2b8dc55e761afd871f19137e552c371adbc4624cf0effc",
                pathInArchive = "assetfinder",
            ),
            Abi.MacosArm64 to ToolAsset(
                fileName = "assetfinder-darwin-amd64-0.1.1.tgz",
                type = ArchiveType.TarGz,
                sha256 = "881279aa0edbd2983c2b8dc55e761afd871f19137e552c371adbc4624cf0effc",
                pathInArchive = "assetfinder",
            ),
            Abi.WindowsX64 to ToolAsset(
                fileName = "assetfinder-windows-amd64-0.1.1.zip",
                type = ArchiveType.Zip,
                sha256 = "39ce07c5e86995af83ddc36ed6bd4f7d2bf40497a85cc08ed8b94a6cad566cd3",
                pathInArchive = "assetfinder.exe",
            ),
            Abi.AndroidArm64 to ToolAsset(
                fileName = "assetfinder-android-arm64",
                type = ArchiveType.Raw,
                sha256 = "20db3da701c99651892f41924d061524103aba5b7ee57f9a1477107738b24a50",
                repo = ANDROID_HOST_REPO,
                tag = ANDROID_HOST_TAG,
            ),
        ),
    ),
    "ffuf" to ToolSpec(
        repo = "ffuf/ffuf",
        tag = "v2.3.0",
        assets = mapOf(
            Abi.LinuxX64 to ToolAsset(
                fileName = "ffuf_2.3.0_linux_amd64.tar.gz",
                type = ArchiveType.TarGz,
                sha256 = "b2a3c725fcb9da175159682f54d6e9149f2905b00d84d155e7efc5d599975ceb",
                pathInArchive = "ffuf",
            ),
            Abi.LinuxArm64 to ToolAsset(
                fileName = "ffuf_2.3.0_linux_arm64.tar.gz",
                type = ArchiveType.TarGz,
                sha256 = "e2d712615d53da797ee929006e41f2df5a7960a5353133db9c150ddaa22ae4e8",
                pathInArchive = "ffuf",
            ),
            Abi.MacosX64 to ToolAsset(
                fileName = "ffuf_2.3.0_macOS_amd64.tar.gz",
                type = ArchiveType.TarGz,
                sha256 = "c1d1a0320b299d2c7f3a62163b336fe861954ea865bab13b9e80f128eb985997",
                pathInArchive = "ffuf",
            ),
            Abi.MacosArm64 to ToolAsset(
                fileName = "ffuf_2.3.0_macOS_arm64.tar.gz",
                type = ArchiveType.TarGz,
                sha256 = "891e6358f7c72c951ce6fcef82a3736e91b34034e95edbd305505c9d31cfff13",
                pathInArchive = "ffuf",
            ),
            Abi.WindowsX64 to ToolAsset(
                fileName = "ffuf_2.3.0_windows_amd64.zip",
                type = ArchiveType.Zip,
                sha256 = "091c8a22d0c7fbe07d343b3ae2c213dbd37b38a8a2ed40631fcd3128ea1764fb",
                pathInArchive = "ffuf.exe",
            ),
            Abi.WindowsArm64 to ToolAsset(
                fileName = "ffuf_2.3.0_windows_arm64.zip",
                type = ArchiveType.Zip,
                sha256 = "8b119b5ba25c8ac0a8c029fbf62f9e92ed3ec80d4ecb8275703892c8574ce15c",
                pathInArchive = "ffuf.exe",
            ),
            Abi.AndroidArm64 to ToolAsset(
                fileName = "ffuf-android-arm64",
                type = ArchiveType.Raw,
                sha256 = "6bd6922ef1249bd6e33c182cf77baee48934cf83fa7f03517a74b2f44a435d71",
                repo = ANDROID_HOST_REPO,
                tag = ANDROID_HOST_TAG,
            ),
        ),
    ),
    "httprobe" to ToolSpec(
        repo = "tomnomnom/httprobe",
        tag = "v0.2",
        assets = mapOf(
            Abi.LinuxX64 to ToolAsset(
                fileName = "httprobe-linux-amd64-0.2.tgz",
                type = ArchiveType.TarGz,
                sha256 = "4a43ae3cb355c698b811f4ddf1da117ad215984a1187997deb41f89a5c5fff40",
                pathInArchive = "httprobe",
            ),
            Abi.MacosX64 to ToolAsset(
                fileName = "httprobe-darwin-amd64-0.2.tgz",
                type = ArchiveType.TarGz,
                sha256 = "316369f0d109aa086eb1a9c9ac4bf17e1a7e53118a5774eb88a2872b8946276a",
                pathInArchive = "httprobe",
            ),
            Abi.MacosArm64 to ToolAsset(
                fileName = "httprobe-darwin-amd64-0.2.tgz",
                type = ArchiveType.TarGz,
                sha256 = "316369f0d109aa086eb1a9c9ac4bf17e1a7e53118a5774eb88a2872b8946276a",
                pathInArchive = "httprobe",
            ),
            Abi.WindowsX64 to ToolAsset(
                fileName = "httprobe-windows-amd64-0.2.zip",
                type = ArchiveType.Zip,
                sha256 = "f16baf121e6ac00584eb740da2e8179590ca9beb8970c4e3374224405c6b5989",
                pathInArchive = "httprobe.exe",
            ),
            Abi.AndroidArm64 to ToolAsset(
                fileName = "httprobe-android-arm64",
                type = ArchiveType.Raw,
                sha256 = "03f233aae77de05145abac6e07be991e4323e7f382815d06d0662866c5acd6a4",
                repo = ANDROID_HOST_REPO,
                tag = ANDROID_HOST_TAG,
            ),
        ),
    ),
    "gowitness" to ToolSpec(
        repo = "sensepost/gowitness",
        tag = "3.2.2",
        assets = mapOf(
            Abi.LinuxX64 to ToolAsset(
                fileName = "gowitness-3.2.2-linux-amd64",
                type = ArchiveType.Raw,
                sha256 = "063ac21063ec96992a9bd7216bf05b3e96afa01a05e1a908490a2b42f573a12a",
            ),
            Abi.LinuxArm64 to ToolAsset(
                fileName = "gowitness-3.2.2-linux-arm64",
                type = ArchiveType.Raw,
                sha256 = "207f4abd2e6129f601346e44a3768e0549dd39a4498ee8602b1774b1a100c477",
            ),
            Abi.MacosX64 to ToolAsset(
                fileName = "gowitness-3.2.2-darwin-amd64",
                type = ArchiveType.Raw,
                sha256 = "c0edefd545c27b0bf187f7c72165e9cd7a829a7145cfd5a9c2a03ad18ab8540c",
            ),
            Abi.MacosArm64 to ToolAsset(
                fileName = "gowitness-3.2.2-darwin-arm64",
                type = ArchiveType.Raw,
                sha256 = "493652e8c19698284d3b91107147f76b3c8b68fdf455ade9b5684aa5b88246b1",
            ),
            Abi.WindowsX64 to ToolAsset(
                fileName = "gowitness-3.2.2-windows-amd64.exe",
                type = ArchiveType.Raw,
                sha256 = "081edf246f12964b9e449698a1746642f61244710b24ca5d0df9edf1e1102d5b",
            ),
            Abi.WindowsArm64 to ToolAsset(
                fileName = "gowitness-3.2.2-windows-arm64.exe",
                type = ArchiveType.Raw,
                sha256 = "b67168766447c9f67ec2205449275d88f6e16f547d16b444c80c49eaa392e0f0",
            ),
        ),
    ),
    "httpx" to ToolSpec(
        repo = "projectdiscovery/httpx",
        tag = "v1.13.1",
        assets = mapOf(
            Abi.LinuxX64 to ToolAsset(
                fileName = "httpx_1.13.1_linux_amd64.zip",
                type = ArchiveType.Zip,
                sha256 = "04c90929d8b20afec1ba859036beb86277cefa91e48adeff770137c9b37a9866",
                pathInArchive = "httpx",
            ),
            Abi.LinuxArm64 to ToolAsset(
                fileName = "httpx_1.13.1_linux_arm64.zip",
                type = ArchiveType.Zip,
                sha256 = "b31b6dab655705187cd739423125726f569286dbe11f320483e3352fa1a54e91",
                pathInArchive = "httpx",
            ),
            Abi.MacosX64 to ToolAsset(
                fileName = "httpx_1.13.1_macOS_amd64.zip",
                type = ArchiveType.Zip,
                sha256 = "bbd19f58af9a77f285a4792a2d45d5931f572616f912b6b213820549f989f337",
                pathInArchive = "httpx",
            ),
            Abi.MacosArm64 to ToolAsset(
                fileName = "httpx_1.13.1_macOS_arm64.zip",
                type = ArchiveType.Zip,
                sha256 = "9c4a98da3f6120cd0ad5f996df7830fd3b57378a03c22b718598976b0c88906f",
                pathInArchive = "httpx",
            ),
            Abi.WindowsX64 to ToolAsset(
                fileName = "httpx_1.13.1_windows_amd64.zip",
                type = ArchiveType.Zip,
                sha256 = "fcc86df0f8d72e98c9e14f2c43f8022f947edf08e90885124b1af04add69605e",
                pathInArchive = "httpx.exe",
            ),
            Abi.AndroidArm64 to ToolAsset(
                fileName = "httpx-android-arm64",
                type = ArchiveType.Raw,
                sha256 = "f7ccde361b43ad88984e0165e2aaa25bb3ea6db856c5c647da32238c1ca48e08",
                repo = ANDROID_HOST_REPO,
                tag = ANDROID_HOST_TAG,
            ),
        ),
    ),
    "naabu" to ToolSpec(
        repo = "projectdiscovery/naabu",
        tag = "v2.8.0",
        assets = mapOf(
            Abi.LinuxX64 to ToolAsset(
                fileName = "naabu_2.8.0_linux_amd64.zip",
                type = ArchiveType.Zip,
                sha256 = "6b93fd5d512fc571398cc1c3aae47afcd8573741a4cb9245ff6b30e88700b2e7",
                pathInArchive = "naabu",
            ),
            Abi.LinuxArm64 to ToolAsset(
                fileName = "naabu_2.8.0_linux_arm64.zip",
                type = ArchiveType.Zip,
                sha256 = "855d3d383183ff9d8549f889cfb4c0530882942973d1dfa7a19d34c0345901dc",
                pathInArchive = "naabu",
            ),
            Abi.MacosX64 to ToolAsset(
                fileName = "naabu_2.8.0_macOS_amd64.zip",
                type = ArchiveType.Zip,
                sha256 = "340acac0dfc54e0f6eca9ee371dade2d37bf10c70174807845971081e64f6a1f",
                pathInArchive = "naabu",
            ),
            Abi.MacosArm64 to ToolAsset(
                fileName = "naabu_2.8.0_macOS_arm64.zip",
                type = ArchiveType.Zip,
                sha256 = "1dddd4c93416643fcdf7c553cb49bd31c9108d00a391fd2bdfc92e448e081e0e",
                pathInArchive = "naabu",
            ),
            Abi.WindowsX64 to ToolAsset(
                fileName = "naabu_2.8.0_windows_amd64.zip",
                type = ArchiveType.Zip,
                sha256 = "ac93f42a05882be3c15dd19e367cd0776ca083af5f9ba1777b0b34c225207ef3",
                pathInArchive = "naabu.exe",
            ),
        ),
    ),
    "nuclei" to ToolSpec(
        repo = "projectdiscovery/nuclei",
        tag = "v3.11.1",
        assets = mapOf(
            Abi.LinuxX64 to ToolAsset(
                fileName = "nuclei_3.11.1_linux_amd64.zip",
                type = ArchiveType.Zip,
                sha256 = "ea63d4ae232808cd7c6bc00d0142428e231fab59dae01042246097d195835ab6",
                pathInArchive = "nuclei",
            ),
            Abi.LinuxArm64 to ToolAsset(
                fileName = "nuclei_3.11.1_linux_arm64.zip",
                type = ArchiveType.Zip,
                sha256 = "8044e3d9768ba0a744b2872c1a87e813006f013da97ca9f50f7661a4203bec07",
                pathInArchive = "nuclei",
            ),
            Abi.MacosX64 to ToolAsset(
                fileName = "nuclei_3.11.1_macOS_amd64.zip",
                type = ArchiveType.Zip,
                sha256 = "75c47ce11e9dbd4288a1c895ed85e3c4df9f4acb8237d6d178da6dccd1628f2a",
                pathInArchive = "nuclei",
            ),
            Abi.MacosArm64 to ToolAsset(
                fileName = "nuclei_3.11.1_macOS_arm64.zip",
                type = ArchiveType.Zip,
                sha256 = "7d7e291addd1fc29a9bf8d089afe878a9799b20229cbea2fb1693fc40fd4c5f0",
                pathInArchive = "nuclei",
            ),
            Abi.WindowsX64 to ToolAsset(
                fileName = "nuclei_3.11.1_windows_amd64.zip",
                type = ArchiveType.Zip,
                sha256 = "bb6cb9ff8939b753f6fcab06fd30a15f5bc61d8382a597871334c007a85ff9d2",
                pathInArchive = "nuclei.exe",
            ),
        ),
    ),
)
