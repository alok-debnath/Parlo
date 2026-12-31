package io.github.alokdebnath.parlo.feature.dialer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.provider.Settings
import android.telephony.PhoneNumberUtils
import androidx.annotation.RequiresPermission
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.PhoneAccount
import io.github.alokdebnath.parlo.core.telecom.CallPlacer
import io.github.alokdebnath.parlo.core.telecom.PhoneAccounts
import io.github.alokdebnath.parlo.core.telecom.phoneCountry
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DialerUiState(
    val number: String = "",
    val matches: List<KeypadMatch> = emptyList(),
    /** The contact the typed number already belongs to, if any. */
    val exactContact: CallerInfo? = null,
    /** SIMs to offer a call button for; more than one means One UI's two call buttons. Null until known. */
    val accounts: List<PhoneAccount>? = null,
    val speedDial: Map<Int, String> = emptyMap(),
)

@HiltViewModel
class DialerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val callPlacer: CallPlacer,
    private val phoneAccounts: PhoneAccounts,
    private val callerInfo: CallerInfoRepository,
    private val settings: SettingsRepository,
    contacts: ContactsRepository,
) : ViewModel() {
    /** The number being typed, with its cursor. It holds only what is dialled; the spaces are added as it is drawn. */
    val numberField = TextFieldState()

    private val number = snapshotFlow { typed }
    private val exact = MutableStateFlow<CallerInfo?>(null)
    private val accounts = MutableStateFlow<List<PhoneAccount>?>(null)

    @Volatile private var tones: ToneGenerator? = null

    @Volatile private var tonesEnabled = true

    /** Rebuilt only when contacts change; a key press then just compares digits. */
    private val index = combine(
        contacts.observeContacts(),
        contacts.observePhones(),
        ::Pair,
    ).mapLatest { (people, phones) ->
        KeypadIndex(people, phones, phoneCountry(context))
    }

    private val matches = combine(number, index) { typed, index ->
        index.matches(typed)
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<DialerUiState> = combine(number, matches, exact, accounts, settings.speedDial) {
            n,
            m,
            e,
            a,
            s,
        ->
        DialerUiState(n, m, e, a, s)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DialerUiState())

    init {
        // The generator talks to the audio service, so it is made before the first key, off Main.
        viewModelScope.launch(Dispatchers.Default) {
            val generator = runCatching { ToneGenerator(AudioManager.STREAM_DTMF, TONE_VOLUME) }.getOrNull()
            // Cleared while it was being made: nobody will release it later, so do it here.
            if (isActive) tones = generator else generator?.release()
        }
        viewModelScope.launch {
            number.debounce(LOOKUP_DEBOUNCE_MILLIS).map { it.trim() }.collect { typed ->
                exact.value = if (typed.count(Char::isDigit) >= MIN_LOOKUP_DIGITS) {
                    callerInfo.lookup(typed).takeIf { it.contactId != null }
                } else {
                    null
                }
            }
        }
    }

    /** The number the keypad was opened with, once it is in the field. */
    private var openedWith = ""

    /** Fills in the number the keypad was opened with, only once: coming back to the keypad keeps what was typed since. */
    fun openWith(number: String) {
        if (number == openedWith) return
        openedWith = number
        setNumber(number)
    }

    /**
     * Replaces the whole number. Letters become their key's digit ("1-800-FLOWERS") and separators
     * are dropped; an internet address ("name@example.com") is kept as it is.
     */
    fun setNumber(value: String) = numberField.setTextAndPlaceCursorAtEnd(
        if ('@' in value) {
            value
        } else {
            PhoneNumberUtils.stripSeparators(PhoneNumberUtils.convertKeypadLettersToDigits(value))
        },
    )

    fun type(char: Char) {
        numberField.typeAtCursor(char)
        playTone(char)
        if (callPlacer.handleSecretCode(typed)) clear()
    }

    /** Swaps the character just typed, for a long press that turns the key's digit into another. */
    fun replaceLast(char: Char) = numberField.replaceBeforeCursor(char)

    /** What is typed right now, without waiting for the state flow to catch up. */
    val typed: String get() = numberField.text.toString()

    fun delete() = numberField.deleteAtCursor()

    fun clear() = numberField.clearText()

    /** Called on resume: picks up a changed SIM setup and the phone's dial-tone setting. */
    fun refresh() {
        // Several calls to Telecom and the SIM service: kept off the main thread.
        viewModelScope.launch(Dispatchers.IO) { accounts.value = dialableAccounts() }
        viewModelScope.launch(Dispatchers.Default) {
            tonesEnabled =
                Settings.System.getInt(context.contentResolver, Settings.System.DTMF_TONE_WHEN_DIALING, 1) == 1
        }
    }

    @RequiresPermission(Manifest.permission.CALL_PHONE)
    fun call(number: String = typed, account: PhoneAccount? = null) {
        if (number.isBlank()) return
        callPlacer.placeCall(number, account?.id)
    }

    /** Long-pressing 1 calls voicemail. */
    @SuppressLint("MissingPermission") // The default dialer holds CALL_PHONE.
    fun callVoicemail() = callPlacer.placeVoicemailCall()

    /** The number for speed dial [key], or null when none is set. */
    fun speedDialNumber(key: Int): String? = uiState.value.speedDial[key]

    fun setSpeedDial(key: Int, number: String?) {
        viewModelScope.launch { settings.setSpeedDial(key, number) }
    }

    /** One call button per SIM only when there are two or more and no default SIM, as One UI does. */
    private fun dialableAccounts(): List<PhoneAccount> {
        val all = phoneAccounts.callCapable()
        return if (all.size > 1 && phoneAccounts.defaultForCalls() == null) all else emptyList()
    }

    private fun playTone(char: Char) {
        val tone = DTMF[char] ?: return
        if (tonesEnabled) tones?.startTone(tone, TONE_MILLIS)
    }

    override fun onCleared() {
        tones?.release()
        tones = null
    }

    private companion object {
        const val LOOKUP_DEBOUNCE_MILLIS = 250L
        const val MIN_LOOKUP_DIGITS = 3
        const val TONE_VOLUME = 70
        const val TONE_MILLIS = 120
        val DTMF = mapOf(
            '0' to ToneGenerator.TONE_DTMF_0, '1' to ToneGenerator.TONE_DTMF_1, '2' to ToneGenerator.TONE_DTMF_2,
            '3' to ToneGenerator.TONE_DTMF_3, '4' to ToneGenerator.TONE_DTMF_4, '5' to ToneGenerator.TONE_DTMF_5,
            '6' to ToneGenerator.TONE_DTMF_6, '7' to ToneGenerator.TONE_DTMF_7, '8' to ToneGenerator.TONE_DTMF_8,
            '9' to ToneGenerator.TONE_DTMF_9, '*' to ToneGenerator.TONE_DTMF_S, '#' to ToneGenerator.TONE_DTMF_P,
        )
    }
}
