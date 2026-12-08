package com.lagradost.cloudstream4.desktop

import com.lagradost.cloudstream3.InternalAPI
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.plugins.BasePlugin
import com.lagradost.cloudstream3.plugins.Plugin as AndroidPlugin
import android.content.Context
import com.googlecode.d2j.dex.Dex2jar
import com.googlecode.d2j.reader.MultiDexFileReader
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream4.viewmodels.DigestPair
import com.lagradost.cloudstream4.viewmodels.Plugin
import com.lagradost.cloudstream4.viewmodels.PluginDownloadSource
import com.lagradost.cloudstream4.viewmodels.PluginInfo
import com.lagradost.cloudstream4.viewmodels.PluginStatus
import com.lagradost.cloudstream4.viewmodels.RepositoryInfo
import com.lagradost.cloudstream4.viewmodels.RepositoryManager
import kotlinx.collections.immutable.toPersistentList
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI
import java.net.HttpURLConnection
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.prefs.Preferences
import java.util.zip.ZipFile
import java.net.URLClassLoader

/**
 * JVM desktop implementation of the shared extension repository contract.
 *
 * CloudStream's published Android extensions are commonly DEX-based. This loader deliberately
 * accepts JVM class files/JARs only; it never pretends that Android DEX or Android framework
 * dependencies can execute in a desktop JVM.
 */
@OptIn(InternalAPI::class)
class DesktopRepositoryManager : RepositoryManager {
    @Serializable
    private data class RepoManifest(
        val iconUrl: String? = null,
        val name: String,
        val description: String? = null,
        val manifestVersion: Int = 1,
        val pluginLists: List<String> = emptyList(),
    )

    @Serializable
    private data class SitePlugin(
        val url: String,
        val status: Int = 1,
        val version: Int = 1,
        val apiVersion: Int = 1,
        val name: String,
        val internalName: String,
        val authors: List<String> = emptyList(),
        val description: String? = null,
        val repositoryUrl: String? = null,
        val tvTypes: List<String>? = null,
        val language: String? = null,
        val iconUrl: String? = null,
        val fileSize: Long? = null,
        val fileHash: String? = null,
    )

    private data class LoadedPlugin(
        val file: java.io.File,
        val instance: BasePlugin,
        val loader: URLClassLoader,
    )

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val preferences = Preferences.userRoot().node("CloudStream/WindowsDesktop")
    private val dataRoot =
        System.getenv("APPDATA")?.takeIf { it.isNotBlank() }?.let { java.io.File(it, "CloudStream") }
            ?: java.io.File(System.getProperty("user.home"), ".cloudstream")
    private val extensionRoot = java.io.File(dataRoot, "Extensions")
    private val cacheRoot = java.io.File(dataRoot, "extension-runtime")
    private val loaded = linkedMapOf<String, LoadedPlugin>()
    private val repositoriesKey = "repositories-v1"

    override fun getRepositories(): List<RepositoryInfo> = synchronized(preferences) {
        val raw = preferences.get(repositoriesKey, "[]")
        runCatching { json.decodeFromString<List<RepositoryInfoJson>>(raw).map { it.toInfo() } }
            .getOrDefault(emptyList())
    }

    override suspend fun getPlugins(
        repository: RepositoryInfo,
        repositoryUuid: kotlin.uuid.Uuid
    ): Pair<RepositoryInfo, List<Plugin>> = withContext(Dispatchers.IO) {
        val manifestUrl = normalizeRepositoryUrl(repository.url)
        val manifest = fetchJson<RepoManifest>(manifestUrl)
        require(manifest.pluginLists.size <= 10) {
            "Repository contains too many plugin lists (maximum 10)."
        }
        val refreshed = RepositoryInfo(
            iconUrl = manifest.iconUrl,
            name = manifest.name,
            url = manifestUrl,
            description = manifest.description,
        )
        val plugins = manifest.pluginLists.flatMap { listUrl ->
            val resolvedListUrl = parseUri(manifestUrl).resolve(parseUri(listUrl)).toString()
            fetchJson<List<SitePlugin>>(resolvedListUrl).map { item ->
                val installedFile = pluginFile(manifestUrl, item.internalName)
                val language = item.language?.trim()?.takeIf(String::isNotEmpty)
                val loadFailure = if (installedFile.isFile && verifyDigest(installedFile, DigestPair.parse(item.fileHash))) {
                    runCatching { loadJvmPlugin(installedFile) }.exceptionOrNull()
                } else {
                    null
                }
                val installedLocation = if (installedFile.isFile && loadFailure == null &&
                    runCatching { loaded.containsKey(installedFile.absolutePath) }.getOrDefault(false)
                ) installedFile.absolutePath else null
                Plugin(
                    info = PluginInfo(
                        name = item.name,
                        internalName = item.internalName,
                        version = item.version,
                        tvTypes = item.tvTypes.orEmpty().mapNotNull {
                            runCatching { TvType.valueOf(it) }.getOrNull()
                        }.toPersistentList(),
                        authors = item.authors.toPersistentList(),
                        status = item.status,
                        iconUrl = item.iconUrl,
                        language = language,
                        description = item.description,
                        repositoryUrl = item.repositoryUrl,
                    ),
                    source = PluginDownloadSource(
                        size = item.fileSize,
                        internalName = item.internalName,
                        pluginUrl = parseUri(resolvedListUrl).resolve(parseUri(item.url)).toString(),
                        repositoryUrl = manifestUrl,
                        digest = DigestPair.parse(item.fileHash),
                    ),
                    status = loadFailure?.let { PluginStatus.Failed(it) } ?: PluginStatus.Idle,
                    downloadLocation = installedLocation,
                    repository = repositoryUuid,
                )
            }
        }
        updateRepositoryInfo(refreshed)
        refreshed to plugins
    }

    override fun getLocalPlugins(localUuid: kotlin.uuid.Uuid): List<Plugin> {
        // Repository-managed packages live in subdirectories. Only show manually placed
        // top-level packages here to avoid duplicate entries in the local and repo lists.
        return extensionRoot.listFiles()
            .orEmpty()
            .filter { it.isFile && it.extension.equals("cs3", ignoreCase = true) }
            .mapNotNull { file ->
                val manifest = readManifest(file) ?: return@mapNotNull null
                runCatching { loadJvmPlugin(file) }.getOrNull() ?: return@mapNotNull null
                Plugin(
                    info = PluginInfo(
                        name = manifest.name ?: file.nameWithoutExtension,
                        internalName = file.nameWithoutExtension,
                        version = manifest.version ?: 0,
                        tvTypes = emptyList<TvType>().toPersistentList(),
                        authors = emptyList<String>().toPersistentList(),
                        status = 1,
                        iconUrl = null,
                        language = null,
                        description = null,
                        repositoryUrl = null,
                    ),
                    source = null,
                    status = PluginStatus.Idle,
                    downloadLocation = file.absolutePath,
                    repository = localUuid,
                )
            }
    }

    override suspend fun deletePlugin(location: String) = withContext(Dispatchers.IO) {
        unload(location)
        java.io.File(location).delete()
        Unit
    }

    override suspend fun deleteRepository(repository: RepositoryInfo) = withContext(Dispatchers.IO) {
        val repoUrl = normalizeRepositoryUrl(repository.url)
        val next = getRepositories().filterNot { it.url == repoUrl }
        saveRepositories(next)
        val repoDir = java.io.File(extensionRoot, safeName(repoUrl))
        repoDir.listFiles()?.forEach { unload(it.absolutePath) }
        repoDir.deleteRecursively()
        Unit
    }

    override suspend fun downloadPlugin(
        source: PluginDownloadSource,
        downloadProgress: (Long, Long?) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val target = pluginFile(source.repositoryUrl, source.internalName)
        if (target.exists() && verifyDigest(target, source.digest)) {
            loadJvmPlugin(target)
            return@withContext target.absolutePath
        }

        target.parentFile?.mkdirs()
        val temporary = java.io.File.createTempFile("cloudstream-", ".download", dataRoot.apply { mkdirs() })
        try {
            val connection = parseUri(source.pluginUrl).toURL().openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 20_000
            connection.readTimeout = 180_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "CloudStream-Windows")
            try {
                require(connection.responseCode in 200..299) {
                    "Extension download failed: HTTP ${connection.responseCode}"
                }
                connection.inputStream.use { input ->
                    temporary.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            total += read
                            downloadProgress(total, source.size)
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            require(verifyDigest(temporary, source.digest)) {
                "Extension checksum did not match the repository manifest."
            }
            try {
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            temporary.delete()
        }
        loadJvmPlugin(target)
        target.absolutePath
    }

    override suspend fun updateRepositoryInfo(repository: RepositoryInfo) {
        val repositories = getRepositories().filterNot { it.url == repository.url } + repository
        saveRepositories(repositories)
    }

    private fun saveRepositories(repositories: List<RepositoryInfo>) = synchronized(preferences) {
        val stored = repositories.map {
            RepositoryInfoJson(it.name, it.url, it.iconUrl, it.description)
        }
        preferences.put(repositoriesKey, json.encodeToString(stored))
        preferences.flush()
    }

    private fun normalizeRepositoryUrl(value: String): String {
        val input = value.trim()
        val uri = parseUri(input)
        require(uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)) {
            "Enter a full repository URL beginning with https://"
        }
        require(!uri.host.isNullOrBlank()) { "Repository URL must include a valid host name." }
        return uri.toString()
    }

    /**
     * Repository manifests are third-party data and sometimes contain literal spaces in
     * package filenames. Quote those spaces before java.net.URI parses the URL. Existing
     * percent-escapes are left untouched, so already-encoded URLs are not double-encoded.
     */
    private fun parseUri(value: String): URI = URI(value.trim().replace(" ", "%20"))

    private inline fun <reified T> fetchJson(url: String): T {
        val connection = parseUri(url).toURL().openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 20_000
        connection.readTimeout = 45_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "CloudStream-Windows")
        try {
            require(connection.responseCode in 200..299) {
                "Repository request failed: HTTP ${connection.responseCode} ($url)"
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return json.decodeFromString(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun pluginFile(repositoryUrl: String, internalName: String): java.io.File =
        java.io.File(java.io.File(extensionRoot, safeName(repositoryUrl)), "${safeName(internalName)}.cs3")

    private fun safeName(value: String): String {
        val cleaned = value.replace(Regex("[^A-Za-z0-9._-]"), "_").take(90)
        return "${cleaned.ifBlank { "extension" }}-${value.hashCode().toUInt().toString(16)}"
    }

    private fun verifyDigest(file: java.io.File, expected: DigestPair?): Boolean {
        if (expected == null) return true
        val digest = MessageDigest.getInstance(expected.algorithm.uppercase().replace("-", ""))
        val actual = file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
            digest.digest()
        }
        return actual.contentEquals(expected.digest)
    }

    private fun readManifest(file: java.io.File): BasePlugin.Manifest? = runCatching {
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("manifest.json") ?: error("manifest.json missing")
            zip.getInputStream(entry).bufferedReader().use {
                json.decodeFromString<BasePlugin.Manifest>(it.readText())
            }
        }
    }.getOrNull()

    private fun loadJvmPlugin(file: java.io.File) {
        if (loaded.containsKey(file.absolutePath)) return
        val manifest = readManifest(file) ?: throw IllegalArgumentException(
            "This extension has no readable manifest.json."
        )
        require(manifest.requiresResources.not()) {
            "This extension requires Android APK resources, which are not available in the Windows runtime."
        }
        val extracted = java.io.File(cacheRoot, safeName(file.absolutePath))
        extracted.mkdirs()
        val classpath = mutableListOf<java.io.File>()
        ZipFile(file).use { zip ->
            val entries = zip.entries()
            val dexFiles = mutableListOf<java.io.File>()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val entryName = entry.name.substringAfterLast('/')
                val isDex = Regex("classes(\\d*)\\.dex", RegexOption.IGNORE_CASE).matches(entryName)
                if (isDex) {
                    val out = java.io.File(extracted, entryName)
                    zip.getInputStream(entry).use { input -> out.outputStream().use(input::copyTo) }
                    dexFiles += out
                } else if (entry.name == "classes.jar" ||
                    entry.name.startsWith("libs/") && entry.name.endsWith(".jar", ignoreCase = true)
                ) {
                    val out = java.io.File(extracted, entry.name.replace('/', '_'))
                    zip.getInputStream(entry).use { input -> out.outputStream().use(input::copyTo) }
                    classpath += out
                }
            }

            // CloudStream .cs3 packages contain Dalvik bytecode. Translate each DEX file
            // to JVM bytecode before creating the isolated plugin class loader.
            dexFiles.sortedBy { it.name }.forEach { dexFile ->
                val jarFile = java.io.File(extracted, dexFile.nameWithoutExtension + "-jvm.jar")
                val reader = MultiDexFileReader.open(Files.readAllBytes(dexFile.toPath()))
                Dex2jar.from(reader).to(jarFile.toPath())
                require(jarFile.isFile && jarFile.length() > 0L) {
                    "Could not convert " + dexFile.name + " to JVM bytecode."
                }
                classpath += jarFile
            }

            if (classpath.isEmpty()) {
                // Some JVM extension archives place .class files directly in the outer archive.
                classpath += file
            }
            require(classpath.isNotEmpty()) {
                "The extension archive contains no JVM classes or supported DEX files."
            }
        }
        val loader = URLClassLoader(classpath.map { it.toURI().toURL() }.toTypedArray(), BasePlugin::class.java.classLoader)
        try {
            val className = requireNotNull(manifest.pluginClassName) { "Plugin manifest is missing pluginClassName." }
            val pluginClass = loader.loadClass(className)
            require(BasePlugin::class.java.isAssignableFrom(pluginClass)) {
                "Plugin class does not extend CloudStream BasePlugin."
            }
            val instance = pluginClass.getDeclaredConstructor().newInstance() as BasePlugin
            instance.filename = file.absolutePath
            // Android CloudStream plugins override load(Context); pure JVM plugins
            // continue to use the cross-platform BasePlugin.load() entry point.
            if (instance is AndroidPlugin) {
                instance.load(Context())
            } else {
                instance.load()
            }
            loaded[file.absolutePath] = LoadedPlugin(file, instance, loader)
        } catch (error: Throwable) {
            runCatching { loader.close() }
            throw IllegalStateException(
                "Could not load this extension in the Windows JVM. It may depend on Android APIs or Android-only libraries: ${error.message}",
                error
            )
        }
    }

    private fun unload(location: String) {
        val plugin = loaded.remove(location) ?: return
        runCatching { plugin.instance.beforeUnload() }
        APIHolder.apis.filter { it.sourcePlugin == location }.forEach(APIHolder::removePluginMapping)
        runCatching { plugin.loader.close() }
    }

    @Serializable
    private data class RepositoryInfoJson(
        val name: String,
        val url: String,
        val iconUrl: String? = null,
        val description: String? = null,
    ) {
        fun toInfo() = RepositoryInfo(iconUrl, name, url, description)
    }
}
