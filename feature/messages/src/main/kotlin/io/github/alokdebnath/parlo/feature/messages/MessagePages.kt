package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.singleCard
import io.github.alokdebnath.parlo.core.designsystem.component.skeletonCard
import io.github.alokdebnath.parlo.core.designsystem.format.rememberDateAndTime
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.messaging.MessageReminder
import io.github.alokdebnath.parlo.core.messaging.MessageReminders
import io.github.alokdebnath.parlo.core.messaging.QuickReplies
import io.github.alokdebnath.parlo.core.messaging.QuickReply
import io.github.alokdebnath.parlo.core.messaging.StarredMessage
import io.github.alokdebnath.parlo.core.messaging.StarredMessages
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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

// Reminders

@Serializable
data object RemindersKey : NavKey

@HiltViewModel
class RemindersViewModel @Inject constructor(private val reminders: MessageReminders) : ViewModel() {
    val list: StateFlow<List<MessageReminder>?> =
        reminders.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun cancel(reminder: MessageReminder) {
        viewModelScope.launch { reminders.remove(reminder.id) }
    }
}

/** The bill and due-date reminders that are set: a tap opens the chat, X cancels one. */
@Composable
fun RemindersScreen(
    onBack: () -> Unit,
    onOpenConversation: (Long) -> Unit,
    viewModel: RemindersViewModel = hiltViewModel(),
) {
    HideTabBar()
    val list by viewModel.list.collectAsStateWithLifecycle()
    LargeHeaderList(
        title = stringResource(R.string.feature_messages_reminders),
        navigationIcon = { ParloBackButton(onBack) },
    ) {
        val reminders = list
        when {
            reminders == null -> skeletonCard(key = "loading")

            reminders.isEmpty() -> item(key = "empty", contentType = "empty") {
                EmptyState(
                    icon = ParloIcons.ClockCircle,
                    title = stringResource(R.string.feature_messages_reminders_empty),
                    message = stringResource(R.string.feature_messages_reminders_empty_message),
                    modifier = Modifier.padding(top = 32.dp).animateItem(),
                )
            }

            else -> reminders.forEachIndexed { index, reminder ->
                item(key = "reminder-${reminder.id}", contentType = "reminder") {
                    val last = index == reminders.lastIndex
                    Column(Modifier.groupedItem(roundTop = index == 0, roundBottom = last).animateItem()) {
                        ParloRow(
                            title = reminder.title,
                            subtitle = reminder.detail,
                            value = rememberDateAndTime(reminder.remindAtMillis),
                            onClick = { onOpenConversation(reminder.threadId) },
                            trailing = {
                                ParloIconButton(
                                    ParloIcons.X,
                                    contentDescription = stringResource(
                                        R.string.feature_messages_reminder_cancel_for,
                                        reminder.title,
                                    ),
                                    onClick = { viewModel.cancel(reminder) },
                                )
                            },
                        )
                        if (!last) RowDivider()
                    }
                }
            }
        }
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
