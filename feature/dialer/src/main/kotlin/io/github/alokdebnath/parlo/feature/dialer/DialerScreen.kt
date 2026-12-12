package io.github.alokdebnath.parlo.feature.dialer

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.Dialpad
import io.github.alokdebnath.parlo.core.designsystem.component.KEY_SIZE
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.model.PhoneAccount
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import java.util.Locale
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
    var pending by remember { mutableStateOf<Pair<String, PhoneAccount?>?>(null) }

    LaunchedEffect(initialNumber) { if (initialNumber.isNotEmpty()) viewModel.setNumber(initialNumber) }
    LifecycleResumeEffect(Unit) {
        viewModel.refreshAccounts()
        onPauseOrDispose {}
    }

    @SuppressLint("MissingPermission") // Checked or requested just before.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending?.let { (number, account) -> if (granted) viewModel.call(number, account) }
        pending = null
    }

    @SuppressLint("MissingPermission")
    fun call(number: String, account: PhoneAccount? = null) {
        val granted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
                PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.call(number, account)
        } else {
            pending = number to account
            permission.launch(Manifest.permission.CALL_PHONE)
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        // Everything but the keys has a fixed height; the keys shrink to fit short screens.
        val keySize = ((maxHeight - FIXED_HEIGHT) / 4 - 10.dp).coerceIn(48.dp, KEY_SIZE)
        Column(Modifier.fillMaxSize().padding(bottom = TAB_BAR_ROOM)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
                val haptics = rememberHaptics()
                IconButton(
                    onClick = {
                        haptics.tap()
                        onOpenSearch()
                    },
                ) {
                    Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.feature_dialer_search))
                }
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
                    onMessage = { ExternalActions.message(context, state.number) },
                    onSpeedDial = onOpenSpeedDial,
                    onSettings = onOpenSettings,
                )
            }

            // Matching contacts fill the space at the top, nearest first, as in One UI.
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
            ) {
                itemsIndexed(state.matches, key = { _, match ->
                    match.contact.id.toString() + match.number
                }) { index, match ->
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
                onAddContact = { onAddContact(state.number) },
            )

            Dialpad(
                keySize = keySize,
                longPressLabel = { digit ->
                    when (digit) {
                        '0' -> longPressPlus
                        '1' -> longPressVoicemail
                        in '2'..'9' -> longPressSpeedDial
                        else -> null
                    }
                },
                onKey = { digit ->
                    viewModel.type(digit)
                },
                onLongPress = { digit ->
                    when (digit) {
                        '0' -> {
                            viewModel.type('+')
                            true
                        }

                        '1' -> if (state.number.isEmpty()) {
                            viewModel.callVoicemail()
                            true
                        } else {
                            false
                        }

                        in '2'..'9' -> if (state.number.isEmpty()) {
                            val key = digit.digitToInt()
                            val number = viewModel.speedDialNumber(key)
                            if (number != null) call(number) else askSpeedDial = key
                            true
                        } else {
                            false
                        }

                        else -> false
                    }
                },
                modifier = Modifier.padding(horizontal = 24.dp),
            )

            CallRow(
                accounts = state.accounts,
                hasNumber = state.number.isNotEmpty(),
                onCall = { account -> call(state.number, account) },
                onDelete = viewModel::delete,
                onClear = viewModel::clear,
            )
        }
    }

    askSpeedDial?.let { key ->
        AlertDialog(
            onDismissRequest = { askSpeedDial = null },
            text = { Text(stringResource(R.string.feature_dialer_speed_dial_ask, key)) },
            confirmButton = {
                TextButton(onClick = {
                    askSpeedDial = null
                    onOpenSpeedDial()
                }) { Text(stringResource(R.string.feature_dialer_assign)) }
            },
            dismissButton = {
                TextButton(onClick = { askSpeedDial = null }) { Text(stringResource(R.string.feature_dialer_cancel)) }
            },
        )
    }
}

/** The typed number, large and formatted, with who it belongs to (or an offer to save it) under it. */
@Composable
private fun NumberDisplay(number: String, name: String?, onName: () -> Unit, onAddContact: () -> Unit) {
    val context = LocalContext.current
    val country = remember { phoneCountry(context) }
    val formatted = remember(number, country) { formatForDisplay(number, country) }
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AnimatedContent(
            targetState = formatted,
            transitionSpec = { fadeIn(tween(90)) togetherWith fadeOut(tween(90)) },
            label = "number",
        ) { text ->
            Text(
                text = text,
                // Numbers read left to right in every language; long ones step down in size.
                style = ParloThemeExtras.typography.numberLarge.copy(
                    fontSize = when {
                        text.length > 20 -> 22.sp
                        text.length > 14 -> 28.sp
                        else -> 36.sp
                    },
                    textDirection = TextDirection.Ltr,
                ),
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        when {
            name != null -> TextButton(onClick = onName) {
                Text(name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }

            number.count(Char::isDigit) >= 3 -> TextButton(onClick = onAddContact) {
                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(R.string.feature_dialer_add_to_contacts),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }

            else -> Spacer(Modifier.height(40.dp))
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
    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(onClick = onPick, onLongClick = onOpen, pressedScale = 0.985f, role = null)
                .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Avatar(name = match.contact.name, photoUri = match.contact.photoUri, size = 40.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    if (match.matchedName) {
                        highlightLetters(match.contact.name, typed, MaterialTheme.colorScheme.primary)
                    } else {
                        AnnotatedString(match.contact.name)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    highlightDigits(match.number, typed, MaterialTheme.colorScheme.primary),
                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            IconButton(onClick = onCall) {
                Icon(
                    Icons.Filled.Call,
                    contentDescription = stringResource(R.string.feature_dialer_call),
                    tint = ParloGreen,
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(Modifier.padding(start = 70.dp), color = MaterialTheme.colorScheme.outlineVariant)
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

@OptIn(ExperimentalFoundationApi::class)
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
                    Button(
                        onClick = { onCall(account) },
                        colors = ButtonDefaults.buttonColors(containerColor = ParloGreen, contentColor = Color.White),
                        modifier = Modifier.height(64.dp).weight(1f),
                    ) {
                        Icon(Icons.Filled.Call, contentDescription = null)
                        Text(
                            account.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            } else {
                val label = stringResource(R.string.feature_dialer_call)
                Surface(
                    onClick = { onCall(null) },
                    shape = CircleShape,
                    color = ParloGreen,
                    contentColor = Color.White,
                    modifier = Modifier.size(72.dp).semantics { contentDescription = label },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(32.dp))
                    }
                }
            }
        }
        Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            if (hasNumber) {
                val label = stringResource(R.string.feature_dialer_delete)
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .pressable(
                            onClick = onDelete,
                            onLongClick = onClear,
                            pressedScale = 0.88f,
                            onLongClickLabel = stringResource(R.string.feature_dialer_clear),
                        )
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = null)
                }
            }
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
fun SpeedDialScreen(onBack: () -> Unit, viewModel: DialerViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    LargeHeaderList(
        title = stringResource(R.string.feature_dialer_speed_dial),
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.feature_dialer_back),
                )
            }
        },
    ) {
        val keys = (1..9).toList()
        keys.forEachIndexed { index, key ->
            item(key = key) {
                Box(Modifier.groupedItem(index, keys.size)) {
                    ParloRow(
                        title = when (key) {
                            1 -> stringResource(R.string.feature_dialer_speed_dial_voicemail)
                            else -> state.speedDial[key] ?: stringResource(R.string.feature_dialer_speed_dial_empty)
                        },
                        onClick = if (key == 1) null else ({ editing = key }),
                        leading = { Text(key.toString(), style = MaterialTheme.typography.titleLarge) },
                    )
                }
            }
        }
    }
    editing?.let { key ->
        var number by rememberSaveable(key) { mutableStateOf(state.speedDial[key].orEmpty()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(stringResource(R.string.feature_dialer_speed_dial_assign_title, key)) },
            text = {
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = { Text(stringResource(R.string.feature_dialer_number)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setSpeedDial(key, number)
                    editing = null
                }) { Text(stringResource(R.string.feature_dialer_save)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.setSpeedDial(key, null)
                    editing = null
                }) { Text(stringResource(R.string.feature_dialer_remove)) }
            },
        )
    }
}
