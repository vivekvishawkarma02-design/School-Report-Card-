package com.example

import com.example.data.cloud.ReadMeter
import com.example.data.cloud.SharedListenerCache
import com.example.data.cloud.SharedListenerKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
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
class SharedCollectionListenersTest {

    @Test
    fun threeSubscribersAttachOnlyOneUpstreamListener() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cacheScope = CoroutineScope(SupervisorJob() + dispatcher)
        val cache = SharedListenerCache<List<String>>(
            parentScope = cacheScope,
            stopTimeoutMillis = 5_000L
        )

        val upstreamAttachCount = AtomicInteger(0)
        val upstreamCloseCount = AtomicInteger(0)
        val source = MutableStateFlow(listOf("rcp_1", "rcp_2"))

        val key = SharedListenerKey(
            orgId = "org_alpha",
            collectionPath = "organisations/org_alpha/feeReceipts",
            queryKey = "ALL"
        )

        fun sharedFlow() = cache.getOrCreate(key) {
            callbackFlow {
                upstreamAttachCount.incrementAndGet()
                val job = launch {
                    source.collect { trySend(it) }
                }
                awaitClose {
                    job.cancel()
                    upstreamCloseCount.incrementAndGet()
                }
            }
        }

        val received1 = mutableListOf<List<String>>()
        val received2 = mutableListOf<List<String>>()
        val received3 = mutableListOf<List<String>>()

        val sub1 = backgroundScope.launch(dispatcher) { sharedFlow().collect { received1 += it } }
        val sub2 = backgroundScope.launch(dispatcher) { sharedFlow().collect { received2 += it } }
        val sub3 = backgroundScope.launch(dispatcher) { sharedFlow().collect { received3 += it } }

        runCurrent()

        assertEquals("Expected exactly 1 upstream listener for 3 subscribers", 1, upstreamAttachCount.get())
        assertEquals(0, upstreamCloseCount.get())
        assertEquals(listOf(listOf("rcp_1", "rcp_2")), received1)
        assertEquals(listOf(listOf("rcp_1", "rcp_2")), received2)
        assertEquals(listOf(listOf("rcp_1", "rcp_2")), received3)

        source.value = listOf("rcp_1", "rcp_2", "rcp_3")
        runCurrent()

        assertEquals(1, upstreamAttachCount.get())
        assertEquals(listOf("rcp_1", "rcp_2", "rcp_3"), received1.last())
        assertEquals(listOf("rcp_1", "rcp_2", "rcp_3"), received2.last())
        assertEquals(listOf("rcp_1", "rcp_2", "rcp_3"), received3.last())

        sub1.cancel()
        sub2.cancel()
        sub3.cancel()
        cache.clearAll()
    }

    @Test
    fun upstreamListenerClosesAfterStopTimeoutWhenLastSubscriberLeaves() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cacheScope = CoroutineScope(SupervisorJob() + dispatcher)
        val cache = SharedListenerCache<String>(
            parentScope = cacheScope,
            stopTimeoutMillis = 5_000L
        )

        val upstreamAttachCount = AtomicInteger(0)
        val upstreamCloseCount = AtomicInteger(0)
        val key = SharedListenerKey(
            orgId = "org_alpha",
            collectionPath = "organisations/org_alpha/teachers",
            queryKey = "ALL"
        )

        val flow = cache.getOrCreate(key) {
            callbackFlow {
                upstreamAttachCount.incrementAndGet()
                trySend("teachers_v1")
                awaitClose {
                    upstreamCloseCount.incrementAndGet()
                }
            }
        }

        val sub1 = backgroundScope.launch(dispatcher) { flow.collect {} }
        val sub2 = backgroundScope.launch(dispatcher) { flow.collect {} }
        runCurrent()
        assertEquals(1, upstreamAttachCount.get())
        assertEquals(0, upstreamCloseCount.get())

        // First subscriber leaves; 1 subscriber still active -> upstream stays open even past 5s
        sub1.cancel()
        runCurrent()
        advanceTimeBy(6_000L)
        runCurrent()
        assertEquals(0, upstreamCloseCount.get())

        // Last subscriber leaves -> stays open before 5000ms, closes after 5000ms
        sub2.cancel()
        runCurrent()
        advanceTimeBy(4_900L)
        runCurrent()
        assertEquals("Upstream listener must remain open before stopTimeoutMillis elapses", 0, upstreamCloseCount.get())

        advanceTimeBy(200L)
        runCurrent()
        assertEquals("Upstream listener must close after stopTimeoutMillis elapses", 1, upstreamCloseCount.get())

        cache.clearAll()
    }

    @Test
    fun changingOrgIdClosesPreviousOrgListenerAndNeverLeaksOldOrgData() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cacheScope = CoroutineScope(SupervisorJob() + dispatcher)
        val cache = SharedListenerCache<String>(
            parentScope = cacheScope,
            stopTimeoutMillis = 5_000L
        )

        val orgAClosed = AtomicInteger(0)
        val orgAAttachCount = AtomicInteger(0)

        val keyOrgA = SharedListenerKey(
            orgId = "org_A",
            collectionPath = "organisations/org_A/feeStructures",
            queryKey = "ALL"
        )
        val keyOrgB = SharedListenerKey(
            orgId = "org_B",
            collectionPath = "organisations/org_B/feeStructures",
            queryKey = "ALL"
        )

        val flowA1 = cache.getOrCreate(keyOrgA) {
            callbackFlow {
                val attempt = orgAAttachCount.incrementAndGet()
                trySend("ORG_A_SECRET_DATA_v$attempt")
                awaitClose { orgAClosed.incrementAndGet() }
            }
        }

        val collectedA = mutableListOf<String>()
        val subA = backgroundScope.launch(dispatcher) { flowA1.collect { collectedA += it } }
        runCurrent()
        assertEquals(listOf("ORG_A_SECRET_DATA_v1"), collectedA)
        assertEquals(0, orgAClosed.get())

        // Switch to org_B -> org_A's listener scope must be cancelled and evicted immediately
        val flowB = cache.getOrCreate(keyOrgB) {
            callbackFlow {
                trySend("ORG_B_DATA")
                awaitClose {}
            }
        }
        val firstB = flowB.first()
        runCurrent()

        assertEquals("ORG_B_DATA", firstB)
        assertFalse("Org B subscriber must never see Org A data", firstB.contains("ORG_A"))
        assertEquals("Org A upstream listener must close immediately on org switch", 1, orgAClosed.get())

        subA.cancel()

        // If user later switches back to org_A, old cached replay v1 must not leak; a fresh listener attaches
        val flowA2 = cache.getOrCreate(keyOrgA) {
            callbackFlow {
                val attempt = orgAAttachCount.incrementAndGet()
                trySend("ORG_A_FRESH_v$attempt")
                awaitClose {}
            }
        }
        val freshA = flowA2.first()
        assertEquals("ORG_A_FRESH_v2", freshA)
        assertEquals(2, orgAAttachCount.get())

        cache.clearAll()
    }

    @Test
    fun newSubscriberWhileActiveImmediatelyReceivesLatestCachedSnapshotViaReplay() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cacheScope = CoroutineScope(SupervisorJob() + dispatcher)
        val cache = SharedListenerCache<String>(
            parentScope = cacheScope,
            stopTimeoutMillis = 5_000L
        )

        val upstreamAttachCount = AtomicInteger(0)
        val source = MutableStateFlow("snapshot_initial")
        val key = SharedListenerKey(
            orgId = "org_alpha",
            collectionPath = "organisations/org_alpha/schools/sch_1/students",
            queryKey = "ALL"
        )

        fun sharedFlow() = cache.getOrCreate(key) {
            callbackFlow {
                upstreamAttachCount.incrementAndGet()
                val job = launch {
                    source.collect { trySend(it) }
                }
                awaitClose { job.cancel() }
            }
        }

        val firstSubEvents = mutableListOf<String>()
        val sub1 = backgroundScope.launch(dispatcher) {
            sharedFlow().collect { firstSubEvents += it }
        }
        runCurrent()
        assertEquals(listOf("snapshot_initial"), firstSubEvents)

        // Update upstream snapshot while sub1 is active
        source.value = "snapshot_updated_latest"
        runCurrent()
        assertEquals(listOf("snapshot_initial", "snapshot_updated_latest"), firstSubEvents)

        // Late subscriber joins while listener is active -> immediately receives "snapshot_updated_latest"
        val lateSubEvents = mutableListOf<String>()
        val sub2 = backgroundScope.launch(dispatcher) {
            sharedFlow().collect { lateSubEvents += it }
        }
        runCurrent()

        assertEquals("Late subscriber must immediately get replay=1 latest snapshot", listOf("snapshot_updated_latest"), lateSubEvents)
        assertEquals("No second upstream listener should be attached for late subscriber", 1, upstreamAttachCount.get())

        sub1.cancel()
        sub2.cancel()
        cache.clearAll()
    }

    @Test
    fun debugReadMeterCountsSnapshotSizesOncePerUpstreamEmission() = runTest {
        ReadMeter.resetForDebug()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cacheScope = CoroutineScope(SupervisorJob() + dispatcher)
        val cache = SharedListenerCache<List<Int>>(
            parentScope = cacheScope,
            stopTimeoutMillis = 5_000L,
            onSnapshotSize = { path, size -> ReadMeter.recordSnapshot(path, size) }
        )

        val key = SharedListenerKey(
            orgId = "org_1",
            collectionPath = "organisations/org_1/feeReceipts",
            queryKey = "ALL"
        )
        val flow = cache.getOrCreate(
            key = key,
            sizeExtractor = { it.size }
        ) {
            callbackFlow {
                trySend(listOf(1, 2, 3, 4))
                awaitClose {}
            }
        }

        val s1 = backgroundScope.launch(dispatcher) { flow.collect {} }
        val s2 = backgroundScope.launch(dispatcher) { flow.collect {} }
        runCurrent()

        if (BuildConfig.DEBUG) {
            val counts = ReadMeter.snapshotCountsForDebug()
            assertEquals(4L, counts["feeReceipts"])
            assertTrue(ReadMeter.buildSummaryLine().contains("feeReceipts=4 docs (1x)"))
        }

        s1.cancel()
        s2.cancel()
        cache.clearAll()
        ReadMeter.resetForDebug()
    }
}
