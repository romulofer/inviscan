package io.github.romulofer.inviscan

import android.content.Context
import java.io.File
import io.github.romulofer.inviscan.platform.JvmAesGcmCipher
import io.github.romulofer.inviscan.platform.JvmFileSystem
import io.github.romulofer.inviscan.platform.JvmHttpTransport
import io.github.romulofer.inviscan.platform.JvmProcessRunner
import io.github.romulofer.inviscan.platform.JvmSystemDnsResolver
import io.github.romulofer.inviscan.platform.JvmToolPlatform
import io.github.romulofer.inviscan.platform.KeyValueStore
import io.github.romulofer.inviscan.platform.Os
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.util.Abi
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class AndroidEnv(context: Context) : PlatformEnv {
    override val os = Os.Android
    override val abi = Abi.AndroidArm64
    override val documentsDir: String = (context.getExternalFilesDir("Documents") ?: context.filesDir).path
    override val supportDir: String = context.filesDir.path
    override val tempDir: String = context.cacheDir.path
    /** A wordlist do ffuf é copiada dos assets para `<filesDir>/wordlists/ffuf/` (ver [installWordlist]). */
    override val executableDir: String? = context.filesDir.path
    override val workingDir: String = context.filesDir.path

    /** Onde o sistema extrai as `lib<tool>.so` do APK; único local executável no Android 10+. */
    override val androidNativeLibDir: String = context.applicationInfo.nativeLibraryDir
}

/** Copia a wordlist do ffuf dos assets para o armazenamento do app, se ausente ou de tamanho diferente. */
private fun installWordlist(context: Context) {
    val dest = File(context.filesDir, "wordlists/ffuf/wordlist.txt")
    context.assets.open("wordlists/ffuf/wordlist.txt").use { input ->
        dest.parentFile?.mkdirs()
        val bytes = input.readBytes()
        if (!dest.exists() || dest.length() != bytes.size.toLong()) dest.writeBytes(bytes)
    }
}

/** [KeyValueStore] sobre SharedPreferences. */
class SharedPreferencesKeyValueStore(context: Context) : KeyValueStore {
    private val prefs = context.getSharedPreferences("inviscan", Context.MODE_PRIVATE)
    private val listSerializer = ListSerializer(String.serializer())

    override fun getString(key: String) = prefs.getString(key, null)
    override fun putString(key: String, value: String) = prefs.edit().putString(key, value).apply()
    override fun remove(key: String) = prefs.edit().remove(key).apply()
    override fun getStringList(key: String): List<String>? =
        prefs.getString(key, null)?.let { runCatching { Json.decodeFromString(listSerializer, it) }.getOrNull() }

    override fun putStringList(key: String, value: List<String>) =
        prefs.edit().putString(key, Json.encodeToString(listSerializer, value)).apply()
}

fun createAndroidContainer(context: Context): AppContainer {
    installWordlist(context)
    return buildAndroidContainer(context)
}

private fun buildAndroidContainer(context: Context): AppContainer {
    val prefs = SharedPreferencesKeyValueStore(context)
    return AppContainer(
        env = AndroidEnv(context),
        fs = JvmFileSystem(),
        processes = JvmProcessRunner(),
        http = JvmHttpTransport(),
        toolPlatform = JvmToolPlatform(),
        prefs = prefs,
        systemDns = JvmSystemDnsResolver(),
        cipher = JvmAesGcmCipher(),
        notifier = AndroidNotifier(context) { AppContainer.stringsOf(prefs) },
    )
}
