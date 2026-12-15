package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import io.github.alokdebnath.parlo.core.designsystem.component.HideTabBar
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.RowDivider
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.singleCard
import io.github.alokdebnath.parlo.core.designsystem.component.skeletonCard
import io.github.alokdebnath.parlo.core.designsystem.format.rememberDateAndTime
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.messaging.MessageReminder
import io.github.alokdebnath.parlo.core.messaging.MessageReminders
import io.github.alokdebnath.parlo.core.messaging.MessagesRepository
import io.github.alokdebnath.parlo.core.messaging.QuickReplies
import io.github.alokdebnath.parlo.core.messaging.QuickReply
import io.github.alokdebnath.parlo.core.messaging.StarredMessage
import io.github.alokdebnath.parlo.core.messaging.StarredMessages
import io.github.alokdebnath.parlo.core.messaging.insight.MonthSpend
import io.github.alokdebnath.parlo.core.messaging.insight.Sender
import io.github.alokdebnath.parlo.core.messaging.insight.parseSender
import io.github.alokdebnath.parlo.core.messaging.insight.parseTransaction
import io.github.alokdebnath.parlo.core.messaging.insight.summarizeAt
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// Starred

@Serializable
data object StarredMessagesKey : NavKey

@HiltViewModel
class StarredViewModel @Inject constructor(private val starred: StarredMessages) : ViewModel() {
    val messages: StateFlow<List<StarredMessage>?> =
        starred.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun unstar(message: StarredMessage) {
        viewModelScope.launch { starred.unstar(listOf(message.key)) }
    }
}

/** Every starred message, newest star first; tapping one opens its conversation. */
@Composable
fun StarredMessagesScreen(
    onBack: () -> Unit,
    onOpenConversation: (Long) -> Unit,
    viewModel: StarredViewModel = hiltViewModel(),
) {
    HideTabBar()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val unstarLabel = stringResource(R.string.feature_messages_unstar)
    LargeHeaderList(
        title = stringResource(R.string.feature_messages_starred),
        navigationIcon = { ParloBackButton(onBack) },
    ) {
        val list = messages
        if (list == null) {
            skeletonCard(key = "loading")
            return@LargeHeaderList
        }
        if (list.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                EmptyState(
                    icon = ParloIcons.Star,
                    title = stringResource(R.string.feature_messages_starred_empty),
                    message = stringResource(R.string.feature_messages_starred_empty_message),
                    modifier = Modifier.padding(top = 32.dp).animateItem(),
                )
            }
        }
        list.forEachIndexed { index, message ->
            item(key = "${message.key.kind}-${message.key.id}", contentType = "starred") {
                val last = index == list.lastIndex
                Column(Modifier.groupedItem(roundTop = index == 0, roundBottom = last).animateItem()) {
                    ParloRow(
                        title = displayAddress(message.address),
                        subtitleContent = {
                            Text(
                                message.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        onClick = { onOpenConversation(message.threadId) },
                        trailing = {
                            ParloIconButton(
                                ParloIcons.StarFill,
                                contentDescription = unstarLabel,
                                onClick = { viewModel.unstar(message) },
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                    )
                    if (!last) RowDivider()
                }
            }
        }
    }
}

// Spending

@Serializable
data object SpendingKey : NavKey

data class SpendingUiState(val months: List<MonthSpend>? = null, val reminders: List<MessageReminder> = emptyList())

@HiltViewModel
class SpendingViewModel @Inject constructor(messages: MessagesRepository, private val reminders: MessageReminders) :
    ViewModel() {
    /** The last year's payments from banks and wallets, read from their messages on the phone. */
    private val months = flow {
        val since = LocalDateTime.now().minusMonths(MONTHS).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val payments = messages.incomingTextsSince(since)
            .filter { parseSender(it.address) !is Sender.Phone }
            .mapNotNull { message ->
                parseTransaction(message.body)?.let { transaction ->
                    LocalDateTime.ofInstant(Instant.ofEpochMilli(message.dateMillis), ZoneId.systemDefault()) to
                        transaction
                }
            }
        emit(summarizeAt(payments))
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<SpendingUiState> = kotlinx.coroutines.flow.combine(months, reminders.observe()) {
            months,
            upcoming,
        ->
        SpendingUiState(months, upcoming)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SpendingUiState())

    fun cancelReminder(reminder: MessageReminder) {
        viewModelScope.launch { reminders.remove(reminder.id) }
    }

    private companion object {
        const val MONTHS = 12L
    }
}

/** Money in and out each month, as bank and wallet messages report it, and the reminders that are set. */
@Composable
fun SpendingScreen(
    onBack: () -> Unit,
    onOpenConversation: (Long) -> Unit,
    viewModel: SpendingViewModel = hiltViewModel(),
) {
    HideTabBar()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val remindersHeader = stringResource(R.string.feature_messages_reminders)
    val cancelLabel = stringResource(R.string.feature_messages_cancel)
    LargeHeaderList(
        title = stringResource(R.string.feature_messages_spending),
        navigationIcon = { ParloBackButton(onBack) },
    ) {
        item(key = "about", contentType = "note") {
            Text(
                stringResource(R.string.feature_messages_spending_about),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp).animateItem(),
            )
        }
        if (state.reminders.isNotEmpty()) {
            item(key = "reminders-header", contentType = "header") {
                SectionHeader(remindersHeader, Modifier.animateItem())
            }
            state.reminders.forEachIndexed { index, reminder ->
                item(key = "reminder-${reminder.id}", contentType = "reminder") {
                    val last = index == state.reminders.lastIndex
                    Column(Modifier.groupedItem(roundTop = index == 0, roundBottom = last).animateItem()) {
                        ParloRow(
                            title = reminder.title,
                            subtitle = reminder.detail,
                            value = rememberDateAndTime(reminder.remindAtMillis),
                            onClick = { onOpenConversation(reminder.threadId) },
                            trailing = {
                                ParloIconButton(
                                    ParloIcons.X,
                                    contentDescription = cancelLabel,
                                    onClick = { viewModel.cancelReminder(reminder) },
                                )
                            },
                        )
                        if (!last) RowDivider()
                    }
                }
            }
        }
        val months = state.months
        when {
            months == null -> skeletonCard(key = "loading", caption = true)

            months.isEmpty() -> item(key = "empty", contentType = "empty") {
                EmptyState(
                    icon = ParloIcons.ChatCircleDots,
                    title = stringResource(R.string.feature_messages_spending_empty),
                    message = null,
                    modifier = Modifier.padding(top = 32.dp).animateItem(),
                )
            }

            else -> months.forEach { month ->
                singleCard(key = "month-${month.month}-${month.currency}") { MonthCard(month) }
            }
        }
    }
}

@Composable
private fun MonthCard(month: MonthSpend) {
    val locale = LocalConfiguration.current.locales[0]
    val name = month.month.month.getDisplayName(TextStyle.FULL, locale) + " " + month.month.year
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Amount(stringResource(R.string.feature_messages_spent), formatMoney(month.spent, month.currency))
            Amount(
                stringResource(R.string.feature_messages_received),
                formatMoney(month.received, month.currency),
                Alignment.End,
            )
        }
        Text(
            pluralStringResource(R.plurals.feature_messages_payments, month.count, month.count),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        month.topCounterparties.forEach { (who, amount) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    who,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(formatMoney(amount, month.currency), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Amount(label: String, value: String, alignment: Alignment.Horizontal = Alignment.Start) {
    Column(horizontalAlignment = alignment) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.headlineSmall)
    }
}

// Quick replies

@Serializable
data object QuickRepliesKey : NavKey

@HiltViewModel
class QuickRepliesViewModel @Inject constructor(private val replies: QuickReplies) : ViewModel() {
    val list: StateFlow<List<QuickReply>?> = replies.observe().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        null,
    )

    fun add(text: String) {
        viewModelScope.launch { replies.add(text) }
    }

    fun remove(reply: QuickReply) {
        viewModelScope.launch { replies.remove(reply.id) }
    }
}

/** The ready-made replies offered above the keyboard: add your own, remove any. */
@Composable
fun QuickRepliesScreen(onBack: () -> Unit, viewModel: QuickRepliesViewModel = hiltViewModel()) {
    HideTabBar()
    val list by viewModel.list.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    val removeLabel = stringResource(R.string.feature_messages_remove)
    LargeHeaderList(
        title = stringResource(R.string.feature_messages_quick_replies),
        navigationIcon = { ParloBackButton(onBack) },
    ) {
        singleCard(key = "add") {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ParloTextField(
                    value = text,
                    onValueChange = { text = it },
                    hint = stringResource(R.string.feature_messages_quick_reply_hint),
                    clearDescription = stringResource(R.string.feature_messages_clear),
                )
                ParloButton(
                    text = stringResource(R.string.feature_messages_block_rule_add),
                    enabled = text.isNotBlank(),
                    onClick = {
                        viewModel.add(text)
                        text = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        val replies = list.orEmpty()
        replies.forEachIndexed { index, reply ->
            item(key = reply.id, contentType = "reply") {
                val last = index == replies.lastIndex
                Column(Modifier.groupedItem(roundTop = index == 0, roundBottom = last).animateItem()) {
                    ParloRow(
                        title = reply.text,
                        trailing = {
                            ParloIconButton(ParloIcons.X, contentDescription = "$removeLabel ${reply.text}", onClick = {
                                viewModel.remove(reply)
                            })
                        },
                    )
                    if (!last) RowDivider()
                }
            }
        }
    }
}
