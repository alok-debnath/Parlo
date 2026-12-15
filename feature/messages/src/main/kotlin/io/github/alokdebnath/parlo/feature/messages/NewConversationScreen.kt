package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.HideTabBar
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.component.singleCard
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import kotlinx.serialization.Serializable

/** A new message; [draft] (from an sms: link) goes into the conversation once someone is chosen. */
@Serializable
data class NewConversationKey(val draft: String? = null, val attachments: List<String> = emptyList()) : NavKey

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewConversationScreen(
    draft: String? = null,
    attachmentCount: Int = 0,
    onBack: () -> Unit,
    onStart: (threadId: Long) -> Unit,
    viewModel: NewConversationViewModel = hiltViewModel(),
) {
    HideTabBar()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val canStart = state.recipients.isNotEmpty() || state.typedNumber != null
    val messenger = rememberMessenger()
    val cannotStart = stringResource(R.string.feature_messages_not_sent_not_default)
    Box(Modifier.fillMaxSize().imePadding()) {
        LargeHeaderList(
            title = stringResource(R.string.feature_messages_new),
            navigationIcon = { ParloBackButton(onBack) },
        ) {
            // A message to send (forwarded, or from an sms: link): shown so the user knows what goes.
            if (!draft.isNullOrBlank() || attachmentCount > 0) {
                singleCard(key = "draft") {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(R.string.feature_messages_forward_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!draft.isNullOrBlank()) {
                            Text(
                                draft,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (attachmentCount > 0) {
                            Text(
                                pluralStringResource(
                                    R.plurals.feature_messages_forward_attachments,
                                    attachmentCount,
                                    attachmentCount,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            singleCard(key = "to") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AnimatedVisibility(
                        visible = state.recipients.isNotEmpty(),
                        enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
                        exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.recipients.forEach { person ->
                                RecipientChip(person, onRemove = { viewModel.remove(person) })
                            }
                        }
                    }
                    ParloTextField(
                        value = state.query,
                        onValueChange = viewModel::setQuery,
                        hint = stringResource(R.string.feature_messages_to_hint),
                        clearDescription = stringResource(R.string.feature_messages_clear),
                        autoFocus = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Next),
                        onKeyboardAction = { state.typedNumber?.let { viewModel.add(Recipient(it)) } },
                    )
                    ParloButton(
                        text = stringResource(R.string.feature_messages_start),
                        onClick = { viewModel.start(onStart, onFailed = { messenger.show(cannotStart) }) },
                        enabled = canStart,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            state.typedNumber?.let { number ->
                singleCard(key = "typed") {
                    ParloRow(
                        title = stringResource(R.string.feature_messages_send_to, number),
                        leading = { Avatar(name = null, size = 40.dp) },
                        onClick = { viewModel.add(Recipient(number)) },
                    )
                }
            }
            val people = state.suggestions
            people.forEachIndexed { index, person ->
                item(key = "person-${person.number}-${person.name}") {
                    ParloRow(
                        title = person.name ?: person.number,
                        subtitle = person.number.takeIf { person.name != null },
                        leading = { Avatar(name = person.name, photoUri = person.photoUri, size = 40.dp) },
                        onClick = { viewModel.add(person) },
                        modifier = Modifier
                            .groupedItem(roundTop = index == 0, roundBottom = index == people.lastIndex)
                            .animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecipientChip(person: Recipient, onRemove: () -> Unit) {
    val label = stringResource(R.string.feature_messages_remove_recipient, person.name ?: person.number)
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Card))
            .pressable(onClick = onRemove, pressedScale = PressScale.Button, onClickLabel = label)
            .padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Avatar(name = person.name, photoUri = person.photoUri, size = 24.dp)
        Text(person.name ?: person.number, style = MaterialTheme.typography.labelLarge)
        Icon(ParloIcons.X, contentDescription = null, modifier = Modifier.size(14.dp))
    }
}
