package ir.namyranservice.customer.data

import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test

class NativeCustomerSessionTest {
    private val now = 1_800_000_000L
    private val owner = "09120000000"
    private val another = "09120000001"
    private val id = "a".repeat(32)
    private val deadline = now + NativeCustomerPair.CUSTOMER_ABSOLUTE_SECONDS

    @Test fun exactWireShapeAndExpiryBoundsFailClosed() {
        assertNull(NativeCustomerPair.parse("invalid", refresh('b'), now + 30, deadline))
        assertNull(NativeCustomerPair.parse(access('a'), refresh('b', "c".repeat(32)), now + 30, deadline))
        assertNull(NativeCustomerPair.parse(access('a'), refresh('b'), deadline + 1, deadline))
        assertFalse(pair('a', 'b', now + 901).canAcceptIssuedAt(now))
        assertFalse(pair('a', 'b', now + 30, deadline + 1).canAcceptIssuedAt(now))
        assertFalse(pair('a', 'b', now).canAcceptIssuedAt(now))
        val pair = pair('a', 'b', now + 900)
        assertTrue(pair.canAcceptIssuedAt(now))
        assertFalse(pair.toString().contains(pair.accessToken))
        assertFalse(pair.toString().contains(pair.refreshToken))
    }

    @Test fun ownerIsBoundAndRestartCrossesAbsoluteDeadlineWithoutRotation() {
        val store = MemoryVault()
        val rotating = NativeCustomerRefresh { throw AssertionError("Unexpected rotation") }
        val original = NativeCustomerSessionCoordinator(store, rotating)
        val issued = pair('a', 'b', now + 900)
        assertTrue(original.installAfterInteractive(owner, NativeCustomerIssuedPair(issued, now)))
        val restarted = NativeCustomerSessionCoordinator(store, rotating)
        assertNull(restarted.usableAccess(another, now))
        assertEquals(issued.accessToken, restarted.usableAccess(owner, now))
        assertNull(restarted.usableAccess(owner, deadline))
        assertNull(store.load())
    }

    @Test fun concurrentRefreshUsesOneRequestAndAtomicPersistedPair() {
        val vault = MemoryVault()
        val current = pair('a', 'b', now + 100)
        val fresh = pair('c', 'd', now + 800)
        val rotations = AtomicInteger()
        val coordinator = NativeCustomerSessionCoordinator(vault, NativeCustomerRefresh { secret ->
            assertNull("Persisted old pair must be gone before the request", vault.load())
            assertEquals(current.refreshToken, secret)
            rotations.incrementAndGet()
            NativeCustomerIssuedPair(fresh, now + 80)
        })
        assertTrue(coordinator.installAfterInteractive(owner, NativeCustomerIssuedPair(current, now)))
        val workers = Executors.newFixedThreadPool(2)
        val gate = CountDownLatch(1)
        try {
            val results = List(2) {
                workers.submit<String?> {
                    assertTrue(gate.await(3, TimeUnit.SECONDS))
                    coordinator.usableAccess(owner, now + 80)
                }
            }
            gate.countDown()
            results.forEach { assertEquals(fresh.accessToken, it.get(3, TimeUnit.SECONDS)) }
            assertEquals(1, rotations.get())
            val stored = vault.load()!!.pair
            assertEquals(fresh.accessToken, stored.accessToken)
            assertEquals(fresh.refreshToken, stored.refreshToken)
            assertEquals(deadline, stored.absoluteExpiresAt)
        } finally {
            workers.shutdownNow()
        }
    }

    @Test fun lostResponseAndRestartNeverReplayTheOldRefresh() {
        val vault = MemoryVault()
        val attempts = AtomicInteger()
        val transport = NativeCustomerRefresh {
            assertNull(vault.load())
            attempts.incrementAndGet()
            throw IOException("Synthetic lost response")
        }
        val coordinator = NativeCustomerSessionCoordinator(vault, transport)
        assertTrue(coordinator.installAfterInteractive(owner, NativeCustomerIssuedPair(pair('a', 'b', now + 35), now)))
        assertNull(coordinator.usableAccess(owner, now + 8))
        val restarted = NativeCustomerSessionCoordinator(vault, transport)
        assertNull(restarted.usableAccess(owner, now + 9))
        assertEquals(1, attempts.get())
    }

    @Test fun refusingStorageClearPreventsAnySingleUseRotation() {
        val vault = MemoryVault()
        val current = pair('a', 'b', now + 40)
        val coordinator = NativeCustomerSessionCoordinator(vault, NativeCustomerRefresh {
            throw AssertionError("Never send a refresh when prior removal was not durable")
        })
        assertTrue(coordinator.installAfterInteractive(owner, NativeCustomerIssuedPair(current, now)))
        vault.failClear = true
        assertNull(coordinator.usableAccess(owner, now + 11))
        assertEquals(current.refreshToken, vault.load()!!.pair.refreshToken)
    }

    @Test fun rotationDoesNotAcceptExtendedDeadlineOrReusedRefresh() {
        val vault = MemoryVault()
        val current = pair('a', 'b', now + 40)
        fun cannotRotate(next: NativeCustomerPair) {
            val coordinator = NativeCustomerSessionCoordinator(vault, NativeCustomerRefresh {
                NativeCustomerIssuedPair(next, now + 15)
            })
            assertTrue(coordinator.installAfterInteractive(owner, NativeCustomerIssuedPair(current, now)))
            assertNull(coordinator.usableAccess(owner, now + 15))
            assertNull(vault.load())
        }
        cannotRotate(pair('c', 'd', now + 200, deadline + 1))
        cannotRotate(pair('c', 'b', now + 200))
        cannotRotate(pair('c', 'd', now + 200, sid = "f".repeat(32)))
    }

    @Test fun storingFreshPairFailureLeavesNoOldOrPartialPair() {
        val vault = MemoryVault()
        val current = pair('a', 'b', now + 40)
        val coordinator = NativeCustomerSessionCoordinator(vault, NativeCustomerRefresh {
            assertNull(vault.load())
            vault.failStore = true
            NativeCustomerIssuedPair(pair('c', 'd', now + 200), now + 15)
        })
        assertTrue(coordinator.installAfterInteractive(owner, NativeCustomerIssuedPair(current, now)))
        assertNull(coordinator.usableAccess(owner, now + 15))
        assertNull(vault.load())
    }

    private fun access(secret: Char, sid: String = id) = "nsca1.$sid.${secret.toString().repeat(64)}"
    private fun refresh(secret: Char, sid: String = id) = "nscr1.$sid.${secret.toString().repeat(64)}"
    private fun pair(a: Char, r: Char, exp: Long, end: Long = deadline, sid: String = id) =
        requireNotNull(NativeCustomerPair.parse(access(a, sid), refresh(r, sid), exp, end))

    private class MemoryVault : NativeCustomerVault {
        @Volatile private var record: NativeCustomerSessionRecord? = null
        @Volatile var failClear = false
        @Volatile var failStore = false
        override fun load() = record
        override fun replace(record: NativeCustomerSessionRecord?) {
            if (if (record == null) failClear else failStore) error("Synthetic write failure")
            this.record = record
        }
    }
}
