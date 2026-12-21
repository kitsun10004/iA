package com.triple.browser.webview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlobNonceStoreTest {

    private var now = 0L

    private fun store(ttl: Long = 1_000L, max: Int = 3) =
        BlobNonceStore(ttlMillis = ttl, maxOutstanding = max, nowMillis = { now })

    @Test
    fun `nonce can be redeemed exactly once`() {
        val store = store()
        val nonce = store.issue()
        assertTrue(store.consume(nonce))
        assertFalse(store.consume(nonce))
    }

    @Test
    fun `unknown null and empty nonces are rejected`() {
        val store = store()
        store.issue()
        assertFalse(store.consume("deadbeef"))
        assertFalse(store.consume(null))
        assertFalse(store.consume(""))
    }

    @Test
    fun `expired nonce is rejected`() {
        val store = store(ttl = 1_000L)
        val nonce = store.issue()
        now += 1_001L
        assertFalse(store.consume(nonce))
    }

    @Test
    fun `nonce is accepted right up to its expiry`() {
        val store = store(ttl = 1_000L)
        val nonce = store.issue()
        now += 1_000L
        assertTrue(store.consume(nonce))
    }

    @Test
    fun `nonces are unique and hex encoded`() {
        val store = store(max = 100)
        val issued = (1..50).map { store.issue() }
        assertEquals(50, issued.toSet().size)
        issued.forEach { assertTrue(it.matches(Regex("[0-9a-f]{32}"))) }
    }

    @Test
    fun `oldest nonce is evicted when the cap is reached`() {
        val store = store(max = 2)
        val first = store.issue()
        val second = store.issue()
        val third = store.issue()
        assertNotEquals(first, third)
        assertFalse(store.consume(first))
        assertTrue(store.consume(second))
        assertTrue(store.consume(third))
    }
}
