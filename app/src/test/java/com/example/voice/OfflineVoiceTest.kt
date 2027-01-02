package com.example.voice

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OfflineVoiceTest {
    @get:Rule val temp = TemporaryFolder()
    private val pack = ModelPack(
        "https://example.invalid/model.bin",
        "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    )

    @Test fun verifiedReplacementAndDeletion() = runBlocking {
        val models = LocalAsrModelManager(temp.root)
        assertNull(models.verified("hi", pack))
        models.install("hi", pack, "abc".byteInputStream())
        assertEquals(3L, models.storageBytes("hi"))
        assertEquals(0L, models.storageBytes("en"))
        assertTrue(runCatching { models.install("hi", pack, "bad".byteInputStream()) }.isFailure)
        val file = requireNotNull(models.verified("hi", pack))
        assertEquals("abc", file.readText())
        assertEquals("asr_models/hi/model.bin", file.relativeTo(temp.root).invariantSeparatorsPath)
        file.writeText("modified")
        assertNull(models.verified("hi", pack))
        assertTrue(models.removePack("hi"))
        assertEquals(0L, models.storageBytes("hi"))
    }

    @Test fun rejectsUnknownLanguageAndInvalidPack() = runBlocking {
        val models = LocalAsrModelManager(temp.root)
        assertTrue(runCatching { models.removePack("../hi") }.isFailure)
        assertTrue(runCatching { pack.copy(sha256 = "bad") }.isFailure)
        assertTrue(runCatching { pack.copy(url = "file:///model") }.isFailure)
    }

    private class Engine(val ready: Boolean, val missing: Boolean = false) : OnDeviceAsrEngine {
        var releases = 0
        var starts = 0
        override val isModelReady get() = ready
        override suspend fun initializeModel(): Boolean {
            if (missing) throw UnsatisfiedLinkError()
            return ready
        }
        override suspend fun startListening(): Boolean { starts++; return ready }
        override suspend fun awaitEnd() = Unit
        override suspend fun stopAndTranscribe() = "  sample text  "
        override fun release() { releases++ }
    }

    @Test fun missingLibraryAndMissingModelUseOfflineService() = runBlocking {
        for (missing in listOf(true, false)) {
            val native = Engine(false, missing)
            val device = Engine(true)
            val engine = OfflineAsrSession(native, device)
            assertTrue(engine.initializeModel())
            assertTrue(engine.startListening())
            assertEquals(0, native.starts)
            assertEquals(1, device.starts)
            assertEquals("sample text", engine.stopAndTranscribe())
            engine.release()
            engine.release()
            assertEquals(1, device.releases)
            assertFalse(engine.isModelReady)
        }
    }

    @Test fun unavailableServiceLeavesKeyboardAndNoFakeText() = runBlocking {
        val engine = OfflineAsrSession(Engine(false), Engine(false))
        assertFalse(engine.initializeModel())
        assertFalse(engine.startListening())
        assertEquals("", engine.stopAndTranscribe())
        assertEquals("Draft नमस्ते", appendDictation("Draft ", " नमस्ते "))
    }

    @Test fun verifiedNativeTakesPrecedence() = runBlocking {
        val native = Engine(true)
        val service = Engine(true)
        val engine = OfflineAsrSession(native, service)
        assertTrue(engine.initializeModel())
        assertTrue(engine.startListening())
        assertEquals(0, service.starts)
        engine.release()
        assertFalse(engine.startListening())
    }
}
