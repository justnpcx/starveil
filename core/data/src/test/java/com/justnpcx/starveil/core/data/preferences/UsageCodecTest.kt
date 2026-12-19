package com.justnpcx.starveil.core.data.preferences

import com.justnpcx.starveil.core.model.SubscriptionUserInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Subscription usage encoding: Q-round 6-field form plus legacy 5-field reads. */
class UsageCodecTest {

    @Test
    fun `six-field encoding round-trips all three expire states`() {
        val map = mapOf(
            1L to SubscriptionUserInfo(uploadBytes = 10, downloadBytes = 20, totalBytes = 0, expireNever = true),
            2L to SubscriptionUserInfo(uploadBytes = 1, downloadBytes = 2, totalBytes = 100, expireEpochSeconds = 1_800_000_000L),
            3L to SubscriptionUserInfo(totalBytes = 500),
        )
        assertEquals(map, parseUsage(encodeUsage(map)))
    }

    @Test
    fun `legacy five-field entry with empty expire reads as not provided`() {
        // Old DataStore shape: groupId,upload,download,total,expire
        val parsed = parseUsage("7,10,20,1000,")
        val info = parsed.getValue(7L)
        assertEquals(10L, info.uploadBytes)
        assertEquals(20L, info.downloadBytes)
        assertEquals(1000L, info.totalBytes)
        assertNull(info.expireEpochSeconds)
        assertFalse("old empty expire must not become never", info.expireNever)
    }

    @Test
    fun `legacy five-field entry with an expire date still parses`() {
        val info = parseUsage("7,,,1000,1800000000").getValue(7L)
        assertEquals(1800000000L, info.expireEpochSeconds)
        assertFalse(info.expireNever)
    }

    @Test
    fun `new six-field entry keeps never distinct from missing`() {
        val info = parseUsage("8,0,0,0,,1").getValue(8L)
        assertTrue(info.expireNever)
        assertNull(info.expireEpochSeconds)
        assertEquals(0L, info.totalBytes)
    }

    @Test
    fun `malformed entries are skipped and blank input is empty`() {
        assertEquals(emptyMap<Long, SubscriptionUserInfo>(), parseUsage(null))
        assertEquals(emptyMap<Long, SubscriptionUserInfo>(), parseUsage(""))
        val parsed = parseUsage("bad,1,2,3,4;9,1,2,3,4,0")
        assertEquals(setOf(9L), parsed.keys)
    }

    @Test
    fun `group refresh timestamps round-trip and skip malformed entries`() {
        val map = mapOf(1L to 1_700_000_000_000L, 42L to 1_700_000_123_456L)
        assertEquals(map, parseGroupTimestamps(encodeGroupTimestamps(map)))
        assertEquals(mapOf(5L to 9L), parseGroupTimestamps("oops;5,9;6,x"))
        assertEquals(emptyMap<Long, Long>(), parseGroupTimestamps(null))
    }
}
