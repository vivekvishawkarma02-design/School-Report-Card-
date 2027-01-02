package com.example.voice

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

// Session methods run on Main. Implementations move model I/O, capture and inference off Main.
internal interface OnDeviceAsrEngine {
    val isModelReady: Boolean
    suspend fun initializeModel(): Boolean
    suspend fun startListening(): Boolean
    suspend fun awaitEnd()
    suspend fun stopAndTranscribe(): String
    fun release()
}

// Each session is single-use. Fail closed to keyboard input, never a network recognizer.
internal class OfflineAsrSession(
    private val native: OnDeviceAsrEngine,
    private val platform: OnDeviceAsrEngine
) : OnDeviceAsrEngine {
    private var selected: OnDeviceAsrEngine? = null
    private var closed = false
    override val isModelReady get() = selected?.isModelReady == true

    override suspend fun initializeModel(): Boolean {
        if (closed) return false
        for (engine in listOf(native, platform)) {
            val ready = try {
                engine.initializeModel()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: LinkageError) {
                false
            } catch (_: Exception) {
                false
            }
            if (closed) return false
            if (ready && engine.isModelReady) {
                selected = engine
                return true
            }
        }
        return false
    }

    override suspend fun startListening(): Boolean = selected?.startListening() == true
    override suspend fun awaitEnd() {
        withTimeoutOrNull(30000L) { selected?.awaitEnd() }
    }
    override suspend fun stopAndTranscribe(): String =
        selected?.stopAndTranscribe()?.trim().orEmpty()

    override fun release() {
        if (closed) return
        closed = true
        selected = null
        native.release()
        platform.release()
    }
}
