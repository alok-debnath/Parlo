package io.github.alokdebnath.parlo.feature.dialer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.provider.Settings
import androidx.annotation.RequiresPermission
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
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DialerUiState(
    val number: String = "",
    val matches: List<KeypadMatch> = emptyList(),
    /** The contact the typed number already belongs to, if any. */
    val exactContact: CallerInfo? = null,
    /** SIMs to offer a call button for; more than one means One UI's two call buttons. */
    val accounts: List<PhoneAccount> = emptyList(),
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
    private val number = MutableStateFlow("")
    private val exact = MutableStateFlow<CallerInfo?>(null)
    private val accounts = MutableStateFlow(dialableAccounts())
    private var tones: ToneGenerator? = null

    private val matches = combine(number, contacts.observeContacts(), contacts.observePhones()) { typed, list, phones ->
        // A number saved twice in one contact would otherwise be listed (and keyed) twice.
        keypadMatches(typed, list, phones).distinctBy { it.contact.id to it.number.filter(Char::isDigit) }
    }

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

    fun setNumber(value: String) = number.update { value }

    fun type(char: Char) {
        number.update { it + char }
        playTone(char)
        if (callPlacer.handleSecretCode(number.value)) number.value = ""
    }

    fun delete() = number.update { it.dropLast(1) }

    fun clear() = number.update { "" }

    fun refreshAccounts() {
        accounts.value = dialableAccounts()
    }

    @RequiresPermission(Manifest.permission.CALL_PHONE)
    fun call(number: String = this.number.value, account: PhoneAccount? = null) {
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
        val enabled = Settings.System.getInt(context.contentResolver, Settings.System.DTMF_TONE_WHEN_DIALING, 1) == 1
        if (!enabled) return
        val generator =
            tones
                ?: runCatching { ToneGenerator(AudioManager.STREAM_DTMF, TONE_VOLUME) }.getOrNull()?.also { tones = it }
        generator?.startTone(tone, TONE_MILLIS)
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
