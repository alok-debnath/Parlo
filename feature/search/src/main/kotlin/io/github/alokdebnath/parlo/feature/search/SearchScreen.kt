package io.github.alokdebnath.parlo.feature.search

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_END
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.SectionHeader
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.SharedKeys
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.sharedContainerAcrossScreens
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallType
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import io.github.alokdebnath.parlo.core.model.isMissedKind
import java.util.Date

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenContact: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val onCall: (String) -> Unit = viewModel::call
    val results by viewModel.results.collectAsStateWithLifecycle()
    val access = rememberSearchAccess()
    val field = rememberTextFieldState()
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect(viewModel::onQueryChange) }
    // Scrolling the results puts the keyboard away so they can be read.
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) focusManager.clearFocus()
        }
    }

    LargeHeaderList(
        title = stringResource(R.string.feature_search_title),
        modifier = modifier,
        state = listState,
        navigationIcon = {
            ParloIconButton(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.feature_search_back),
                onClick = onBack,
            )
        },
    ) {
        stickyHeader(key = "field", contentType = "field") {
            SearchField(field)
        }
        val current = results
        when {
            !access.granted -> item(key = "permission", contentType = "state") {
                StateBox {
                    EmptyState(
                        icon = Icons.Filled.Lock,
                        title = stringResource(R.string.feature_search_permission_title),
                        message = stringResource(R.string.feature_search_permission_message),
                        action = {
                            ParloButton(
                                text = stringResource(
                                    if (access.needsSettings) {
                                        R.string.feature_search_permission_settings
                                    } else {
                                        R.string.feature_search_permission_action
                                    },
                                ),
                                onClick = access.request,
                            )
                        },
                    )
                }
            }

            current == null -> item(key = "initial", contentType = "state") {
                StateBox {
                    EmptyState(
                        icon = Icons.Filled.Search,
                        title = stringResource(R.string.feature_search_initial_title),
                        message = stringResource(R.string.feature_search_initial_message),
                    )
                }
            }

            current.isEmpty -> item(key = "empty", contentType = "state") {
                StateBox {
                    EmptyState(
                        icon = Icons.Filled.SearchOff,
                        title = stringResource(R.string.feature_search_empty_title),
                        message = stringResource(R.string.feature_search_empty_message, current.query),
                    )
                }
            }

            else -> {
                resultCard(
                    key = "contacts",
                    header = R.string.feature_search_contacts,
                    rows = current.contacts.map { hit ->
                        "c${hit.contact.id}" to
                            { ContactResultRow(hit, onOpenContact, onCall) }
                    },
                )
                resultCard(
                    key = "calls",
                    header = R.string.feature_search_calls,
                    rows = current.unsavedCalls.map { call -> "u${call.id}" to { UnsavedCallRow(call, onCall) } },
                )
            }
        }
    }
}

/** The empty and starting states sit in a list item, so they take a share of the height, not all of it. */
@Composable
private fun LazyItemScope.StateBox(content: @Composable () -> Unit) {
    Box(Modifier.fillParentMaxHeight(STATE_HEIGHT_FRACTION).animateItem()) { content() }
}

/** A captioned card of rows; rows slide and fade as results change. */
private fun LazyListScope.resultCard(key: String, header: Int, rows: List<Pair<String, @Composable () -> Unit>>) {
    if (rows.isEmpty()) return
    item(key = "$key-header", contentType = "header") {
        SectionHeader(stringResource(header), Modifier.animateItem())
    }
    rows.forEachIndexed { index, (rowKey, row) ->
        // The last row ends the card, so the list's rounded top edge follows it as it scrolls away.
        item(key = rowKey, contentType = if (index == rows.size - 1) CARD_END else key) {
            Column(Modifier.animateItem().groupedItem(index, rows.size)) {
                row()
                if (index < rows.size - 1) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = ParloSpacing.rowInset),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }
    item(key = "$key-gap", contentType = "gap") { Spacer(Modifier.animateItem().height(16.dp)) }
}

@Composable
private fun SearchField(field: TextFieldState, modifier: Modifier = Modifier) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val hint = stringResource(R.string.feature_search_hint)
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    // Opaque, so results scroll cleanly under it.
    Box(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = ParloSpacing.cardMargin, vertical = 8.dp),
    ) {
        BasicTextField(
            state = field,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 17.sp,
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { focusManager.clearFocus() },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .semantics { contentDescription = hint },
            decorator = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .sharedContainerAcrossScreens(SharedKeys.SEARCH, CircleShape)
                        .height(FIELD_HEIGHT)
                        .clip(RoundedCornerShape(FIELD_HEIGHT / 2))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        val hintAlpha by animateFloatAsState(
                            if (field.text.isEmpty()) 1f else 0f,
                            ParloMotion.standard(),
                            label = "hint",
                        )
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            // The field itself carries the label, so TalkBack skips the placeholder.
                            modifier = Modifier
                                .graphicsLayer { alpha = hintAlpha }
                                .clearAndSetSemantics {},
                        )
                        inner()
                    }
                    AnimatedVisibility(
                        visible = field.text.isNotEmpty(),
                        enter = fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.bouncy(), initialScale = 0.6f),
                        exit = fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 0.6f),
                    ) {
                        Box(
                            Modifier
                                .size(TOUCH_TARGET)
                                .clip(CircleShape)
                                .pressable(onClick = {
                                    field.clearText()
                                    focusRequester.requestFocus()
                                }),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.feature_search_clear),
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun ContactResultRow(hit: ContactHit, onOpenContact: (Long) -> Unit, onCall: (String) -> Unit) {
    val contact = hit.contact
    val primary = MaterialTheme.colorScheme.primary
    val name = remember(contact.name, hit.highlights, primary) {
        highlighted(contact.name, hit.highlights, primary)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(onClick = { onOpenContact(contact.id) }, pressedScale = 1f, highlight = true)
            .padding(start = ParloSpacing.rowInset, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Avatar(name = contact.name, photoUri = contact.photoUri)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 23.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (hit.kind == MatchKind.Number && hit.number != null) {
                CaptionLine(hit.number)
            }
            hit.recentCalls.forEach { call -> CallLine(call) }
        }
        hit.number?.let { number -> CallButton(contact.name, number, onCall) }
    }
}

@Composable
private fun UnsavedCallRow(call: CallLogEntry, onCall: (String) -> Unit) {
    val title = call.cachedName ?: call.number.ifEmpty { stringResource(R.string.feature_search_private_number) }
    val canCall = call.number.isNotEmpty() && call.presentation == NumberPresentation.Allowed
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(onClick = if (canCall) ({ onCall(call.number) }) else null, pressedScale = 1f, highlight = true)
            .padding(start = ParloSpacing.rowInset, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Avatar(name = call.cachedName, photoUri = call.cachedPhotoUri)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 23.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            CallLine(call)
        }
        if (canCall) {
            CallButton(title, call.number, onCall)
        }
    }
}

@Composable
private fun CallButton(label: String, number: String, onCall: (String) -> Unit) {
    Box(
        Modifier
            .size(TOUCH_TARGET)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .pressable(onClick = { onCall(number) }, pressedScale = 0.9f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Call,
            contentDescription = stringResource(R.string.feature_search_call, label),
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun CaptionLine(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** "Outgoing · Today, 14:05", in the error colour for calls that were missed. */
@Composable
private fun CallLine(call: CallLogEntry) {
    val context = LocalContext.current
    val day = remember(call.dateMillis) {
        DateUtils.getRelativeTimeSpanString(
            call.dateMillis,
            System.currentTimeMillis(),
            DateUtils.DAY_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE,
        ).toString()
    }
    val time = remember(call.dateMillis) { DateFormat.getTimeFormat(context).format(Date(call.dateMillis)) }
    val whenText = stringResource(R.string.feature_search_call_when, day, time)
    CaptionLine(
        text = stringResource(R.string.feature_search_call_line, stringResource(call.type.labelRes()), whenText),
        color = if (call.type.isMissedKind) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    )
}

private fun CallType.labelRes(): Int = when (this) {
    CallType.Incoming -> R.string.feature_search_type_incoming
    CallType.Outgoing -> R.string.feature_search_type_outgoing
    CallType.Missed -> R.string.feature_search_type_missed
    CallType.Rejected -> R.string.feature_search_type_rejected
    CallType.Blocked -> R.string.feature_search_type_blocked
    CallType.Voicemail -> R.string.feature_search_type_voicemail
    CallType.AnsweredElsewhere -> R.string.feature_search_type_elsewhere
}

private fun highlighted(name: String, ranges: List<IntRange>, accent: Color): AnnotatedString = buildAnnotatedString {
    var at = 0
    for (range in ranges.sortedBy { it.first }) {
        val start = maxOf(range.first, at)
        val end = minOf(range.last + 1, name.length)
        if (start >= end) continue
        append(name.substring(at, start))
        withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) {
            append(name.substring(start, end))
        }
        at = end
    }
    append(name.substring(at))
}

private val FIELD_HEIGHT = 52.dp
private val TOUCH_TARGET = 48.dp
private const val STATE_HEIGHT_FRACTION = 0.6f
