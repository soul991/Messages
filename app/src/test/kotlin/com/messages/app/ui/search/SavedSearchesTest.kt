package com.messages.app.ui.search

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SavedSearchesTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SavedSearches.clear(context)
    }

    @Test
    fun `record saves and top returns recorded search terms`() {
        SavedSearches.record(context, listOf("OTP", "Bank"))
        SavedSearches.record(context, listOf("Delivery"))

        val top = SavedSearches.top(context)
        assertEquals(2, top.size)
        assertTrue(top.any { it == listOf("otp", "bank") })
        assertTrue(top.any { it == listOf("delivery") })
    }

    @Test
    fun `remove removes targeted search combo regardless of term order or casing`() {
        SavedSearches.record(context, listOf("OTP", "Bank"))
        SavedSearches.record(context, listOf("Delivery"))
        SavedSearches.record(context, listOf("Travel"))

        // Remove OTP Bank in reversed order with different case
        SavedSearches.remove(context, listOf("bank", "OTP"))

        val top = SavedSearches.top(context)
        assertEquals(2, top.size)
        assertTrue(top.none { it.contains("otp") && it.contains("bank") })
        assertTrue(top.any { it == listOf("delivery") })
        assertTrue(top.any { it == listOf("travel") })
    }

    @Test
    fun `clear removes all saved search history`() {
        SavedSearches.record(context, listOf("OTP"))
        SavedSearches.record(context, listOf("Delivery"))
        assertEquals(2, SavedSearches.top(context).size)

        SavedSearches.clear(context)
        assertTrue(SavedSearches.top(context).isEmpty())
    }
}
