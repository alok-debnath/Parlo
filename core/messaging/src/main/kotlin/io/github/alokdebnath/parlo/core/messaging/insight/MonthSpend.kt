@file:Suppress("ktlint:standard:max-line-length")

package io.github.alokdebnath.parlo.core.messaging.insight

import java.math.BigDecimal
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * One month of money in one currency. [spent] adds debits, [received] adds credits, [count] is the
 * number of payments after removing duplicates. [topCounterparties] are the (up to) 5 names that
 * got the most [spent], largest first; payments with no counterparty are left out of it.
 */
data class MonthSpend(
    val month: YearMonth,
    val currency: String?,
    val spent: BigDecimal,
    val received: BigDecimal,
    val count: Int,
    val topCounterparties: List<Pair<String, BigDecimal>>,
)

private const val TOP_COUNTERPARTIES = 5
private val DUPLICATE_WINDOW = Duration.ofMinutes(2)

/**
 * Adds up payments per month and currency, newest month first. Each pair is the day the message
 * arrived and what it said.
 *
 * The same payment reported twice (a bank text and a wallet text, say) is counted once: payments
 * on the same day with the same amount, direction, currency, account tail and reference are one.
 * When you know the time of day, use [summarizeAt], which also merges lookalikes within 2 minutes.
 */
fun summarize(transactions: List<Pair<LocalDate, Transaction>>): List<MonthSpend> =
    transactions.distinctBy { (date, t) ->
        listOf(date, t.amount.stripTrailingZeros(), t.direction, t.currency, t.accountTail, t.reference)
    }.groupBy { (date, t) -> YearMonth.from(date) to t.currency }
        .map { (key, group) -> monthSpend(key.first, key.second, group.map { it.second }) }
        .sortedWith(compareByDescending<MonthSpend> { it.month }.thenBy(nullsLast()) { it.currency })

/**
 * Like [summarize], with the time each message arrived. A payment with the same amount, direction
 * and currency as an earlier one less than 2 minutes before it counts as a duplicate, even when
 * the account tail or reference differ (one text from the bank, one from the payment app).
 */
fun summarizeAt(transactions: List<Pair<LocalDateTime, Transaction>>): List<MonthSpend> {
    val lastKept = HashMap<List<Any?>, LocalDateTime>()
    val kept = transactions.sortedBy { it.first }.filter { (at, t) ->
        val key = listOf(t.amount.stripTrailingZeros(), t.direction, t.currency)
        val previous = lastKept[key]
        val duplicate = previous != null && Duration.between(previous, at) < DUPLICATE_WINDOW
        if (!duplicate) lastKept[key] = at
        !duplicate
    }
    return summarize(kept.map { (at, t) -> at.toLocalDate() to t })
}

private fun monthSpend(month: YearMonth, currency: String?, group: List<Transaction>): MonthSpend {
    val debits = group.filter { it.direction == TransactionDirection.Debit }
    val top = debits.filter { it.counterparty != null }
        .groupBy { it.counterparty!!.lowercase() }
        .map { (_, same) -> same.first().counterparty!! to same.sumOf { it.amount } }
        .sortedWith(compareByDescending<Pair<String, BigDecimal>> { it.second }.thenBy { it.first })
        .take(TOP_COUNTERPARTIES)
    return MonthSpend(
        month = month,
        currency = currency,
        spent = debits.sumOf { it.amount },
        received = group.filter { it.direction == TransactionDirection.Credit }.sumOf { it.amount },
        count = group.size,
        topCounterparties = top,
    )
}
