package com.example.voice

import java.io.File
import java.io.InputStream
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal val voiceLanguages = "en hi mr gu bn ta te kn ml pa or as ur".split(" ")

internal data class ModelPack(val url: String, val sha256: String) {
    init {
        require(sha256.matches(Regex("[a-fA-F0-9]{64}")))
        val location = URL(url)
        require(location.protocol == "https" && location.host.isNotBlank() && location.userInfo == null)
    }
}

// Call on Dispatchers.IO. Only a checksum from the app's trusted catalog is accepted.
internal class LocalAsrModelManager(filesDir: File) {
    private val root = File(filesDir, "asr_models")

    private fun file(code: String): File {
        require(code in voiceLanguages)
        return File(File(root, code), "model.bin")
    }

    fun storageBytes(code: String): Long = file(code).length()

    private fun File.removeModelFile(): Boolean = isFile && delete()

    fun removePack(code: String): Boolean {
        val pack = file(code)
        return !pack.exists() || pack.removeModelFile()
    }

    suspend fun verified(code: String, pack: ModelPack): File? {
        val model = file(code)
        if (!model.isFile || model.length() !in 1L..MAX_BYTES) return null
        val hash = model.inputStream().use { transfer(it) { _, _ -> } }
        return model.takeIf { hash.equals(pack.sha256, ignoreCase = true) }
    }

    suspend fun download(code: String, pack: ModelPack) {
        val connection = URL(pack.url).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 10000
            connection.readTimeout = 15000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            check(connection.responseCode == 200 && connection.contentLengthLong <= MAX_BYTES)
            connection.inputStream.use { install(code, pack, it) }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun install(code: String, pack: ModelPack, source: InputStream) {
        val target = file(code)
        val folder = requireNotNull(target.parentFile)
        check(folder.isDirectory || folder.mkdirs() || folder.isDirectory)
        val part = File.createTempFile("pack", ".part", folder)
        try {
            val hash = part.outputStream().use { out ->
                transfer(source) { bytes, count -> out.write(bytes, 0, count) }
            }
            currentCoroutineContext().ensureActive()
            check(hash.equals(pack.sha256, ignoreCase = true)) { "Model checksum mismatch" }
            check(part.renameTo(target))
        } finally {
            part.removeModelFile()
        }
    }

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
        return digest.digest().joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    }

    private companion object {
        const val MAX_BYTES = 64L * 1024 * 1024
    }
}
