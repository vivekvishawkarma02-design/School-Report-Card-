package com.example

import com.example.ui.ModuleDemandRegistry
import com.example.ui.ModuleKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class ModuleDemandRegistryTest {

    @Test
    fun twoAcquiresAttachOnlyOneUpstreamListener() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val registryScope = CoroutineScope(SupervisorJob() + dispatcher)
        val registry = ModuleDemandRegistry(
            scope = registryScope,
            gracePeriodMillis = ModuleDemandRegistry.DEFAULT_GRACE_PERIOD_MS
        )

        val attachCount = AtomicInteger(0)
        val closeCount = AtomicInteger(0)

        val collectorJob = backgroundScope.launch(dispatcher) {
            registry.activeModules
                .map { ModuleKey.AUDIT_LOG in it }
                .distinctUntilChanged()
                .flatMapLatest { active ->
                    if (!active) {
                        emptyFlow()
                    } else {
                        callbackFlow {
                            attachCount.incrementAndGet()
                            trySend(listOf("log_1"))
                            awaitClose { closeCount.incrementAndGet() }
                        }
                    }
                }
                .collect {}
        }

        runCurrent()
        assertEquals("No upstream listener should attach before acquire()", 0, attachCount.get())

        registry.acquire(ModuleKey.AUDIT_LOG)
        runCurrent()
        assertEquals(1, registry.refCountFor(ModuleKey.AUDIT_LOG))
        assertTrue(registry.isActive(ModuleKey.AUDIT_LOG))
        assertEquals(1, attachCount.get())

        // Second caller acquires the same module -> refCount=2, still only 1 upstream listener
        registry.acquire(ModuleKey.AUDIT_LOG)
        runCurrent()
        assertEquals(2, registry.refCountFor(ModuleKey.AUDIT_LOG))
        assertEquals("Two acquires must share a single upstream listener", 1, attachCount.get())
        assertEquals(0, closeCount.get())

        collectorJob.cancel()
        registry.clear()
    }

    @Test
    fun releaseStaysOpenDuring30sGracePeriodAndClosesAfter30s() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val registryScope = CoroutineScope(SupervisorJob() + dispatcher)
        val registry = ModuleDemandRegistry(
            scope = registryScope,
            gracePeriodMillis = 30_000L
        )

        val attachCount = AtomicInteger(0)
        val closeCount = AtomicInteger(0)

        val collectorJob = backgroundScope.launch(dispatcher) {
            registry.activeModules
                .map { ModuleKey.SESSION_BACKUP in it }
                .distinctUntilChanged()
                .flatMapLatest { active ->
                    if (!active) {
                        emptyFlow()
                    } else {
                        callbackFlow {
                            attachCount.incrementAndGet()
                            trySend("session_snapshot")
                            awaitClose { closeCount.incrementAndGet() }
                        }
                    }
                }
                .collect {}
        }

        registry.acquire(ModuleKey.SESSION_BACKUP)
        registry.acquire(ModuleKey.SESSION_BACKUP)
        runCurrent()
        assertEquals(1, attachCount.get())

        // Releasing 1 of 2 callers keeps module active even past 30s
        registry.release(ModuleKey.SESSION_BACKUP)
        runCurrent()
        advanceTimeBy(35_000L)
        runCurrent()
        assertTrue(registry.isActive(ModuleKey.SESSION_BACKUP))
        assertEquals(0, closeCount.get())

        // Releasing the last caller starts the 30s grace timer
        registry.release(ModuleKey.SESSION_BACKUP)
        runCurrent()
        assertEquals(0, registry.refCountFor(ModuleKey.SESSION_BACKUP))
        assertTrue("Module must remain active immediately after release", registry.isActive(ModuleKey.SESSION_BACKUP))

        advanceTimeBy(29_900L)
        runCurrent()
        assertTrue("Module must remain active at 29.9s (inside 30s grace)", registry.isActive(ModuleKey.SESSION_BACKUP))
        assertEquals(0, closeCount.get())

        advanceTimeBy(200L)
        runCurrent()
        assertFalse("Module must deactivate after 30s grace period", registry.isActive(ModuleKey.SESSION_BACKUP))
        assertEquals("Upstream listener must close after 30s grace period", 1, closeCount.get())

        collectorJob.cancel()
        registry.clear()
    }

    @Test
    fun reAcquireInsideGracePeriodCancelsPendingTeardownWithoutReconnect() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val registryScope = CoroutineScope(SupervisorJob() + dispatcher)
        val registry = ModuleDemandRegistry(
            scope = registryScope,
            gracePeriodMillis = 30_000L
        )

        val attachCount = AtomicInteger(0)
        val closeCount = AtomicInteger(0)

        val collectorJob = backgroundScope.launch(dispatcher) {
            registry.activeModules
                .map { ModuleKey.SIGNATURE in it }
                .distinctUntilChanged()
                .flatMapLatest { active ->
                    if (!active) {
                        emptyFlow()
                    } else {
                        callbackFlow {
                            attachCount.incrementAndGet()
                            trySend("sig_v1")
                            awaitClose { closeCount.incrementAndGet() }
                        }
                    }
                }
                .collect {}
        }

        registry.acquire(ModuleKey.SIGNATURE)
        runCurrent()
        assertEquals(1, attachCount.get())

        // Release and wait 15s (halfway through grace window)
        registry.release(ModuleKey.SIGNATURE)
        runCurrent()
        advanceTimeBy(15_000L)
        runCurrent()
        assertTrue(registry.isActive(ModuleKey.SIGNATURE))
        assertEquals(0, closeCount.get())

        // Re-acquire inside 30s window -> cancels pending teardown timer
        registry.acquire(ModuleKey.SIGNATURE)
        runCurrent()
        advanceTimeBy(45_000L)
        runCurrent()

        assertTrue("Re-acquired module must stay active past original 30s deadline", registry.isActive(ModuleKey.SIGNATURE))
        assertEquals("Upstream listener must NOT reconnect when re-acquired inside grace period", 1, attachCount.get())
        assertEquals("Upstream listener must NEVER close when re-acquired inside grace period", 0, closeCount.get())

        collectorJob.cancel()
        registry.clear()
    }

    @Test
    fun clearImmediatelyDeactivatesAllModulesAndClosesUpstreamListeners() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val registryScope = CoroutineScope(SupervisorJob() + dispatcher)
        val registry = ModuleDemandRegistry(
            scope = registryScope,
            gracePeriodMillis = 30_000L
        )

        val attachCount = AtomicInteger(0)
        val closeCount = AtomicInteger(0)

        val collectorJob = backgroundScope.launch(dispatcher) {
            registry.activeModules
                .map { ModuleKey.SALARY in it }
                .distinctUntilChanged()
                .flatMapLatest { active ->
                    if (!active) {
                        emptyFlow()
                    } else {
                        callbackFlow {
                            attachCount.incrementAndGet()
                            trySend("salary_snapshot")
                            awaitClose { closeCount.incrementAndGet() }
                        }
                    }
                }
                .collect {}
        }

        registry.acquire(ModuleKey.SALARY, ModuleKey.STOCK, ModuleKey.CERTIFICATES)
        runCurrent()
        assertEquals(1, attachCount.get())
        assertEquals(setOf(ModuleKey.SALARY, ModuleKey.STOCK, ModuleKey.CERTIFICATES), registry.activeModules.value)

        // Logout / org switch -> clear() immediately cancels timers and detaches listeners
        registry.clear()
        runCurrent()

        assertTrue("activeModules must be empty immediately after clear()", registry.activeModules.value.isEmpty())
        assertEquals(0, registry.refCountFor(ModuleKey.SALARY))
        assertEquals("Upstream listener must close immediately on clear() without waiting 30s", 1, closeCount.get())

        collectorJob.cancel()
    }

    @Test
    fun cachedSnapshotIsPreservedAcrossReleaseAndReAcquireWithoutEmptyFlash() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val registryScope = CoroutineScope(SupervisorJob() + dispatcher)
        val registry = ModuleDemandRegistry(
            scope = registryScope,
            gracePeriodMillis = 30_000L
        )

        val snapshotState = MutableStateFlow<List<String>>(emptyList())
        val upstreamSource = MutableStateFlow(listOf("cert_1", "cert_2"))
        val attachCount = AtomicInteger(0)
        val closeCount = AtomicInteger(0)

        val collectorJob = backgroundScope.launch(dispatcher) {
            registry.activeModules
                .map { ModuleKey.CERTIFICATES in it }
                .distinctUntilChanged()
                .flatMapLatest { active ->
                    if (!active) {
                        emptyFlow()
                    } else {
                        callbackFlow {
                            attachCount.incrementAndGet()
                            val j = launch { upstreamSource.collect { trySend(it) } }
                            awaitClose {
                                j.cancel()
                                closeCount.incrementAndGet()
                            }
                        }
                    }
                }
                .collect { snapshotState.value = it }
        }

        // Open screen -> acquires CERTIFICATES -> receives initial snapshot
        registry.acquire(ModuleKey.CERTIFICATES)
        runCurrent()
        assertEquals(listOf("cert_1", "cert_2"), snapshotState.value)
        assertEquals(1, attachCount.get())

        // Leave screen -> grace period expires -> upstream closes, but snapshotState keeps cached value!
        registry.release(ModuleKey.CERTIFICATES)
        advanceTimeBy(31_000L)
        runCurrent()
        assertEquals(1, closeCount.get())
        assertEquals(
            "Cached snapshot must remain intact after listener detaches so reopening never flashes empty",
            listOf("cert_1", "cert_2"),
            snapshotState.value
        )

        // Re-open screen -> fresh listener attaches and delivers updated snapshot seamlessly
        upstreamSource.value = listOf("cert_1", "cert_2", "cert_3")
        registry.acquire(ModuleKey.CERTIFICATES)
        runCurrent()
        assertEquals(2, attachCount.get())
        assertEquals(listOf("cert_1", "cert_2", "cert_3"), snapshotState.value)

        collectorJob.cancel()
        registry.clear()
    }

    @Test
    fun withDemandAcquiresDuringBlockAndReleasesOnCompletionOrError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val registryScope = CoroutineScope(SupervisorJob() + dispatcher)
        val registry = ModuleDemandRegistry(
            scope = registryScope,
            gracePeriodMillis = 30_000L
        )

        val result = registry.withDemand(ModuleKey.SIGNATURE, ModuleKey.SESSION_BACKUP) {
            assertTrue(registry.isActive(ModuleKey.SIGNATURE))
            assertTrue(registry.isActive(ModuleKey.SESSION_BACKUP))
            assertEquals(1, registry.refCountFor(ModuleKey.SIGNATURE))
            "pdf_ready"
        }

        assertEquals("pdf_ready", result)
        assertEquals(0, registry.refCountFor(ModuleKey.SIGNATURE))
        assertTrue("Still active inside grace window right after withDemand", registry.isActive(ModuleKey.SIGNATURE))

        advanceTimeBy(30_100L)
        runCurrent()
        assertFalse(registry.isActive(ModuleKey.SIGNATURE))
        assertFalse(registry.isActive(ModuleKey.SESSION_BACKUP))

        registry.clear()
    }

    @Test
    fun batch2ModuleKeysSupportRefCountingGracePeriodAndClear() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val registryScope = CoroutineScope(SupervisorJob() + dispatcher)
        val registry = ModuleDemandRegistry(
            scope = registryScope,
            gracePeriodMillis = 30_000L
        )

        val batch2Keys = listOf(
            ModuleKey.MEMBERS_ADMIN,
            ModuleKey.DELETED_USERS,
            ModuleKey.CO_SCHOLASTIC_TERM,
            ModuleKey.MARK_EDIT_LOGS,
            ModuleKey.TIMETABLE_ADMIN,
            ModuleKey.TEACHER_ATTENDANCE,
            ModuleKey.STUDENT_ATTENDANCE_LOGS
        )

        batch2Keys.forEach { key ->
            assertFalse("Batch-2 key $key must start inactive on cold open", registry.isActive(key))
        }

        registry.acquire(*batch2Keys.toTypedArray())
        runCurrent()
        assertEquals(batch2Keys.toSet(), registry.activeModules.value)

        // Release TEACHER_ATTENDANCE and re-acquire inside 30s grace window
        registry.release(ModuleKey.TEACHER_ATTENDANCE)
        advanceTimeBy(20_000L)
        runCurrent()
        assertTrue(registry.isActive(ModuleKey.TEACHER_ATTENDANCE))
        registry.acquire(ModuleKey.TEACHER_ATTENDANCE)
        advanceTimeBy(25_000L)
        runCurrent()
        assertTrue(registry.isActive(ModuleKey.TEACHER_ATTENDANCE))

        // Release MEMBERS_ADMIN and verify deactivation after 30s grace window
        registry.release(ModuleKey.MEMBERS_ADMIN)
        advanceTimeBy(30_100L)
        runCurrent()
        assertFalse(registry.isActive(ModuleKey.MEMBERS_ADMIN))
        assertTrue(registry.isActive(ModuleKey.CO_SCHOLASTIC_TERM))

        // clear() immediately drops all remaining batch-2 keys
        registry.clear()
        runCurrent()
        assertTrue(registry.activeModules.value.isEmpty())
    }
}

