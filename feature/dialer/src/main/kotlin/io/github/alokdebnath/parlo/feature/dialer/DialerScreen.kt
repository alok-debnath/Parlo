package io.github.alokdebnath.parlo.feature.dialer

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.Dialpad
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.model.PhoneAccount
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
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
    modifier: Modifier = Modifier,
    viewModel: DialerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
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

    Column(modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = 80.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.End) {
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

        Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = state.number,
                style = ParloThemeExtras.typography.numberLarge,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            )
            val exact = state.exactContact
            when {
                exact != null -> TextButton(onClick = {
                    exact.contactId?.let(onOpenContact)
                }) { Text(exact.name.orEmpty()) }

                state.number.count(Char::isDigit) >= 3 -> TextButton(onClick = { onAddContact(state.number) }) {
                    Text(stringResource(R.string.feature_dialer_add_to_contacts))
                }

                else -> Spacer(Modifier.height(48.dp))
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(state.matches, key = { it.contact.id.toString() + it.number }) { match ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(onClick = {
                                viewModel.setNumber(match.number)
                            }, onLongClick = { onOpenContact(match.contact.id) })
                            .padding(horizontal = 24.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Avatar(name = match.contact.name, photoUri = match.contact.photoUri, size = 36.dp)
                        Column(Modifier.weight(1f)) {
                            Text(match.contact.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            Text(
                                match.number,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { call(match.number) }) {
                            Icon(
                                Icons.Filled.Call,
                                contentDescription = stringResource(R.string.feature_dialer_call),
                                tint = ParloGreen,
                            )
                        }
                    }
                }
            }
        }

        Dialpad(
            onKey = { digit ->
                haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap)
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 12.dp),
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
                        .combinedClickable(onClick = onDelete, onLongClick = onClear)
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
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.feature_dialer_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            buildList {
                if (hasNumber) {
                    add(R.string.feature_dialer_message to onMessage)
                    add(R.string.feature_dialer_pause to onPause)
                    add(R.string.feature_dialer_wait to onWait)
                }
                add(R.string.feature_dialer_paste to onPaste)
                add(R.string.feature_dialer_speed_dial to onSpeedDial)
                add(R.string.feature_dialer_settings to onSettings)
            }.forEach { (label, action) ->
                DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                    open = false
                    action()
                })
            }
        }
    }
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
