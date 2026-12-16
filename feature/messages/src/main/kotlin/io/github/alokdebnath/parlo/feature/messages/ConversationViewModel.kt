package io.github.alokdebnath.parlo.feature.messages

import android.annotation.SuppressLint
import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.blocking.BlockedNumbersRepository
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.data.util.PermissionsChanged
import io.github.alokdebnath.parlo.core.messaging.ActiveConversation
import io.github.alokdebnath.parlo.core.messaging.MessageNotSent
import io.github.alokdebnath.parlo.core.messaging.MessageReminders
import io.github.alokdebnath.parlo.core.messaging.MessageScheduler
import io.github.alokdebnath.parlo.core.messaging.MessageSending
import io.github.alokdebnath.parlo.core.messaging.MessageSounds
import io.github.alokdebnath.parlo.core.messaging.MessagesRepository
import io.github.alokdebnath.parlo.core.messaging.MessagingSim
import io.github.alokdebnath.parlo.core.messaging.MessagingSims
import io.github.alokdebnath.parlo.core.messaging.QuickReplies
import io.github.alokdebnath.parlo.core.messaging.QuickReply
import io.github.alokdebnath.parlo.core.messaging.ScheduledMessage
import io.github.alokdebnath.parlo.core.messaging.SmsRole
import io.github.alokdebnath.parlo.core.messaging.StarredMessages
import io.github.alokdebnath.parlo.core.messaging.insight.Due
import io.github.alokdebnath.parlo.core.messaging.insight.spamVerdict
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.Message
import io.github.alokdebnath.parlo.core.model.MessageKey
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A message that didn't go: why, and what it held, to put back in the composer. */
data class SendFailure(val reason: MessageNotSent.Reason, val text: String, val attachments: List<Uri>)

/** A message held for a few seconds after Send, so it can still be taken back; [id] is its scheduled row. */
data class HeldMessage(val id: Long, val text: String, val attachments: List<Uri>, val seconds: Int)

data class ConversationUiState(
    val threadId: Long,
    val people: List<CallerInfo> = emptyList(),
    val peopleResolved: Boolean = true,
    val messages: List<Message> = emptyList(),
    /** More, older messages wait beyond the loaded ones. */
    val hasOlder: Boolean = false,
    val scheduled: List<ScheduledMessage> = emptyList(),
    val loading: Boolean = true,
    val isDefault: Boolean = false,
    /** The phone's SIMs; a choice is offered only when there are two or more. */
    val sims: List<MessagingSim> = emptyList(),
    /** The SIM the next message goes from; null lets Android choose. */
    val sim: Int? = null,
    val attachments: List<Uri> = emptyList(),
    val selected: Set<MessageKey> = emptySet(),
    val muted: Boolean = false,
    val blocked: Boolean = false,
    /** The user said this conversation isn't spam. */
    val notSpam: Boolean = false,
    val starred: Set<MessageKey> = emptySet(),
    val quickReplies: List<QuickReply> = emptyList(),
    /** The chat theme chosen for this conversation (a [ChatThemes] position); null is the default. */
    val theme: Int? = null,
) {
    val isGroup: Boolean get() = people.size > 1
    val title: String get() = people.joinToString(", ") { it.name ?: displayAddress(it.number) }
    val selecting: Boolean get() = selected.isNotEmpty()

    /** A number to call: a one-to-one conversation with a phone number, not a business sender. */
    val callableNumber: String? get() = people.singleOrNull()?.number?.takeIf(::isDialable)

    /** The newest incoming message, from someone not in contacts, reads like a scam. */
    val looksLikeScam: Boolean
        get() = peopleResolved && !notSpam && people.size == 1 && people[0].contactId == null &&
            messages.lastOrNull {
                it.isIncoming
            }?.let { spamVerdict(it.address, it.body, fromContact = false).likelySpam } ==
            true

    /** Business senders ("AX-HDFCBK") take no replies. */
    val canReply: Boolean get() = people.isNotEmpty() && people.all { isDialable(it.number) }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = ConversationViewModel.Factory::class)
class ConversationViewModel @AssistedInject constructor(
    @Assisted private val threadId: Long,
    private val application: Application,
    private val messages: MessagesRepository,
    private val sending: MessageSending,
    private val scheduler: MessageScheduler,
    private val callers: CallerInfoRepository,
    permissions: PermissionsChanged,
    private val active: ActiveConversation,
    private val sims: MessagingSims,
    private val callPlacer: CallPlacer,
    private val blocking: BlockedNumbersRepository,
    private val settings: SettingsRepository,
    private val starred: StarredMessages,
    private val reminders: MessageReminders,
    private val quickReplies: QuickReplies,
    private val sounds: MessageSounds,
    @ApplicationScope private val appScope: CoroutineScope,
) : AndroidViewModel(application) {
    private val local = MutableStateFlow(Local(isDefault = SmsRole.isHeld(application)))
    private val failures = MutableSharedFlow<SendFailure>(extraBufferCapacity = 4)
    private val held = MutableSharedFlow<HeldMessage>(extraBufferCapacity = 4)

    /** Messages that could not be sent: the screen puts the text back and says why. */
    val sendFailures: SharedFlow<SendFailure> = failures

    /** A message held after Send: the screen offers Undo for its few seconds. */
    val heldMessages: SharedFlow<HeldMessage> = held

    private data class Local(
        val isDefault: Boolean = false,
        val sims: List<MessagingSim> = emptyList(),
        val chosenSim: Int? = null,
        val attachments: List<Uri> = emptyList(),
        val selected: Set<MessageKey> = emptySet(),
        val limit: Int = MessagesRepository.DEFAULT_PAGE,
        val muted: Boolean = false,
    )

    private class Participants(val list: List<CallerInfo>, val resolved: Boolean)

    // Shared: the state and the block check both follow it, and the store is read once.
    private val people = combine(
        flow { emit(messages.addressesOf(threadId)) },
        callers.changes.onStart { emit(Unit) },
        permissions.changes,
    ) { addresses, _, _ -> addresses }
        .transformLatest { addresses ->
            val cached = addresses.map { callers.cached(it) }
            if (cached.any { it == null }) {
                val initial = addresses.mapIndexed { index, address -> cached[index] ?: CallerInfo.unknown(address) }
                emit(Participants(initial, false))
                emit(Participants(addresses.map { callers.lookup(it) }, true))
            } else {
                emit(Participants(cached.filterNotNull(), true))
            }
        }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    private val loaded = local.map { it.limit }.distinctUntilChanged()
        .flatMapLatest { limit -> messages.observeMessages(threadId, limit).map { it to limit } }

    private val blockedNumbers = people.map { it.list.map(CallerInfo::number) }
        .distinctUntilChanged().flatMapLatest { blocking.observeBlockedAmong(it) }

    private val extras = combine(
        messages.observeConversations().map { all -> all?.firstOrNull { it.threadId == threadId } }
            .distinctUntilChanged().flowOn(Dispatchers.Default),
        starred.observeKeys(),
        quickReplies.observe(),
        blockedNumbers.onStart { emit(emptySet()) },
    ) { conversation, starredKeys, replies, blocked ->
        Extras(conversation?.notSpam == true, starredKeys, replies, blocked, conversation?.theme)
    }

    private data class Extras(
        val notSpam: Boolean = false,
        val starred: Set<MessageKey> = emptySet(),
        val quickReplies: List<QuickReply> = emptyList(),
        val blocked: Set<String> = emptySet(),
        val theme: Int? = null,
    )

    val uiState: StateFlow<ConversationUiState> = combine(
        people,
        loaded,
        scheduler.observe().map { all -> all.filter { it.threadId == threadId } }.onStart { emit(emptyList()) },
        local,
        extras.onStart { emit(Extras()) },
    ) { participants, (list, limit), scheduled, local, extras ->
        val people = participants.list
        val blocked = extras.blocked
        ConversationUiState(
            threadId = threadId,
            people = people,
            peopleResolved = participants.resolved,
            messages = list,
            hasOlder = list.size >= limit,
            scheduled = scheduled,
            loading = false,
            isDefault = local.isDefault,
            sims = local.sims,
            // Until the user picks one, the SIM this conversation last used.
            sim = local.chosenSim
                ?: list.lastOrNull { it.subscriptionId != null }?.subscriptionId
                ?: sims.defaultForSms(),
            attachments = local.attachments,
            selected = local.selected.filterTo(HashSet()) { key -> list.any { it.key == key } },
            muted = local.muted,
            blocked = people.isNotEmpty() && people.all { it.number in blocked },
            notSpam = extras.notSpam,
            starred = extras.starred,
            quickReplies = extras.quickReplies,
            theme = extras.theme,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        ConversationUiState(threadId, isDefault = local.value.isDefault),
    )

    private val sendDelay = settings.messagingSettings.map { it.sendDelaySeconds }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /** How large the chat's text is, as a multiple of the normal size. */
    val textScale: StateFlow<Float> = settings.messagingSettings.map { it.textScale }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1f)

    /** Keeps the text size the user pinched to; called when the pinch ends. */
    fun setTextScale(scale: Float) {
        appScope.launch { settings.updateMessagingSettings { it.copy(textScale = scale) } }
    }

    /** Colours this conversation's sent bubbles with [theme] (a [ChatThemes] position); null for the default. */
    fun setTheme(theme: Int?) {
        appScope.launch { messages.setTheme(threadId, theme) }
    }

    /** Whether texts go out with plain letters in place of accented ones, so the counter counts those. */
    val simpleCharacters: StateFlow<Boolean> = settings.messagingSettings.map { it.simpleCharacters }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private var shown = false

    init {
        // A message arriving while the chat is on screen raises no notification; a soft sound says it came.
        viewModelScope.launch {
            // The first loaded state sets the baseline; only a newer incoming message than any seen makes a sound,
            // so deleting or undoing the newest one, or opening the chat, stays quiet.
            var newestSeen: Long? = null
            var baselined = false
            uiState.filter { !it.loading }.collect { state ->
                val newest = state.messages.lastOrNull { it.isIncoming }?.dateMillis
                val previous = newestSeen
                if (newest != null && (previous == null || newest > previous)) newestSeen = newest
                if (baselined && newest != null && (previous == null || newest > previous) && shown) {
                    sounds.playReceived()
                }
                baselined = true
            }
        }
    }

    /** Whether Send sends at once, rather than holding the message a few seconds to be taken back. */
    fun sendsAtOnce(): Boolean = sendDelay.value == 0

    /** The screen is in view: its messages count as read, and new ones don't raise a notification. */
    fun onShown() {
        shown = true
        active.enter(threadId)
        local.update { it.copy(isDefault = SmsRole.isHeld(application), sims = sims.active()) }
        viewModelScope.launch {
            messages.markRead(threadId)
            val muted = messages.isMuted(threadId)
            local.update { it.copy(muted = muted) }
        }
    }

    fun onHidden() {
        shown = false
        active.leave(threadId)
    }

    /** Loads the next page of older messages; called when the chat is scrolled to its top. */
    fun loadOlder() {
        if (uiState.value.hasOlder) local.update { it.copy(limit = it.limit + MessagesRepository.DEFAULT_PAGE) }
    }

    /** The text the user left typed in this conversation, if any. */
    suspend fun draft(): String? = messages.draft(threadId)

    /** Keeps what is typed for next time; in the app's scope, as it runs while the screen closes. */
    fun saveDraft(text: String) {
        appScope.launch { messages.saveDraft(threadId, text) }
    }

    fun chooseSim(subscriptionId: Int) = local.update { it.copy(chosenSim = subscriptionId) }

    fun addAttachments(uris: List<Uri>) = local.update { it.copy(attachments = (it.attachments + uris).distinct()) }

    fun removeAttachment(uri: Uri) = local.update { it.copy(attachments = it.attachments - uri) }

    /**
     * Sends [text] with the pending attachments; false when there was nothing to send. With a send
     * delay set, the message waits that long first ([heldMessages]), and [undoSend] takes it back.
     */
    fun send(text: String): Boolean {
        val state = uiState.value
        val body = text.trim()
        if (body.isEmpty() && state.attachments.isEmpty()) return false
        if (state.people.isEmpty()) return false
        local.update { it.copy(attachments = emptyList()) }
        saveDraft("")
        dispatch(state, body, state.attachments)
        return true
    }

    /**
     * Sends a voice message the moment its recording ends, apart from anything typed or attached.
     * With nobody to send to yet it waits among the attachments, so the recording isn't lost.
     */
    fun sendVoice(recording: Uri) {
        val state = uiState.value
        if (state.people.isNotEmpty()) dispatch(state, "", listOf(recording)) else addAttachments(listOf(recording))
    }

    private fun dispatch(state: ConversationUiState, body: String, attachments: List<Uri>) {
        val addresses = state.people.map { it.number }
        sounds.playSent()
        // In the app's scope: leaving the screen right after Send must not stop the message.
        appScope.launch {
            val wait = settings.messagingSettings.first().sendDelaySeconds
            if (wait > 0) {
                // Kept in the database while it waits, so it still goes if the app is closed meanwhile.
                val id = try {
                    scheduler.hold(threadId, addresses, body, attachments, state.sim, wait)
                } catch (e: MessageNotSent) {
                    failures.emit(SendFailure(e.reason, body, attachments))
                    return@launch
                } catch (e: Exception) {
                    Log.w(TAG, "Could not hold the message", e)
                    failures.emit(SendFailure(MessageNotSent.Reason.Failed, body, attachments))
                    return@launch
                }
                held.emit(HeldMessage(id, body, attachments, wait))
                delay(wait * MILLIS_PER_SECOND)
                scheduler.sendNow(id)
                return@launch
            }
            try {
                sending.send(threadId, addresses, body, attachments, state.sim)
            } catch (e: MessageNotSent) {
                Log.w(TAG, "Could not send", e)
                failures.emit(SendFailure(e.reason, body, attachments))
            } catch (e: Exception) {
                Log.w(TAG, "Could not send", e)
                failures.emit(SendFailure(MessageNotSent.Reason.Failed, body, attachments))
            }
        }
    }

    /** Takes back a message still held after Send; true if it hadn't started going yet. */
    suspend fun undoSend(message: HeldMessage): Boolean {
        if (!scheduler.cancel(message.id)) return false
        addAttachments(message.attachments)
        return true
    }

    /** Takes back a held or scheduled message, with its attachments; its text, or null if it had already gone. */
    suspend fun takeBack(id: Long): String? {
        val message = scheduler.takeBack(id) ?: return null
        addAttachments(message.attachments)
        return message.text
    }

    /** Sets [text] with the pending attachments to go at [sendAtMillis]. */
    fun schedule(text: String, sendAtMillis: Long): Boolean {
        val state = uiState.value
        val body = text.trim()
        if (body.isEmpty() && state.attachments.isEmpty()) return false
        if (state.people.isEmpty()) return false
        local.update { it.copy(attachments = emptyList()) }
        saveDraft("")
        appScope.launch {
            scheduler.schedule(
                threadId,
                state.people.map {
                    it.number
                },
                body,
                state.attachments,
                state.sim,
                sendAtMillis,
            )
        }
        return true
    }

    fun sendScheduledNow(id: Long) {
        appScope.launch { scheduler.sendNow(id) }
    }

    fun cancelScheduled(id: Long) {
        appScope.launch { scheduler.cancel(id) }
    }

    /** Puts a failed message's attachments back, so it can be sent again. */
    fun restore(failure: SendFailure) = addAttachments(failure.attachments)

    /** Moves the whole conversation to the trash; [restoreConversation] undoes it. */
    fun deleteConversation() {
        appScope.launch { messages.trashConversations(listOf(threadId)) }
    }

    fun restoreConversation() {
        appScope.launch { messages.restoreConversations(listOf(threadId)) }
    }

    /**
     * Sets a reminder for what a message says is due; returns when it will ring (also when it was
     * set already), or null when it's too late.
     */
    suspend fun remind(due: Due): Long? {
        val at = reminderTime(due.dueDate, java.time.LocalDateTime.now())?.toMillis() ?: return null
        if (reminders.exists(threadId, at)) return at
        val date = due.dueDate.format(
            java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM),
        )
        val detail = listOfNotNull(
            due.amount?.let { formatMoney(it, due.currency) },
            application.getString(R.string.feature_messages_reminder_due, date),
        ).joinToString(" · ")
        reminders.add(threadId, uiState.value.title, detail, at)
        return at
    }

    /** "It's fine": the scam warning goes, and stays gone for this conversation. */
    fun markNotSpam() {
        viewModelScope.launch { messages.setNotSpam(threadId, true) }
    }

    /** Stars the selected messages, or unstars them when all of them are starred. */
    fun toggleStarSelected() {
        val state = uiState.value
        val chosen = state.messages.filter { it.key in state.selected }
        clearSelection()
        toggleStar(chosen)
    }

    /** Stars [chosen], or unstars them when all of them are starred. */
    fun toggleStar(chosen: List<Message>) {
        val state = uiState.value
        viewModelScope.launch {
            if (chosen.all { it.key in state.starred }) starred.unstar(chosen.map { it.key }) else starred.star(chosen)
        }
    }

    fun setMuted(muted: Boolean) {
        local.update { it.copy(muted = muted) }
        viewModelScope.launch { messages.setMuted(threadId, if (muted) Long.MAX_VALUE else null) }
    }

    /** Blocks (or unblocks) the people in this conversation in Android's own block list. */
    fun setBlocked(blocked: Boolean) {
        val numbers = uiState.value.people.map { it.number }
        viewModelScope.launch { numbers.forEach { if (blocked) blocking.block(it) else blocking.unblock(it) } }
    }

    fun resend(key: MessageKey) {
        appScope.launch { sending.resend(key) }
    }

    fun download(key: MessageKey) {
        appScope.launch { sending.download(key) }
    }

    fun toggleSelected(key: MessageKey) = local.update {
        it.copy(selected = if (key in it.selected) it.selected - key else it.selected + key)
    }

    fun selectAll() = local.update { state ->
        state.copy(selected = uiState.value.messages.mapTo(HashSet()) { it.key })
    }

    fun clearSelection() = local.update { it.copy(selected = emptySet()) }

    /** Deletes the selected messages (undoable for a few seconds) and returns how many. */
    fun deleteSelected(): Int {
        val keys = uiState.value.selected
        delete(keys)
        clearSelection()
        return keys.size
    }

    /** Deletes [keys], undoable for a few seconds. */
    fun delete(keys: Set<MessageKey>) {
        messages.deleteMessages(keys)
        // A deleted message takes its star with it, rather than lingering on the Starred page.
        viewModelScope.launch { starred.unstar(keys.filter { it in uiState.value.starred }) }
    }

    fun undoDelete() = messages.undoDeleteMessages()

    /** The selected messages' text, oldest first, for copying. */
    fun selectedText(): String = uiState.value.let { state ->
        state.messages.filter { it.key in state.selected }.joinToString("\n") { it.body }
    }

    /** The single selected message, for its details. */
    fun selectedMessage(): Message? = uiState.value.let { state ->
        state.messages.singleOrNull {
            it.key in
                state.selected
        }
    }

    @SuppressLint("MissingPermission") // The default dialer holds CALL_PHONE.
    fun call() {
        uiState.value.callableNumber?.let(callPlacer::placeCall)
    }

    override fun onCleared() {
        active.leave(threadId)
    }

    @AssistedFactory
    interface Factory {
        fun create(threadId: Long): ConversationViewModel
    }

    private companion object {
        const val TAG = "ConversationViewModel"
        const val MILLIS_PER_SECOND = 1000L
    }
}
