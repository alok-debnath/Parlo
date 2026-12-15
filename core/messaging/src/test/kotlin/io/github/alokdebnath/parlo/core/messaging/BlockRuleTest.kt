package io.github.alokdebnath.parlo.core.messaging

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockRuleTest {
    private fun rule(kind: BlockRule.Kind, pattern: String) = BlockRule(1, kind, pattern)

    @Test
    fun `a word matches in any case`() {
        assertTrue(rule(BlockRule.Kind.Keyword, "loan").matches("+911234567890", "Instant LOAN approved"))
        assertFalse(rule(BlockRule.Kind.Keyword, "loan").matches("+911234567890", "See you soon"))
    }

    @Test
    fun `a sender pattern with a star matches every promotional id`() {
        val promos = rule(BlockRule.Kind.Sender, "*-P")
        assertTrue(promos.matches("JD-AMAZON-P", "Sale!"))
        assertFalse(promos.matches("VM-HDFCBK-S", "Rs 500 debited"))
    }

    @Test
    fun `a broken pattern matches nothing`() {
        assertFalse(rule(BlockRule.Kind.Pattern, "([").matches("x", "anything"))
        assertTrue(rule(BlockRule.Kind.Pattern, "win \\d+").matches("x", "You WIN 5000 now"))
    }
}
