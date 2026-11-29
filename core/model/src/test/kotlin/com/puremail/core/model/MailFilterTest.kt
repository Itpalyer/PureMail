package com.puremail.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MailFilterTest {
    @Test
    fun `default filter has no active filters`() {
        val filter = MailFilter()
        assertFalse(filter.hasActiveFilters())
    }

    @Test
    fun `filter reports active when any dimension is selected and resets cleanly`() {
        val activeFilter = MailFilter(
            onlyUnread = true,
            deliveryTypes = setOf(DeliveryType.TO, DeliveryType.CC),
            onlyVipSenders = true,
            selectedAccountIds = setOf(1L, 2L),
        )

        assertTrue(activeFilter.hasActiveFilters())

        val resetFilter = activeFilter.reset()
        assertFalse(resetFilter.hasActiveFilters())
        assertEquals(MailFilter(), resetFilter)
    }
}
