package io.github.alokdebnath.parlo.feature.dialer

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.Dialpad
import io.github.alokdebnath.parlo.core.designsystem.component.KEY_SIZE
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.rememberLastNonNull
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.SharedKeys
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.motion.sharedContainerAcrossScreens
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.model.PhoneAccount
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

@Serializable
data class DialerKey(val initialNumber: String = "") : NavKey

/** One UI's keypad: the typed number, matching contacts, the dial pad, and call buttons. */
@Composable
fun DialerScreen(
    initialNumber: String,
    onOpenSettings: () -> Unit,
    onOpenSpeedDial: () -> Unit,
    onAddContact: (String) -> Unit,
    onOpenContact: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DialerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val longPressPlus = stringResource(R.string.feature_dialer_long_press_plus)
    val longPressVoicemail = stringResource(R.string.feature_dialer_long_press_voicemail)
    val longPressSpeedDial = stringResource(R.string.feature_dialer_long_press_speed_dial)
    var askSpeedDial by rememberSaveable { mutableStateOf<Int?>(null) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }

    LaunchedEffect(initialNumber) { if (initialNumber.isNotEmpty()) viewModel.setNumber(initialNumber) }
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }

    @SuppressLint("MissingPermission") // Checked or requested just before.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pending?.invoke()
        pending = null
    }

    // Every way of placing a call goes through here, so each asks for the permission when needed.
    @SuppressLint("MissingPermission")
    fun withCallPermission(action: () -> Unit) {
        val granted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
                PackageManager.PERMISSION_GRANTED
        if (granted) {
            action()
        } else {
            pending = action
            permission.launch(Manifest.permission.CALL_PHONE)
        }
    }

    @SuppressLint("MissingPermission")
    fun call(number: String, account: PhoneAccount? = null) = withCallPermission { viewModel.call(number, account) }

    @SuppressLint("MissingPermission")
    fun callVoicemail() = withCallPermission { viewModel.callVoicemail() }

    // The keys are handed these stable wrappers, so a key press (which changes the typed number)
    // doesn't recompose all twelve of them.
    val currentCall by rememberUpdatedState(::call)
    val currentVoicemail by rememberUpdatedState(::callVoicemail)
    val currentAskSpeedDial by rememberUpdatedState { key: Int -> askSpeedDial = key }
    val onKey = remember(viewModel) { { digit: Char -> viewModel.type(digit) } }
    val longPressLabel = remember(longPressPlus, longPressVoicemail, longPressSpeedDial) {
        { digit: Char ->
            when (digit) {
                '0' -> longPressPlus
                '1' -> longPressVoicemail
                in '2'..'9' -> longPressSpeedDial
                else -> null
            }
        }
    }
    // The digit was typed when the key went down; a long press that handles it takes it back.
    val onLongPress = remember(viewModel) {
        { digit: Char ->
            when {
                digit == '0' -> {
                    viewModel.replaceLast('+')
                    true
                }

                viewModel.typed != digit.toString() -> false

                digit == '1' -> {
                    viewModel.clear()
                    currentVoicemail()
                    true
                }

                digit in '2'..'9' -> {
                    viewModel.clear()
                    val key = digit.digitToInt()
                    val number = viewModel.speedDialNumber(key)
                    if (number != null) currentCall(number, null) else currentAskSpeedDial(key)
                    true
                }

                else -> false
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        // Everything but the keys has a fixed height; the keys shrink to fit short screens.
        val keySize = ((maxHeight - FIXED_HEIGHT) / 4 - 10.dp).coerceIn(48.dp, KEY_SIZE)
        Column(Modifier.fillMaxSize().padding(bottom = TAB_BAR_ROOM)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
                ParloIconButton(
                    Icons.Filled.Search,
                    stringResource(R.string.feature_dialer_search),
                    onClick = onOpenSearch,
                    // Grows into the search screen's field as that screen opens.
                    modifier = Modifier.sharedContainerAcrossScreens(SharedKeys.SEARCH, CircleShape),
                )
                KeypadMenu(
                    hasNumber = state.number.isNotEmpty(),
                    onPause = { viewModel.type(',') },
                    onWait = { viewModel.type(';') },
                    onPaste = {
                        context.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.text
                            ?.filter { it.isDigit() || it in "+*#,;" }
                            ?.takeIf { it.isNotEmpty() }
                            ?.let { viewModel.setNumber(it.toString()) }
                    },
                    onMessage = { ExternalActions.message(context, viewModel.typed) },
                    onSpeedDial = onOpenSpeedDial,
                    onSettings = onOpenSettings,
                )
            }

            // Matching contacts fill the space at the top, nearest first, as in One UI.
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
            ) {
                itemsIndexed(
                    state.matches,
                    key = { _, match -> "${match.contact.id}|${match.number}" },
                    contentType = { index, _ -> if (index == state.matches.size - 1) CARD_END else "match" },
                ) { index, match ->
                    MatchRow(
                        match = match,
                        typed = state.number,
                        onPick = { viewModel.setNumber(match.number) },
                        onOpen = { onOpenContact(match.contact.id) },
                        onCall = { call(match.number) },
                        modifier = Modifier.groupedItem(index, state.matches.size).animateItem(),
                        showDivider = index < state.matches.size - 1,
                    )
                }
            }

            NumberDisplay(
                number = state.number,
                name = state.exactContact?.name,
                onName = { state.exactContact?.contactId?.let(onOpenContact) },
                onAddContact = { onAddContact(viewModel.typed) },
            )

            Dialpad(
                keySize = keySize,
                longPressLabel = longPressLabel,
                onKey = onKey,
                onLongPress = onLongPress,
                modifier = Modifier.padding(horizontal = 24.dp),
            )

            CallRow(
                accounts = state.accounts,
                hasNumber = state.number.isNotEmpty(),
                onCall = { account -> call(viewModel.typed, account) },
                onDelete = viewModel::delete,
                onClear = viewModel::clear,
            )
        }
    }

    val askedKey = rememberLastNonNull(askSpeedDial)
    ParloDialog(
        visible = askSpeedDial != null,
        onDismiss = { askSpeedDial = null },
        confirmLabel = stringResource(R.string.feature_dialer_assign),
        onConfirm = onOpenSpeedDial,
        dismissLabel = stringResource(R.string.feature_dialer_cancel),
        text = askedKey?.let { stringResource(R.string.feature_dialer_speed_dial_ask, it) },
    )
}

/** What sits under the typed number: who it belongs to, an offer to save it, or nothing. */
private data class NumberLine(val name: String?, val canAdd: Boolean)

/** The typed number, large and formatted, with who it belongs to (or an offer to save it) under it. */
@Composable
private fun NumberDisplay(number: String, name: String?, onName: () -> Unit, onAddContact: () -> Unit) {
    val context = LocalContext.current
    val country = remember { phoneCountry(context) }
    val formatted = remember(number, country) { formatForDisplay(number, country) }
    val line = NumberLine(name, canAdd = name == null && number.count(Char::isDigit) >= 3)
    // Long numbers step down in size; the size glides instead of jumping between steps.
    val fontSize by animateFloatAsState(
        targetValue = when {
            formatted.length > 20 -> 22f
            formatted.length > 14 -> 28f
            else -> 36f
        },
        animationSpec = ParloMotion.standard(),
        label = "number size",
    )
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // A new digit rises and fades in where it lands, instead of just appearing.
        // Decided while composing, so the new digit's very first frame is already hidden.
        val lastLength = remember { intArrayOf(formatted.length) }
        val grew = formatted.length > lastLength[0]
        lastLength[0] = formatted.length
        val appear = remember(formatted) { Animatable(if (grew) 0f else 1f) }
        LaunchedEffect(appear) { appear.animateTo(1f, ParloMotion.standard()) }
        val ink = LocalContentColor.current
        val shown = if (formatted.isEmpty() || appear.value >= 1f) {
            AnnotatedString(formatted)
        } else {
            buildAnnotatedString {
                append(formatted.dropLast(1))
                withStyle(
                    SpanStyle(
                        color = ink.copy(alpha = ink.alpha * appear.value),
                        baselineShift = BaselineShift(-DIGIT_RISE * (1f - appear.value)),
                    ),
                ) { append(formatted.last()) }
            }
        }
        Text(
            text = shown,
            // Numbers read left to right in every language.
            style = ParloThemeExtras.typography.numberLarge.copy(
                fontSize = fontSize.sp,
                textDirection = TextDirection.Ltr,
            ),
            maxLines = 1,
            overflow = TextOverflow.StartEllipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        AnimatedContent(
            targetState = line,
            transitionSpec = {
                (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.standard(), initialScale = 0.9f))
                    .togetherWith(
                        fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 0.9f),
                    )
            },
            contentAlignment = Alignment.Center,
            modifier = Modifier.height(48.dp),
            label = "number line",
        ) { current ->
            when {
                current.name != null -> ParloButton(
                    text = current.name,
                    style = ButtonStyle.Text,
                    onClick = onName,
                )

                current.canAdd -> ParloButton(
                    text = stringResource(R.string.feature_dialer_add_to_contacts),
                    style = ButtonStyle.Text,
                    icon = Icons.Filled.PersonAdd,
                    onClick = onAddContact,
                )

                else -> Spacer(Modifier.height(48.dp))
            }
        }
    }
}

/** A contact matching the typed digits: tap to use the number, long-press to open the contact. */
@Composable
private fun MatchRow(
    match: KeypadMatch,
    typed: String,
    onPick: () -> Unit,
    onOpen: () -> Unit,
    onCall: () -> Unit,
    modifier: Modifier,
    showDivider: Boolean,
) {
    val accent = MaterialTheme.colorScheme.primary
    val nameText = remember(match, typed, accent) {
        if (match.matchedName) {
            highlightLetters(
                match.contact.name,
                typed,
                accent,
            )
        } else {
            AnnotatedString(match.contact.name)
        }
    }
    val numberText = remember(match, typed, accent) { highlightDigits(match.number, typed, accent) }
    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(onClick = onPick, onLongClick = onOpen, pressedScale = 0.985f, role = null, highlight = true)
                .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Avatar(name = match.contact.name, photoUri = match.contact.photoUri, size = 40.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    nameText,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    numberText,
                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            ParloIconButton(
                Icons.Filled.Call,
                stringResource(R.string.feature_dialer_call),
                onClick = onCall,
                tint = ParloGreen,
            )
        }
        if (showDivider) {
            HorizontalDivider(
                Modifier.padding(start = 70.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
        }
    }
}

/** The name with the letters the typed digits spell (T9) in bold accent. */
private fun highlightLetters(name: String, typed: String, accent: Color): AnnotatedString = buildAnnotatedString {
    append(name)
    t9MatchedIndices(name, typed).forEach { i ->
        addStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold), i, i + 1)
    }
}

/** The number with the digits the user typed in bold accent, when they appear in a run. */
private fun highlightDigits(number: String, typed: String, accent: Color): AnnotatedString {
    val digits = typed.filter(Char::isDigit)
    if (digits.isEmpty()) return AnnotatedString(number)
    val onlyDigits = number.filter(Char::isDigit)
    val at = onlyDigits.indexOf(digits)
    if (at < 0) return AnnotatedString(number)
    // Map the digit-only range back onto the formatted number.
    var seen = 0
    var start = -1
    var end = -1
    number.forEachIndexed { i, c ->
        if (c.isDigit()) {
            if (seen == at) start = i
            if (seen == at + digits.length - 1) end = i + 1
            seen++
        }
    }
    if (start < 0 || end < 0) return AnnotatedString(number)
    return buildAnnotatedString {
        append(number)
        addStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold), start, end)
    }
}

/** Formats as the phone's country writes numbers ("98765 43210", "(555) 123-4567"); raw while partial. */
private fun formatForDisplay(number: String, country: String): String {
    if (number.isEmpty() || number.any { it in ",;*#" }) return number
    return PhoneNumberUtils.formatNumber(number, country) ?: number
}

/** The country numbers are dialled in: the SIM's, then the network's, then the language setting's. */
private fun phoneCountry(context: Context): String {
    val telephony = context.getSystemService(TelephonyManager::class.java)
    return listOfNotNull(telephony?.simCountryIso, telephony?.networkCountryIso, Locale.getDefault().country)
        .firstOrNull { it.isNotBlank() }
        ?.uppercase(Locale.ROOT)
        ?: "US"
}

/** Space the keypad needs besides its keys: menu, number display, call row and padding. */
private val FIXED_HEIGHT = 48.dp + 96.dp + 96.dp + 120.dp

/** Room for the floating tab bar below the call button. */
private val TAB_BAR_ROOM = 76.dp

@Composable
private fun CallRow(
    accounts: List<PhoneAccount>,
    hasNumber: Boolean,
    onCall: (PhoneAccount?) -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = ParloSpacing.textStart, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.size(56.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            if (accounts.size > 1) {
                accounts.forEach { account ->
                    CallButton(
                        onClick = { onCall(account) },
                        label = account.label,
                        modifier = Modifier.height(64.dp).weight(1f),
                    )
                }
            } else {
                CallButton(onClick = { onCall(null) }, modifier = Modifier.size(72.dp))
            }
        }
        Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            BackspaceKey(visible = hasNumber, onDelete = onDelete, onClear = onClear)
        }
    }
}

/** Backspace: pops in with the first digit and out with the last; hold to clear. */
@Composable
private fun BackspaceKey(visible: Boolean, onDelete: () -> Unit, onClear: () -> Unit) {
    val label = stringResource(R.string.feature_dialer_delete)
    val clearLabel = stringResource(R.string.feature_dialer_clear)
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(ParloMotion.bouncy(), initialScale = 0.4f) + fadeIn(ParloMotion.standard()),
        exit = scaleOut(ParloMotion.standard(), targetScale = 0.4f) + fadeOut(ParloMotion.standard()),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .pressable(
                    onClick = onDelete,
                    onLongClick = onClear,
                    pressedScale = 0.88f,
                    onLongClickLabel = clearLabel,
                )
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = null)
        }
    }
}

/** The green call button: a circle, or a pill with the SIM's name when there is one per SIM. */
@Composable
private fun CallButton(onClick: () -> Unit, modifier: Modifier, label: String? = null) {
    val haptics = rememberHaptics()
    val description = label ?: stringResource(R.string.feature_dialer_call)
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(ParloGreen)
            .pressable(
                onClick = {
                    haptics.confirm()
                    onClick()
                },
                haptic = false,
                pressedScale = 0.9f,
            )
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
        if (label != null) {
            Text(
                label,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp, end = 12.dp),
            )
        }
    }
}

@Composable
private fun KeypadMenu(
    hasNumber: Boolean,
    onPause: () -> Unit,
    onWait: () -> Unit,
    onPaste: () -> Unit,
    onMessage: () -> Unit,
    onSpeedDial: () -> Unit,
    onSettings: () -> Unit,
) {
    MoreMenuButton(
        contentDescription = stringResource(R.string.feature_dialer_more),
        entries = buildList {
            if (hasNumber) {
                add(MenuEntry(stringResource(R.string.feature_dialer_message), onClick = onMessage))
                add(MenuEntry(stringResource(R.string.feature_dialer_pause), onClick = onPause))
                add(MenuEntry(stringResource(R.string.feature_dialer_wait), onClick = onWait))
            }
            add(MenuEntry(stringResource(R.string.feature_dialer_paste), onClick = onPaste))
            add(MenuEntry(stringResource(R.string.feature_dialer_speed_dial), onClick = onSpeedDial))
            add(MenuEntry(stringResource(R.string.feature_dialer_settings), onClick = onSettings))
        },
    )
}

@Serializable
data object SpeedDialKey : NavKey

/** Speed dial numbers 2–9; 1 is always voicemail. */
@Composable
fun SpeedDialScreen(onBack: () -> Unit, viewModel: SpeedDialViewModel = hiltViewModel()) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        scope.launch { picked = readNumber(context, uri) }
    }
    LargeHeaderList(
        title = stringResource(R.string.feature_dialer_speed_dial),
        navigationIcon = {
            ParloIconButton(
                Icons.AutoMirrored.Filled.ArrowBack,
                stringResource(R.string.feature_dialer_back),
                onClick = onBack,
            )
        },
    ) {
        val keys = (1..9).toList()
        keys.forEachIndexed { index, key ->
            item(key = key, contentType = if (index == keys.size - 1) CARD_END else null) {
                Column(Modifier.animateItem().groupedItem(index, keys.size)) {
                    // Blank until the saved numbers are read, so no key flashes as empty.
                    val entry = entries?.get(key)
                    val unassigned = key != 1 && entries != null && entry == null
                    val title = when {
                        key == 1 -> stringResource(R.string.feature_dialer_speed_dial_voicemail)
                        unassigned -> stringResource(R.string.feature_dialer_speed_dial_empty)
                        else -> entry?.let { it.contactName ?: it.number }.orEmpty()
                    }
                    val subtitle = entry?.takeIf { it.contactName != null }?.number
                    // The text cross-fades when a slot is assigned or cleared.
                    AnimatedContent(
                        targetState = title to subtitle,
                        transitionSpec = {
                            fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard())
                        },
                        label = "speed dial $key",
                    ) { (shownTitle, shownSubtitle) ->
                        ParloRow(
                            title = shownTitle,
                            titleColor = if (unassigned) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                Color.Unspecified
                            },
                            subtitle = shownSubtitle,
                            onClick = if (key == 1 || entries == null) null else ({ editing = key }),
                            leading = { SlotNumber(key) },
                        )
                    }
                    if (index < keys.size - 1) {
                        HorizontalDivider(
                            Modifier.padding(horizontal = ParloSpacing.rowInset),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }
                }
            }
        }
    }
    val editedKey = rememberLastNonNull(editing)
    var number by rememberSaveable { mutableStateOf("") }
    // The field starts from the saved number each time the dialog opens.
    // It waits for the saved numbers, so Save can't overwrite one with a blank field.
    val loaded = entries != null
    LaunchedEffect(editing, loaded) {
        val saved = entries
        if (editing != null && saved != null) number = saved[editing]?.number.orEmpty()
    }
    // A number chosen from the contact list lands in the field, to be checked and saved.
    LaunchedEffect(picked) {
        picked?.let {
            number = it
            picked = null
        }
    }
    val saveNumber = {
        editing?.let { viewModel.set(it, number) }
        editing = null
    }
    ParloDialog(
        visible = editing != null,
        onDismiss = { editing = null },
        confirmLabel = stringResource(R.string.feature_dialer_save),
        confirmEnabled = loaded,
        onConfirm = { editedKey?.let { viewModel.set(it, number) } },
        dismissLabel = stringResource(R.string.feature_dialer_cancel),
        title = editedKey?.let { stringResource(R.string.feature_dialer_speed_dial_assign_title, it) },
        // Nothing to remove from a slot that is empty.
        neutralLabel = stringResource(R.string.feature_dialer_remove)
            .takeIf { editedKey?.let { entries?.get(it) } != null },
        onNeutral = { editedKey?.let { viewModel.set(it, null) } },
        neutralDestructive = true,
    ) {
        Column(
            Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ParloButton(
                text = stringResource(R.string.feature_dialer_choose_contact),
                style = ButtonStyle.Tonal,
                icon = Icons.Filled.Contacts,
                onClick = {
                    contactPicker.launch(
                        Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            ParloTextField(
                value = number,
                onValueChange = { number = it },
                hint = stringResource(R.string.feature_dialer_number),
                clearDescription = stringResource(R.string.feature_dialer_clear),
                container = MaterialTheme.colorScheme.surfaceContainerHighest,
                autoFocus = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                onKeyboardAction = { saveNumber() },
            )
        }
    }
}

/** The key's number in a tonal circle, leading its row. */
@Composable
private fun SlotNumber(key: Int) {
    Box(
        Modifier.size(38.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            key.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

/** The phone number a contact picker result points at, or null when it can't be read. */
private suspend fun readNumber(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()
}

/** How far below the line a new digit starts, as a fraction of the text size. */
private const val DIGIT_RISE = 0.25f
