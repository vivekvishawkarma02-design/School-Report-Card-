package com.example.voice

import java.io.File
import java.io.InputStream
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal val voiceLanguages = "en hi mr gu bn ta te kn ml pa or as ur".split(" ")

internal data class ModelPack(
    val url: String,
    val sha256: String,
    val bytes: Long = 0,
    val packedHash: String? = null
) {
    init {
        val digest = Regex("[a-fA-F0-9]{64}")
        require(digest.matches(sha256))
        if (packedHash != null) require(digest.matches(packedHash) && bytes in 1L..MAX_BYTES)
        val location = URL(url)
        require(location.protocol == "https" && location.host.isNotBlank() && location.userInfo == null)
    }
}

private const val MAX_BYTES = 64L * 1024 * 1024
private val packLock = Mutex()
private const val VAD = "_vad"

internal fun safeModelUrl(url: URL): Boolean {
    val host = url.host.lowercase()
    return url.protocol == "https" && url.userInfo == null && url.port in listOf(-1, 443) &&
        (host == "huggingface.co" || host.endsWith(".huggingface.co") || host.endsWith(".hf.co"))
}

// All disk and network work is called from IO. One dictionary per language group, one VAD per app.
internal class LocalAsrModelManager(filesDir: File) {
    private val root = File(filesDir, "asr_models")
    private fun file(code: String): File {
        require(code in voiceLanguages || code == VAD)
        val folder = if (code == VAD) VAD else TelegramSpeech.group(code).directory
        return File(File(root, folder), "model.bin")
    }

    fun storageBytes(code: String): Long = file(code).length()
    fun detectorBytes(): Long = file(VAD).length()
    private fun File.removeModelFile(): Boolean = !exists() || (isFile && delete())

    suspend fun removePack(code: String): Boolean = packLock.withLock {
        require(code in voiceLanguages)
        val ok = file(code).removeModelFile()
        if (TelegramSpeech.groups.none { file(it.directory).exists() }) {
            return@withLock file(VAD).removeModelFile() && ok
        }
        ok
    }

    suspend fun verified(code: String, pack: ModelPack): File? {
        val model = file(code)
        if (!model.isFile || model.length() !in 1L..MAX_BYTES) return null
        val hash = model.inputStream().use { transfer(it) { _, _ -> } }
        return model.takeIf { hash.equals(pack.sha256, ignoreCase = true) }
    }

    suspend fun detector(): File? = verified(VAD, TelegramSpeech.vad)

    suspend fun download(code: String, progress: (Long, Long) -> Unit) = packLock.withLock {
        val pack = TelegramSpeech.group(code).speech
        val vad = TelegramSpeech.vad
        val needed = buildList {
            if (detector() == null) add(VAD to vad)
            if (verified(code, pack) == null) add(code to pack)
        }
        val total = needed.sumOf { it.second.bytes }
        var completed = 0L
        try {
            for ((name, part) in needed) {
                fetch(name, part) { received -> progress(completed + received, total) }
                completed += part.bytes
            }
        } finally {
            if (TelegramSpeech.groups.none { file(it.directory).exists() }) file(VAD).removeModelFile()
        }
    }

    private suspend fun fetch(code: String, pack: ModelPack, progress: (Long) -> Unit) {
        var url = URL(pack.url)
        repeat(5) {
            currentCoroutineContext().ensureActive()
            require(safeModelUrl(url))
            val client = url.openConnection() as HttpsURLConnection
            try {
                client.connectTimeout = 12000
                client.readTimeout = 30000
                client.instanceFollowRedirects = false
                client.useCaches = false
                client.setRequestProperty("Accept-Encoding", "identity")
                when (client.responseCode) {
                    301, 302, 303, 307, 308 -> url = URL(url, requireNotNull(client.getHeaderField("Location")))
                    200 -> {
                        val size = client.contentLengthLong
                        check(size < 0 || size == pack.bytes)
                        client.inputStream.use { install(code, pack, it, progress) }
                        return
                    }
                    else -> error("Model unavailable")
                }
            } finally {
                client.disconnect()
            }
        }
        error("Too many redirects")
    }

    suspend fun install(code: String, pack: ModelPack, source: InputStream, progress: (Long) -> Unit = {}) {
        val target = file(code)
        val folder = requireNotNull(target.parentFile)
        check(folder.isDirectory || folder.mkdirs() || folder.isDirectory)
        val part = File.createTempFile("pack", ".part", folder)
        try {
            val packed = MessageDigest.getInstance("SHA-256")
            var received = 0L
            val input = if (pack.packedHash == null) source else {
                val limited = object : DigestInputStream(source, packed) {
                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        val n = super.read(b, off, len)
                        if (n > 0) countBytes(n)
                        return n
                    }
                    override fun read(): Int = super.read().also { if (it >= 0) countBytes(1) }
                    private fun countBytes(n: Int) {
                        received += n
                        check(received <= pack.bytes)
                        if (received % 262144 < n || received == pack.bytes) progress(received)
                    }
                }
                GZIPInputStream(limited, 32768)
            }
            val hash = input.use { raw ->
                part.outputStream().use { out ->
                    transfer(raw) { bytes, count -> out.write(bytes, 0, count) }
                }
            }
            currentCoroutineContext().ensureActive()
            if (pack.packedHash != null) {
                check(received == pack.bytes && packed.hex().equals(pack.packedHash, true))
            }
            check(hash.equals(pack.sha256, true)) { "Model checksum mismatch" }
            check(part.renameTo(target))
        } finally {
            part.removeModelFile()
        }
    }

    private fun MessageDigest.hex() = digest().joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

    private suspend fun transfer(source: InputStream, consume: (ByteArray, Int) -> Unit): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = DigestInputStream(source, digest)
        val buffer = ByteArray(32768)
        var bytes = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            bytes += count
            check(bytes <= MAX_BYTES)
            consume(buffer, count)
        }
        check(bytes > 0)
        return digest.hex()
    }
}
