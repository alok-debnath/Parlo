package io.github.alokdebnath.parlo.feature.dialer

import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.RowDivider
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.rememberLastNonNull
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object SpeedDialKey : NavKey

/** Speed dial numbers 2–9; 1 is always voicemail. */
@Composable
fun SpeedDialScreen(onBack: () -> Unit, viewModel: SpeedDialViewModel = hiltViewModel()) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        scope.launch { picked = viewModel.readNumber(uri) }
    }
    LargeHeaderList(
        title = stringResource(R.string.feature_dialer_speed_dial),
        navigationIcon = { ParloBackButton(onBack) },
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
                    if (index < keys.size - 1) RowDivider()
                }
            }
        }
    }
    val editedKey = rememberLastNonNull(editing)
    val field = rememberTextFieldState()
    // The field starts from the saved number each time the dialog opens.
    // It waits for the saved numbers, so Save can't overwrite one with a blank field.
    val loaded = entries != null
    LaunchedEffect(editing, loaded) {
        val saved = entries
        if (editing != null && saved != null) field.setTextAndPlaceCursorAtEnd(saved[editing]?.number.orEmpty())
    }
    // A number chosen from the contact list lands in the field, to be checked and saved.
    LaunchedEffect(picked) {
        picked?.let {
            field.setTextAndPlaceCursorAtEnd(it)
            picked = null
        }
    }
    val saveNumber = {
        editing?.let { viewModel.set(it, field.text.toString()) }
        editing = null
    }
    ParloDialog(
        visible = editing != null,
        onDismiss = { editing = null },
        confirmLabel = stringResource(R.string.feature_dialer_save),
        confirmEnabled = loaded,
        onConfirm = { editedKey?.let { viewModel.set(it, field.text.toString()) } },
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
                backdrop = Backdrop.Overlay,
                icon = ParloIcons.AddressBook,
                onClick = {
                    contactPicker.launch(
                        Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            ParloTextField(
                state = field,
                hint = stringResource(R.string.feature_dialer_number),
                clearDescription = stringResource(R.string.feature_dialer_clear),
                backdrop = Backdrop.Overlay,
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
