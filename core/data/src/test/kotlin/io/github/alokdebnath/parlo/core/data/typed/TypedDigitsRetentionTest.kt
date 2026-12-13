package io.github.alokdebnath.parlo.core.data.typed

import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Test

class TypedDigitsRetentionTest {
    @Test
    fun `the cutoff is seven days back`() {
        val now = 100L * TimeUnit.DAYS.toMillis(1)
        assertEquals(now - 7 * TimeUnit.DAYS.toMillis(1), typedDigitsCutoff(now))
    }
}
