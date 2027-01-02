package com.example.voice

import java.io.ByteArrayOutputStream
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TelegramSpeechTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun coversAllLanguagesOnceAndNamesThePreview() {
        val languages = TelegramSpeech.groups.flatMap { it.codes }
        assertEquals(13, languages.size)
        assertEquals(voiceLanguages.toSet(), languages.toSet())
        assertEquals("en-US", TelegramSpeech.language("en"))
        assertEquals("Coming soon", HomeworkPreview.soon("en"))
        for (code in languages) {
            assertTrue(HomeworkPreview.title(code).isNotBlank())
            if (code != "en") assertFalse(HomeworkPreview.soon(code) == "Coming soon")
            assertTrue(TelegramSpeech.hints(code).isNotEmpty())
        }
        assertEquals(5, TelegramSpeech.groups.size)
        assertEquals(33782443L, TelegramSpeech.group("hi").speech.bytes + TelegramSpeech.vad.bytes)
    }

    @Test fun redirectsStayOnTrustedHttpsHosts() {
        assertTrue(safeModelUrl(URL(TelegramSpeech.group("ta").speech.url)))
        assertTrue(safeModelUrl(URL("https://cas-bridge.xethub.hf.co/path")))
        assertFalse(safeModelUrl(URL("https://huggingface.co.example.com/path")))
        assertFalse(safeModelUrl(URL("https://user@huggingface.co/path")))
        assertFalse(safeModelUrl(URL("http://huggingface.co/path")))
    }

    @Test fun verifiedGzipIsSharedAndBadReplacementPreservesExistingFile() = runBlocking {
        val manager = LocalAsrModelManager(temp.root)
        val text = "offline school".toByteArray()
        val output = ByteArrayOutputStream()
        GZIPOutputStream(output).use { it.write(text) }
        val data = output.toByteArray()
        fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        val pack = ModelPack("https://huggingface.co/test.gz", sha(text), data.size.toLong(), sha(data))
        manager.install("mr", pack, data.inputStream())
        assertEquals(text.size.toLong(), manager.storageBytes("hi"))
        assertEquals(0L, manager.storageBytes("bn"))
        for (bad in listOf(pack.copy(packedHash = sha(text)), pack.copy(sha256 = sha(data)), pack.copy(bytes = 1))) {
            assertTrue(runCatching { manager.install("hi", bad, data.inputStream()) }.isFailure)
        }
        assertEquals("offline school", manager.verified("ur", pack)?.readText())
        assertTrue(manager.removePack("hi"))
        assertEquals(0L, manager.storageBytes("mr"))
        assertFalse(temp.root.walk().any { it.extension == "part" })
    }
}
