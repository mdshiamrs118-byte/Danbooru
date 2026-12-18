package com.rs118.danbooru

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.BackoffPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Cloud storage: every download is also uploaded to a cloud account, with the same program Round Sync uses (rclone).
 * rclone is built for Android by the GitHub workflow, published as a release file, and downloaded by the app on demand.
 */
object Cloud {
    const val DEFAULT_PICTURES = "Pictures/Danbooru"
    const val DEFAULT_MOVIES = "Movies/Danbooru"

    @Serializable
    private data class Item(val file: String, val name: String, val sub: String = "", val video: Boolean = false)

    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private val queue = ArrayList<Item>()
    private var rclonePid: Process? = null

    var enabled by mutableStateOf(false)
        private set
    /** Name of the rclone remote the files go to. */
    var remote by mutableStateOf("")
        private set
    var pictures by mutableStateOf(DEFAULT_PICTURES)
        private set
    var movies by mutableStateOf(DEFAULT_MOVIES)
        private set
    var wifiOnly by mutableStateOf(false)
        private set
    /** Also keep each download on this phone. Off: downloads go only to the cloud. */
    var keepLocal by mutableStateOf(false)
        private set
    /** Files waiting to be uploaded. */
    var pending by mutableIntStateOf(0)
        private set
    var lastError by mutableStateOf("")
    var lastOk by mutableStateOf("")

    private val spool get() = File(app.filesDir, "cloud_spool").apply { mkdirs() }
    private val queueFile get() = File(spool, "queue.json")
    private val binary get() = File(File(app.filesDir, "engine"), "rclone")
    private val config get() = File(app.filesDir, "rclone.conf")

    /** True once the engine (rclone) has been downloaded or installed. */
    var installed by mutableStateOf(false)
        private set
    /** 0..1 while the engine downloads, -1 otherwise. */
    var engineProgress by mutableStateOf(-1f)
        private set
    val available: Boolean get() = installed && ::app.isInitialized && binary.exists()
    val ready: Boolean get() = available && enabled && remote.isNotBlank()

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        prefs = app.getSharedPreferences("danbooru", Context.MODE_PRIVATE)
        installed = binary.let { it.exists() && it.length() > 1_000_000 }
        enabled = prefs.getBoolean("cloud_on", false)
        remote = prefs.getString("cloud_remote", "").orEmpty()
        pictures = prefs.getString("cloud_pictures", DEFAULT_PICTURES).orEmpty()
        movies = prefs.getString("cloud_movies", DEFAULT_MOVIES).orEmpty()
        wifiOnly = prefs.getBoolean("cloud_wifi", false)
        keepLocal = prefs.getBoolean("cloud_keep", false)
        synchronized(lock) {
            runCatching { json.decodeFromString(ListSerializer(Item.serializer()), queueFile.readText()) }
                .getOrNull()?.filter { File(spool, it.file).exists() }?.let { queue.addAll(it) }
            pending = queue.size
        }
    }

    fun changeEnabled(v: Boolean) { enabled = v; prefs.edit().putBoolean("cloud_on", v).apply(); if (v) schedule(false) }
    fun changeKeepLocal(v: Boolean) { keepLocal = v; prefs.edit().putBoolean("cloud_keep", v).apply() }

    /** True when downloads should go only to the cloud. */
    val cloudOnly: Boolean get() = ready && !keepLocal

    /** Uploads one file right now and waits. True when it arrived. */
    fun uploadDirect(src: File, name: String, video: Boolean): Boolean {
        val r = rcloneRun(listOf("copyto", src.path, target(video) + "/" + name, "--transfers", "1", "--retries", "2",
            "--low-level-retries", "5", "--contimeout", "30s", "--timeout", "5m"))
        return if (r.code == 0) { lastError = ""; lastOk = name; true }
        else { lastError = r.err.lines().lastOrNull { it.isNotBlank() }?.take(300) ?: "rclone stopped with code ${r.code}"; false }
    }

    fun changeRemote(v: String) { remote = v; prefs.edit().putString("cloud_remote", v).apply() }
    fun changePictures(v: String) { pictures = clean(v); prefs.edit().putString("cloud_pictures", pictures).apply() }
    fun changeMovies(v: String) { movies = clean(v); prefs.edit().putString("cloud_movies", movies).apply() }
    fun changeWifiOnly(v: Boolean) { wifiOnly = v; prefs.edit().putBoolean("cloud_wifi", v).apply(); schedule(true) }

    /** A folder path inside the cloud: no leading or trailing slash, no backslashes. Empty means the top. */
    private fun clean(p: String) = p.replace('\\', '/').split('/').map { it.trim() }.filter { it.isNotEmpty() && it != "." && it != ".." }.joinToString("/")

    private fun folderOf(video: Boolean, sub: String): String {
        val base = if (video) movies else pictures
        return listOf(clean(base), clean(sub)).filter { it.isNotEmpty() }.joinToString("/")
    }

    /** "remote:folder" for a picture or a video. */
    fun target(video: Boolean, sub: String = ""): String = "$remote:${folderOf(video, sub)}"

    // ---------------------------------------------------------------- uploading

    /** Copies [src] into the upload queue (the original is left alone) and starts uploading. */
    fun enqueue(src: File, name: String, video: Boolean, sub: String = "", start: Boolean = true) {
        if (!ready || !src.exists()) return
        val spooled = "${System.nanoTime()}-${name}"
        val ok = runCatching { src.copyTo(File(spool, spooled), overwrite = true) }.isSuccess
        if (!ok) return
        synchronized(lock) {
            queue.add(Item(spooled, name, sub, video))
            save()
        }
        if (start) kick()
    }

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private val uploadLock = kotlinx.coroutines.sync.Mutex()

    /** Uploads right now, from inside the app. Some phones hold background work back for a long time, so this doesn't wait for it. */
    fun kick() {
        if (!ready) return
        scope.launch {
            if (!uploadAll()) schedule(false)   // failed: try again later in the background
        }
    }

    private fun save() {   // lock held
        runCatching { queueFile.writeText(json.encodeToString(ListSerializer(Item.serializer()), queue)) }
        pending = queue.size
    }

    /** Starts (or restarts) the background upload. [replace] also restarts one that is running. */
    fun schedule(replace: Boolean) {
        if (!::app.isInitialized) return
        val req = OneTimeWorkRequestBuilder<CloudUploadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(app).enqueueUniqueWork(
            "cloud_upload", if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, req,
        )
    }

    /** Uploads everything in the queue. Returns false when something failed and should be tried again later. */
    internal suspend fun uploadAll(): Boolean = withContext(Dispatchers.IO) { uploadLock.withLock { uploadLocked() } }

    private fun uploadLocked(): Boolean {
        if (!ready) return true
        while (true) {
            val item = synchronized(lock) { queue.firstOrNull() } ?: break
            val f = File(spool, item.file)
            if (!f.exists()) { synchronized(lock) { queue.remove(item); save() }; continue }
            val dest = target(item.video, item.sub) + "/" + item.name
            val r = rcloneRun(listOf("copyto", f.path, dest, "--transfers", "1", "--retries", "2", "--low-level-retries", "5",
                "--contimeout", "30s", "--timeout", "5m"))
            if (r.code != 0) {
                lastError = r.err.lines().lastOrNull { it.isNotBlank() }?.take(300) ?: "rclone stopped with code ${r.code}"
                return false
            }
            f.delete()
            synchronized(lock) { queue.remove(item); save() }
            lastError = ""
            lastOk = item.name
        }
        return true
    }

    /** Drops everything that is waiting (the files are deleted). */
    fun clearQueue() {
        synchronized(lock) {
            queue.forEach { File(spool, it.file).delete() }
            queue.clear(); save()
        }
        lastError = ""
    }

    // ---------------------------------------------------------------- rclone

    class Result(val code: Int, val out: String, val err: String)

    // Android 10+ does not let an app run a program from its own storage directly, but the system loader can load it
    private val loader: String get() = if (android.os.Process.is64Bit()) "/system/bin/linker64" else "/system/bin/linker"

    private fun command(args: List<String>): List<String> = listOf(loader, binary.path, "--config", config.path) + args

    /** Which file of the release suits this phone. */
    val engineName: String get() = if (android.os.Process.is64Bit()) "rclone-arm64-v8a" else "rclone-armeabi-v7a"

    const val DEFAULT_ENGINE_URL = "https://github.com/mdshiamrs118-byte/Danbooru/releases/download/rclone-engine/"

    var engineUrl: String
        get() = prefs.getString("cloud_engine_url", DEFAULT_ENGINE_URL).orEmpty().ifBlank { DEFAULT_ENGINE_URL }
        set(v) { prefs.edit().putString("cloud_engine_url", v.trim()).apply() }

    private fun looksLikeProgram(f: File): Boolean = f.length() > 1_000_000 &&
        runCatching { f.inputStream().use { i -> ByteArray(4).also { i.read(it) } } }.getOrNull()
            ?.contentEquals(byteArrayOf(0x7f, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte())) == true

    /** Runs the new file once to be sure this phone can use it. Null when fine, else the reason. */
    private fun check(): String? {
        val r = rcloneRun(listOf("version"), 60)
        return if (r.code == 0 && r.out.contains("rclone")) null
        else "This phone can't run the engine: " + (r.err.lines().lastOrNull { it.isNotBlank() } ?: "code ${r.code}")
    }

    private fun finishInstall(tmp: File): String? {
        if (!looksLikeProgram(tmp)) { tmp.delete(); return "That isn't the cloud engine for Android" }
        val dir = binary.parentFile!!.apply { mkdirs() }
        val target = binary
        target.delete()
        if (!tmp.renameTo(target)) { tmp.copyTo(target, overwrite = true); tmp.delete() }
        target.setReadable(true, false); target.setExecutable(true, false)
        installed = true
        val problem = check()
        if (problem != null) { removeEngine(); return problem }
        return null
    }

    /** Downloads the engine for this phone from [engineUrl] and checks it. Null when fine, else the reason. */
    suspend fun downloadEngine(): String? = withContext(Dispatchers.IO) {
        val dir = File(app.filesDir, "engine").apply { mkdirs() }
        val tmp = File(dir, "download.part")
        try {
            engineProgress = 0f
            val base = engineUrl.let { if (it.endsWith("/")) it else "$it/" }
            val wanted = runCatching { DanbooruApi.fetchText(base + engineName + ".sha256").trim().lowercase().take(64) }.getOrNull()
            DanbooruApi.download(base + engineName, tmp, 0) { done, total ->
                engineProgress = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
            }
            if (wanted != null && wanted.length == 64) {
                val md = java.security.MessageDigest.getInstance("SHA-256")
                tmp.inputStream().use { i -> val buf = ByteArray(65536); while (true) { val n = i.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
                val got = md.digest().joinToString("") { "%02x".format(it) }
                if (got != wanted) { tmp.delete(); return@withContext "The download is damaged. Try again." }
            }
            finishInstall(tmp)
        } catch (e: kotlinx.coroutines.CancellationException) {
            tmp.delete(); throw e
        } catch (e: Exception) {
            tmp.delete()
            "Couldn't download it (${e.message}). If the project is private, use \"Install from a file\"."
        } finally {
            engineProgress = -1f
        }
    }

    /** Installs the engine from a file the user picked. Null when fine, else the reason. */
    suspend fun installEngine(uri: Uri): String? = withContext(Dispatchers.IO) {
        val dir = File(app.filesDir, "engine").apply { mkdirs() }
        val tmp = File(dir, "download.part")
        try {
            app.contentResolver.openInputStream(uri)?.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } } ?: return@withContext "Couldn't open that file"
            finishInstall(tmp)
        } catch (e: Exception) {
            tmp.delete(); "Couldn't read that file (${e.message})"
        }
    }

    /** The installed engine's version line, or null. */
    suspend fun engineVersion(): String? = withContext(Dispatchers.IO) {
        if (!available) return@withContext null
        rcloneRun(listOf("version"), 30).out.lines().firstOrNull { it.isNotBlank() }
    }

    /** Deletes the engine and switches uploading off. Accounts stay set up. */
    fun removeEngine() {
        File(app.filesDir, "engine").deleteRecursively()
        installed = false
        changeEnabled(false)
    }

    /** Runs rclone to the end. Output is read on the way so a full pipe can't stop it. */
    fun rcloneRun(args: List<String>, timeoutSec: Long = 600): Result {
        if (!available) return Result(-1, "", "The cloud engine is not installed")
        return try {
            val pb = ProcessBuilder(command(args))
            pb.environment()["TMPDIR"] = app.cacheDir.absolutePath
            pb.environment()["RCLONE_LOCAL_NO_SET_MODTIME"] = "true"
            pb.environment()["HOME"] = app.filesDir.absolutePath
            pb.environment()["GOMAXPROCS"] = "2"   // keep the phone responsive while uploading
            val p = pb.start()
            var out = ""
            var err = ""
            val t1 = Thread { out = p.inputStream.bufferedReader().readText() }.apply { start() }
            val t2 = Thread { err = p.errorStream.bufferedReader().readText() }.apply { start() }
            if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) { p.destroyForcibly(); t1.join(2000); t2.join(2000); return Result(-2, out, "Timed out") }
            t1.join(); t2.join()
            Result(p.exitValue(), out, err)
        } catch (e: Exception) {
            Result(-1, "", e.message ?: "Couldn't start rclone")
        }
    }

    /** The accounts that are set up: name to type. */
    suspend fun remotes(): Map<String, String> = withContext(Dispatchers.IO) {
        val r = rcloneRun(listOf("config", "dump"), 60)
        if (r.code != 0) return@withContext emptyMap()
        runCatching {
            (json.parseToJsonElement(r.out) as JsonObject).mapValues { (_, v) ->
                ((v as? JsonObject)?.get("type") as? JsonPrimitive)?.content.orEmpty()
            }
        }.getOrDefault(emptyMap())
    }

    suspend fun deleteRemote(name: String) = withContext(Dispatchers.IO) {
        rcloneRun(listOf("config", "delete", name), 60)
        if (remote == name) { changeRemote(""); changeEnabled(false) }
    }

    /** Makes the folder (and so checks that the account works). Null when fine, else the reason. */
    suspend fun test(video: Boolean): String? = withContext(Dispatchers.IO) {
        val r = rcloneRun(listOf("mkdir", target(video)), 120)
        if (r.code == 0) null else r.err.lines().lastOrNull { it.isNotBlank() }?.take(300) ?: "Failed (code ${r.code})"
    }

    private val oauth = Regex("go to the following link: (\\S+)")

    /**
     * Creates an account. For sign-in types, rclone starts a small local web page and prints its address; that page is
     * opened in the browser and this returns when the sign-in is done. Null when fine, else the reason.
     */
    suspend fun createRemote(name: String, type: String, options: List<Pair<String, String>>, onWaiting: () -> Unit): String? =
        withContext(Dispatchers.IO) {
            if (!available) return@withContext "The cloud engine is not installed"
            // only one sign-in can use the local port at a time
            rclonePid?.destroy()
            val args = buildList {
                add("config"); add("create"); add(name); add(type)
                options.forEach { (k, v) -> add(k); add(v) }
                add("--obscure")
            }
            try {
                val pb = ProcessBuilder(command(args))
                pb.environment()["TMPDIR"] = app.cacheDir.absolutePath
                pb.environment()["HOME"] = app.filesDir.absolutePath
                val p = pb.start()
                rclonePid = p
                val err = StringBuilder()
                val t1 = Thread { p.inputStream.bufferedReader().readText() }.apply { start() }
                val t2 = Thread {
                    // keep reading to the end, or rclone gets a broken pipe when it logs
                    p.errorStream.bufferedReader().forEachLine { line ->
                        err.appendLine(line)
                        oauth.find(line)?.groupValues?.get(1)?.let { url ->
                            onWaiting()
                            runCatching {
                                app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        }
                    }
                }.apply { start() }
                if (!p.waitFor(5, TimeUnit.MINUTES)) { p.destroyForcibly(); return@withContext "Sign-in took too long" }
                t1.join(); t2.join()
                if (p.exitValue() == 0) null
                else err.lines().lastOrNull { it.isNotBlank() }?.take(300) ?: "Failed (code ${p.exitValue()})"
            } catch (e: Exception) {
                e.message ?: "Couldn't start rclone"
            } finally {
                rclonePid = null
            }
        }

    /** Stops a sign-in that is waiting. */
    fun cancelSignIn() { rclonePid?.destroy() }
}

class CloudUploadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Cloud.init(applicationContext)
        return if (Cloud.uploadAll()) Result.success() else Result.retry()
    }
}
