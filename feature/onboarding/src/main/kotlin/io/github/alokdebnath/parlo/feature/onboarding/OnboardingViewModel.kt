package io.github.alokdebnath.parlo.feature.onboarding

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.appicon.AppIconSwitcher
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.data.util.isGranted
import io.github.alokdebnath.parlo.core.messaging.SmsRole
import io.github.alokdebnath.parlo.core.model.LauncherLook
import io.github.alokdebnath.parlo.core.telecom.DialerRole
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class OnboardingUiState(
    /** The page shown, an index into the setup's steps. Kept through rotation and process death. */
    val stepIndex: Int = 0,
    val isDefaultDialer: Boolean = false,
    val isDefaultSms: Boolean = false,
    /** The permission groups that are fully allowed. */
    val granted: Set<SetupPermission> = emptySet(),
    /** The permissions were asked for and some refused: the page then offers app settings. */
    val askedPermissions: Boolean = false,
    val look: LauncherLook = LauncherLook(),
) {
    internal val allGranted: Boolean get() = granted.containsAll(SetupPermission.on(Build.VERSION.SDK_INT))
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val appIcons: AppIconSwitcher,
    @ApplicationScope private val appScope: CoroutineScope,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val isDefault = MutableStateFlow(DialerRole.isHeld(context))
    private val isDefaultSms = MutableStateFlow(SmsRole.isHeld(context))
    private val granted = MutableStateFlow(grantedGroups())
    private val look = MutableStateFlow(LauncherLook())

    val uiState: StateFlow<OnboardingUiState> = combine(
        savedState.getStateFlow(KEY_STEP, 0),
        combine(isDefault, isDefaultSms, ::Pair),
        granted,
        savedState.getStateFlow(KEY_ASKED, false),
        look,
    ) { step, (dialer, sms), granted, asked, look ->
        OnboardingUiState(step, dialer, sms, granted, asked, look)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        OnboardingUiState(
            stepIndex = savedState[KEY_STEP] ?: 0,
            isDefaultDialer = isDefault.value,
            isDefaultSms = isDefaultSms.value,
            granted = granted.value,
        ),
    )

    init {
        viewModelScope.launch { look.value = withContext(Dispatchers.IO) { appIcons.current() } }
    }

    fun goTo(index: Int) {
        savedState[KEY_STEP] = index.coerceAtLeast(0)
    }

    /** Re-reads what the system allows: after a system dialog, and whenever the setup comes back into view. */
    fun refresh() {
        isDefault.value = DialerRole.isHeld(context)
        isDefaultSms.value = SmsRole.isHeld(context)
        granted.value = grantedGroups()
    }

    /** After the "default SMS app" dialog: moves on by itself if it was allowed. */
    fun onSmsRoleResult(steps: List<SetupStep>) {
        refresh()
        if (isDefaultSms.value) advanceSoon(SetupStep.MessagesApp, steps)
    }

    /** After the "default phone app" dialog: moves on by itself, after a beat to see the tick, if it was allowed. */
    fun onRoleResult(steps: List<SetupStep>) {
        refresh()
        if (isDefault.value) advanceSoon(SetupStep.PhoneApp, steps)
    }

    /** After the permission dialog: moves on by itself if everything was allowed. */
    fun onPermissionsResult(steps: List<SetupStep>) {
        refresh()
        if (granted.value.containsAll(SetupPermission.on(Build.VERSION.SDK_INT))) {
            advanceSoon(SetupStep.Permissions, steps)
        } else {
            savedState[KEY_ASKED] = true
        }
    }

    fun selectLook(transform: (LauncherLook) -> LauncherLook) {
        look.value = transform(look.value)
        viewModelScope.launch { look.value = appIcons.update(transform) }
    }

    /** Never shows the setup again. On the app's scope: leaving the setup clears this view model. */
    fun finish() {
        appScope.launch { settings.markSetupDone() }
    }

    private fun advanceSoon(from: SetupStep, steps: List<SetupStep>) {
        viewModelScope.launch {
            delay(AUTO_ADVANCE_MILLIS)
            // Only if the user is still on that page.
            val index = savedState[KEY_STEP] ?: 0
            if (steps.getOrNull(index) == from) goTo(index + 1)
        }
    }

    private fun grantedGroups(): Set<SetupPermission> = SetupPermission.on(Build.VERSION.SDK_INT).filter { group ->
        group.permissions.all(context::isGranted)
    }.toSet()

    private companion object {
        const val KEY_STEP = "step"
        const val KEY_ASKED = "asked_permissions"
        const val AUTO_ADVANCE_MILLIS = 700L
    }
}
