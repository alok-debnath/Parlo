package io.github.alokdebnath.parlo.core.messaging

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageAddressesTest {
    @Test
    fun `numbers split on commas and semicolons, without repeats or blanks`() {
        assertEquals(listOf("+91123", "456"), MessageAddresses.parse("+91123, 456;;+91123 ; "))
    }
}
