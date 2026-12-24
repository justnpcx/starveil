package com.justnpcx.starveil.feature.profiles

import com.justnpcx.starveil.core.model.ProxyGroup
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** B1: the header/caption state table, pinned as a pure rule. */
class GroupHeaderStateTest {

    private val group = ProxyGroup(id = 1L, name = "HK")

    @Test
    fun `active group uses the caption and never headers`() {
        assertFalse(showGroupHeaders(group, searching = false, hasSections = true))
        assertFalse(showGroupHeaders(group, searching = true, hasSections = true))
    }

    @Test
    fun `search without an active group has no group menu`() {
        assertFalse(showGroupHeaders(null, searching = true, hasSections = true))
    }

    @Test
    fun `empty list has no headers`() {
        assertFalse(showGroupHeaders(null, searching = false, hasSections = false))
    }

    @Test
    fun `browsing without an active group shows headers for one or many sections`() {
        assertTrue(showGroupHeaders(null, searching = false, hasSections = true))
    }
}
