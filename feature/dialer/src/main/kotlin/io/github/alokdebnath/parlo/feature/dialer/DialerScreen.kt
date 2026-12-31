package io.github.alokdebnath.parlo.feature.dialer

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.placeCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.data.util.isGranted
import io.github.alokdebnath.parlo.core.designsystem.component.Avatar
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_RADIUS
import io.github.alokdebnath.parlo.core.designsystem.component.Dialpad
import io.github.alokdebnath.parlo.core.designsystem.component.KEY_SIZE
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ReportContentReady
import io.github.alokdebnath.parlo.core.designsystem.component.RowDivider
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.highlightRanges
import io.github.alokdebnath.parlo.core.designsystem.component.rememberLastNonNull
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.SharedKeys
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.motion.sharedContainerAcrossScreens
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloGreen
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.model.PhoneAccount
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import io.github.alokdebnath.parlo.core.telecom.WhatsApp
import io.github.alokdebnath.parlo.core.telecom.phoneCountry
import io.github.alokdebnath.parlo.core.telecom.rememberWhatsAppInstalled
import kotlin.math.roundToInt
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.launch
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
    // The keypad needs nothing loaded to be usable.
    ReportContentReady(true)
    val context = LocalContext.current
    val longPressPlus = stringResource(R.string.feature_dialer_long_press_plus)
    val longPressVoicemail = stringResource(R.string.feature_dialer_long_press_voicemail)
    val longPressSpeedDial = stringResource(R.string.feature_dialer_long_press_speed_dial)
    var askSpeedDial by rememberSaveable { mutableStateOf<Int?>(null) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }

    LaunchedEffect(initialNumber) { viewModel.openWith(initialNumber) }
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
        if (context.isGranted(Manifest.permission.CALL_PHONE)) {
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

    BoxWithConstraints(modifier.fillMaxSize().navigationBarsPadding()) {
        val topInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
        val statusTop = topInsets.asPaddingValues().calculateTopPadding()
        // Everything but the keys has a fixed height; the keys shrink to fit short screens.
        val keySize = ((maxHeight - statusTop - FIXED_HEIGHT) / 4 - 10.dp).coerceIn(48.dp, KEY_SIZE)
        Column(
            Modifier.fillMaxSize().padding(bottom = TAB_BAR_ROOM).semantics {
                isTraversalGroup = true
                traversalIndex = 0f
            },
        ) {
            // Matching contacts fill the space above the number. The best match sits at the bottom,
            // right above the number you are typing, and the rest stack upward and scroll away.
            val listState = rememberLazyListState()
            MatchList(
                matches = state.matches,
                typed = state.number,
                listState = listState,
                onPick = { viewModel.setNumber(it.number) },
                onOpen = { onOpenContact(it.contact.id) },
                onCall = { call(it.number) },
                topInset = statusTop + PILL_ROOM,
                statusInset = statusTop,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )

            // The hint shows only when some matches are out of sight. canScroll alone isn't enough:
            // the room kept free under the pill makes even a short list technically scrollable.
            val listOverflows by remember(listState) {
                derivedStateOf {
                    val info = listState.layoutInfo
                    val shown = info.visibleItemsInfo
                    shown.size < info.totalItemsCount ||
                        shown.sumOf { it.size } + info.mainAxisItemSpacing * (shown.size - 1).coerceAtLeast(0) >
                        info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding
                }
            }
            NumberDisplay(
                field = viewModel.numberField,
                name = state.exactContact?.name,
                matchCount = state.matches.size,
                scrollable = listOverflows,
                onName = { state.exactContact?.contactId?.let(onOpenContact) },
            )

            Dialpad(
                keySize = keySize,
                longPressLabel = longPressLabel,
                onKey = onKey,
                onLongPress = onLongPress,
                modifier = Modifier.padding(horizontal = DIALPAD_SIDE_PADDING),
            )

            CallRow(
                accounts = state.accounts,
                number = state.number,
                isContact = state.exactContact != null,
                onAddContact = { onAddContact(viewModel.typed) },
                onCall = { account -> call(viewModel.typed, account) },
                onDelete = viewModel::delete,
                onClear = viewModel::clear,
            )
        }

        // Search and more hover over the matches, which scroll underneath.
        Row(
            Modifier
                .align(Alignment.TopEnd)
                // Read first by TalkBack, before the matches under it.
                .semantics {
                    isTraversalGroup = true
                    traversalIndex = -1f
                }
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(top = statusTop + 6.dp, end = 12.dp)
                // The whole pill grows into the search field, so no empty pill stays behind.
                .sharedContainerAcrossScreens(SharedKeys.SEARCH, CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), CircleShape),
        ) {
            ParloIconButton(
                ParloIcons.MagnifyingGlass,
                stringResource(R.string.feature_dialer_search),
                onClick = onOpenSearch,
            )
            KeypadMenu(
                hasNumber = state.number.isNotEmpty(),
                onPause = { viewModel.type(',') },
                onWait = { viewModel.type(';') },
                onPaste = {
                    context.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.text
                        ?.filter { it.isDialable() }
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { viewModel.setNumber(it.toString()) }
                },
                onSpeedDial = onOpenSpeedDial,
                onSettings = onOpenSettings,
            )
        }
    }

    val askedKey = rememberLastNonNull(askSpeedDial)
    ParloDialog(
        visible = askSpeedDial != null,
        onDismiss = { askSpeedDial = null },
        confirmLabel = stringResource(R.string.feature_dialer_assign),
        onConfirm = onOpenSpeedDial,
        text = askedKey?.let { stringResource(R.string.feature_dialer_speed_dial_ask, it) },
    )
}

/**
 * The typed number, large and formatted, with who it belongs to under it. Tapping it places a
 * cursor, and a long press selects: the keypad then types and deletes there.
 */
@Composable
private fun NumberDisplay(
    field: TextFieldState,
    name: String?,
    matchCount: Int,
    scrollable: Boolean,
    onName: () -> Unit,
) {
    // The count stays readable while the hint folds away.
    val shownCount = rememberLastNonNull(matchCount.takeIf { it > 0 }) ?: 0
    val matchesText = pluralStringResource(R.plurals.feature_dialer_matches, shownCount, shownCount)
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // On its own line above the number, so a long number never runs into it. Only shown
        // when some matches are out of sight.
        AnimatedVisibility(
            visible = scrollable && matchCount > 0,
            enter = expandVertically(ParloMotion.gentle()) + fadeIn(ParloMotion.standard()),
            exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
        ) {
            Text(
                matchesText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
        NumberField(field)
        AnimatedContent(
            targetState = name,
            transitionSpec = {
                (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.standard(), initialScale = 0.9f))
                    .togetherWith(
                        fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 0.9f),
                    )
            },
            contentAlignment = Alignment.Center,
            modifier = Modifier.animateContentSize(ParloMotion.gentle()).heightIn(min = 8.dp),
            label = "number name",
        ) { current ->
            if (current != null) {
                ParloButton(text = current, style = ButtonStyle.Text, onClick = onName)
            } else {
                Spacer(Modifier.height(8.dp).fillMaxWidth())
            }
        }
    }
}

/** The number itself: a text field the keypad types into, so the phone's keyboard never opens for it. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun NumberField(field: TextFieldState) {
    val context = LocalContext.current
    val country = remember { phoneCountry(context) }
    val format = remember(country) { NumberFormat(country) }
    val number = field.text.toString()
    val separators = remember(number, country) { separatorsIn(number, formatForDisplay(number, country)) }
    val length = number.length + separators.sumOf { it.second.length }
    // TalkBack reads this instead of the field's text, so it has to be the number once there is one.
    val description = formatForDisplay(number, country).ifEmpty { stringResource(R.string.feature_dialer_number) }
    // Long numbers step down in size; the size glides instead of jumping between steps.
    val fontSize by animateFloatAsState(
        targetValue = when {
            length > 20 -> 22f
            length > 14 -> 28f
            else -> 36f
        },
        animationSpec = ParloMotion.standard(),
        label = "number size",
    )
    // A new digit rises and fades in where it lands, instead of just appearing.
    // Decided while composing, so the new digit's very first frame is already hidden.
    // Not state: it is written after the composition is applied, so nothing recomposes for it.
    val last = remember { arrayOf(number) }
    val rising = remember(number) {
        val typed = insertedRange(last[0], number)
        // Where those digits are once the separators before them are drawn.
        if (typed.isEmpty()) typed else typed.first.shifted(separators)..typed.last.shifted(separators)
    }
    SideEffect { last[0] = number }
    val appear = remember(number) { Animatable(if (rising.isEmpty()) 1f else 0f) }
    LaunchedEffect(appear) { appear.animateTo(1f, ParloMotion.standard()) }
    val rise = with(LocalDensity.current) { fontSize.sp.toPx() } * DIGIT_RISE

    // The number stays centred, but glides to its new place instead of snapping there, so the
    // digits already shown slide aside smoothly while the new one rises.
    val text = remember { NumberLayout() }
    val width = remember { Animatable(Float.NaN) }
    var measured by remember { mutableFloatStateOf(Float.NaN) }
    LaunchedEffect(width) {
        snapshotFlow { measured }.filterNot(Float::isNaN).collectLatest { target ->
            // A number that is already there when the keypad opens starts in its place.
            if (width.value.isNaN()) width.snapTo(target) else width.animateTo(target, ParloMotion.standard())
        }
    }
    val scroll = rememberScrollState()
    val colors = MaterialTheme.colorScheme

    // Numbers read left to right in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // The field asks for a keyboard when tapped; the keypad is the keyboard here.
        InterceptPlatformTextInput(interceptor = { _, _ -> awaitCancellation() }) {
            BasicTextField(
                state = field,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = description }
                    // With no cursor to be seen, the keypad types at the end again.
                    .onFocusChanged { if (!it.isFocused) field.edit { placeCursorAtEnd() } }
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        measured = text.width.coerceAtMost(placeable.width.toFloat())
                        layout(placeable.width, placeable.height) {
                            val shown = width.value.takeUnless(Float::isNaN) ?: measured
                            placeable.place(((measured - shown) / 2f).roundToInt(), 0)
                        }
                    }
                    .drawWithContent {
                        val bounds = if (appear.value < 1f) text.bounds(rising, scroll.value) else null
                        if (bounds == null) {
                            drawContent()
                        } else {
                            drawRising(bounds, appear.value, rise * (1f - appear.value))
                        }
                    },
                inputTransformation = DialableOnly,
                outputTransformation = format,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = ParloThemeExtras.typography.numberLarge.copy(
                    fontSize = fontSize.sp,
                    color = colors.onBackground,
                    textAlign = TextAlign.Center,
                ),
                cursorBrush = SolidColor(colors.primary),
                onTextLayout = { result -> text.result = result },
                scrollState = scroll,
            )
        }
    }
}

/** This position in the typed number, moved past the [separators] drawn before it. */
private fun Int.shifted(separators: List<Pair<Int, String>>): Int =
    this + separators.sumOf { (at, text) -> if (at <= this) text.length else 0 }

/** Where the number's characters are, as last laid out. Not state: it is read while placing and drawing. */
private class NumberLayout {
    var result: () -> TextLayoutResult? = { null }

    val width: Float get() = result()?.takeIf { it.lineCount > 0 }?.run { getLineRight(0) - getLineLeft(0) } ?: 0f

    /** The box around the characters in [range], in a field scrolled by [scroll]. */
    fun bounds(range: IntRange, scroll: Int): Rect? {
        val layout = result()?.takeIf { !range.isEmpty() && range.last < it.layoutInput.text.length } ?: return null
        return Rect(
            left = layout.getBoundingBox(range.first).left - scroll,
            top = 0f,
            right = layout.getBoundingBox(range.last).right - scroll,
            bottom = layout.size.height.toFloat(),
        )
    }
}

/** Draws the field with the characters inside [bounds] faded to [alpha] and [drop] lower than the rest. */
private fun ContentDrawScope.drawRising(bounds: Rect, alpha: Float, drop: Float) {
    clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom, ClipOp.Difference) {
        this@drawRising.drawContent()
    }
    translate(top = drop) {
        clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom) {
            drawContext.canvas.saveLayer(bounds, Paint().apply { this.alpha = alpha.coerceIn(0f, 1f) })
            this@drawRising.drawContent()
            drawContext.canvas.restore()
        }
    }
}

/** One thing to do with the typed number, shown as a row of [NumberOptions]' menu. */
private class NumberAction(val label: String, val onClick: () -> Unit)

/**
 * The options for the typed number, in the call row opposite the backspace and shown like it: a
 * "…" that pops in with the first digit and out with the last. More actions go in
 * [numberActions]'s list.
 */
@Composable
private fun NumberOptions(number: String, isContact: Boolean, onAddContact: () -> Unit) {
    val context = LocalContext.current
    val country = remember { phoneCountry(context) }
    val actions = numberActions(number, country, isContact, onAddContact)
    // The last menu stays while the button folds away, so it doesn't empty out mid-animation.
    val shown = rememberLastNonNull(actions.takeIf { number.isNotEmpty() }) ?: emptyList()
    AnimatedVisibility(
        visible = number.isNotEmpty(),
        enter = scaleIn(ParloMotion.bouncy(), initialScale = 0.4f) + fadeIn(ParloMotion.standard()),
        exit = scaleOut(ParloMotion.standard(), targetScale = 0.4f) + fadeOut(ParloMotion.standard()),
    ) {
        MoreMenuButton(
            contentDescription = stringResource(R.string.feature_dialer_number_options),
            entries = shown.map { MenuEntry(it.label, onClick = it.onClick) },
            icon = ParloIcons.PlusCircle,
        )
    }
}

/** Digits needed before WhatsApp is worth asking about: shorter numbers aren't valid anywhere. */
private const val MIN_WHATSAPP_DIGITS = 7

/**
 * The actions for [number], in menu order; add a new one here. Add, message and WhatsApp are
 * left out for codes ("*#06#"); Add also when the number is already a contact or barely typed.
 */
@Composable
private fun numberActions(
    number: String,
    country: String,
    isContact: Boolean,
    onAddContact: () -> Unit,
): List<NumberAction> {
    val context = LocalContext.current
    val copied = stringResource(R.string.feature_dialer_number_copied)
    val addLabel = stringResource(R.string.feature_dialer_add_to_contacts)
    val messageLabel = stringResource(R.string.feature_dialer_message)
    val copyLabel = stringResource(R.string.feature_dialer_copy_number)
    val whatsAppLabel = stringResource(R.string.feature_dialer_whatsapp)
    val businessLabel = stringResource(R.string.feature_dialer_whatsapp_business)
    val currentNumber by rememberUpdatedState(number)
    val currentAdd by rememberUpdatedState(onAddContact)
    val isCode = number.any { it == '*' || it == '#' }
    val canAdd = !isCode && !isContact && number.count(Char::isDigit) >= MIN_ADD_DIGITS
    // Asked per number only once it is long enough, and not through WhatsApp's shared cache,
    // which the call rows use.
    val installed = rememberWhatsAppInstalled()
    val chattable = installed.isNotEmpty() && !isCode && number.count(Char::isDigit) >= MIN_WHATSAPP_DIGITS &&
        remember(number, country) { WhatsApp.chatNumber(number, country) != null }
    val whatsApp = if (chattable) installed else emptyList()
    return remember(canAdd, isCode, whatsApp, addLabel, messageLabel, copyLabel, whatsAppLabel, businessLabel, copied) {
        buildList {
            if (canAdd) add(NumberAction(addLabel) { currentAdd() })
            if (!isCode) add(NumberAction(messageLabel) { ExternalActions.message(context, currentNumber) })
            whatsApp.forEach { pkg ->
                val label = if (WhatsApp.isBusiness(pkg)) businessLabel else whatsAppLabel
                add(NumberAction(label) { WhatsApp.open(context, currentNumber, pkg) })
            }
            add(
                NumberAction(copyLabel) {
                    ExternalActions.copy(context, copyLabel, currentNumber)
                    // Android 13+ confirms a copy itself.
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
    }
}

/** Fewest digits before saving a typed number is offered. */
private const val MIN_ADD_DIGITS = 3

/**
 * The matching contacts as one card. Rows slide under soft fades at the top and bottom, and the
 * clip rounds like the card itself, so nothing is ever cut flat.
 */
@Composable
private fun MatchList(
    matches: List<KeypadMatch>,
    typed: String,
    listState: LazyListState,
    onPick: (KeypadMatch) -> Unit,
    onOpen: (KeypadMatch) -> Unit,
    onCall: (KeypadMatch) -> Unit,
    topInset: Dp,
    statusInset: Dp,
    modifier: Modifier = Modifier,
) {
    // A new number brings the best match back into view, unless the change came from picking a
    // match: then the list stays where the finger left it.
    var picked by remember { mutableStateOf(false) }
    LaunchedEffect(typed) {
        if (picked) {
            picked = false
        } else if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
            listState.animateScrollToItem(0)
        }
    }
    val fadeTop by animateFloatAsState(
        if (listState.canScrollForward) 1f else 0f,
        ParloMotion.standard(),
        label = "fade top",
    )
    val fadeBottom by animateFloatAsState(
        if (listState.canScrollBackward) 1f else 0f,
        ParloMotion.standard(),
        label = "fade bottom",
    )
    val density = LocalDensity.current
    // Clipped to the cards' own bounds, so the cut rounds like a card where rows slide under it.
    val clipShape = remember(density) {
        MatchesClip(with(density) { ParloSpacing.cardMargin.toPx() }, with(density) { CARD_RADIUS.toPx() })
    }
    LazyColumn(
        state = listState,
        // Reversed: item 0 (the best match) sits at the bottom, nearest the number.
        reverseLayout = true,
        contentPadding = PaddingValues(top = topInset, bottom = 12.dp),
        modifier = modifier
            .semantics { isTraversalGroup = true }
            .graphicsLayer {
                // Only offscreen while a fade is erasing, so a short list costs nothing extra.
                compositingStrategy =
                    if (fadeTop > 0f || fadeBottom > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                clip = true
                shape = clipShape
            }
            .drawWithContent {
                drawContent()
                val fade = FADE.toPx()
                // Under the status bar the rows are gone entirely, then ease in, so the clock
                // and icons stay readable.
                val clear = statusInset.toPx() * fadeTop
                val topFade = clear + fade
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 1f - fadeTop),
                        clear / topFade to Color.Black.copy(alpha = 1f - fadeTop),
                        1f to Color.Black,
                        endY = topFade,
                    ),
                    size = Size(size.width, topFade),
                    blendMode = BlendMode.DstIn,
                )
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black,
                        1f to Color.Black.copy(alpha = 1f - fadeBottom),
                        startY = size.height - fade,
                        endY = size.height,
                    ),
                    topLeft = Offset(0f, size.height - fade),
                    size = Size(size.width, fade),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        itemsIndexed(matches, key = { _, match -> "${match.contact.id}|${match.number}" }) { index, match ->
            MatchRow(
                match = match,
                typed = typed,
                onPick = {
                    picked = true
                    onPick(match)
                },
                onOpen = { onOpen(match) },
                onCall = { onCall(match) },
                modifier = Modifier
                    // Read best match first, though it sits at the bottom of the screen.
                    .semantics { traversalIndex = index.toFloat() }
                    .animateItem()
                    .fillMaxWidth()
                    .groupedItem(roundTop = index == matches.lastIndex, roundBottom = index == 0),
                showDivider = index > 0,
            )
        }
    }
}

/** The matches' clip: the cards' width, square on top (it runs under the status bar), rounded below. */
private class MatchesClip(private val margin: Float, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(
            RoundRect(
                Rect(margin, 0f, size.width - margin, size.height),
                bottomLeft = CornerRadius(radius),
                bottomRight = CornerRadius(radius),
            ),
        )
}

/** How tall the soft fade is where the list scrolls under its edges. */
private val FADE = 28.dp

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
            highlightRanges(
                match.contact.name,
                t9MatchedIndices(match.contact.name, typed).map { it..it },
                accent,
            )
        } else {
            AnnotatedString(match.contact.name)
        }
    }
    val numberText =
        remember(match, accent) { highlightRanges(match.number, digitRangesIn(match.number, match.digitRange), accent) }
    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(
                    onClick = onPick,
                    onLongClick = onOpen,
                    pressedScale = PressScale.Row,
                    role = null,
                    highlight = true,
                )
                .padding(start = MATCH_ROW_START, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MATCH_ROW_GAP),
        ) {
            Avatar(name = match.contact.name, photoUri = match.contact.photoUri, size = MATCH_AVATAR_SIZE)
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
                ParloIcons.PhoneFill,
                stringResource(R.string.feature_dialer_call),
                onClick = onCall,
                tint = ParloGreen,
            )
        }
        if (showDivider) RowDivider(start = MATCH_TEXT_START)
    }
}

/** Space the keypad needs besides its keys: number display, call row and padding. */
private val FIXED_HEIGHT = 100.dp + 96.dp + 120.dp

/** The floating search pill: its height and the gap above it, kept clear above the first row. */
private val PILL_ROOM = 6.dp + 48.dp + 8.dp

/** Room for the floating tab bar below the call button. */
private val TAB_BAR_ROOM = 76.dp

private val MATCH_ROW_START = 16.dp
private val MATCH_AVATAR_SIZE = 40.dp
private val MATCH_ROW_GAP = 14.dp

/** Where a match's text starts: the divider under a row begins here. */
private val MATCH_TEXT_START = MATCH_ROW_START + MATCH_AVATAR_SIZE + MATCH_ROW_GAP

/** The Dialpad's side padding; the call row lines up with its columns. */
private val DIALPAD_SIDE_PADDING = 24.dp

@Composable
private fun CallRow(
    accounts: List<PhoneAccount>?,
    number: String,
    isContact: Boolean,
    onAddContact: () -> Unit,
    onCall: (PhoneAccount?) -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
) {
    // With one call button the row shares the Dialpad's three equal columns, so the options and
    // backspace buttons sit under * and #. Two SIM pills need the room, so they take the middle.
    val perSim = accounts != null && accounts.size > 1
    // The SIMs are read off the main thread, so the row stays invisible until they are known, then fades in
    // already in its final layout instead of showing one button and jumping to two.
    val known by animateFloatAsState(if (accounts != null) 1f else 0f, ParloMotion.standard(), label = "callRowKnown")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = known }
            .padding(horizontal = if (perSim) ParloSpacing.textStart else DIALPAD_SIDE_PADDING, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (perSim) 12.dp else 0.dp),
    ) {
        Box(if (perSim) Modifier.size(56.dp) else Modifier.weight(1f), contentAlignment = Alignment.Center) {
            NumberOptions(number = number, isContact = isContact, onAddContact = onAddContact)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            if (perSim) {
                accounts?.forEach { account ->
                    PlaceCallButton(
                        onClick = { onCall(account) },
                        label = account.label,
                        modifier = Modifier.height(64.dp).weight(1f),
                    )
                }
            } else {
                PlaceCallButton(onClick = { onCall(null) }, modifier = Modifier.size(72.dp))
            }
        }
        Box(if (perSim) Modifier.size(56.dp) else Modifier.weight(1f), contentAlignment = Alignment.Center) {
            BackspaceKey(visible = number.isNotEmpty(), onDelete = onDelete, onClear = onClear)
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
                    pressedScale = PressScale.Icon,
                    onLongClickLabel = clearLabel,
                )
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(ParloIcons.Backspace, contentDescription = null)
        }
    }
}

/** The green call button: a circle, or a pill with the SIM's name when there is one per SIM. */
@Composable
private fun PlaceCallButton(onClick: () -> Unit, modifier: Modifier, label: String? = null) {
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
                pressedScale = PressScale.Tile,
            )
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(ParloIcons.PhoneFill, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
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
    onSpeedDial: () -> Unit,
    onSettings: () -> Unit,
) {
    MoreMenuButton(
        contentDescription = stringResource(R.string.feature_dialer_more),
        entries = buildList {
            if (hasNumber) {
                add(MenuEntry(stringResource(R.string.feature_dialer_pause), onClick = onPause))
                add(MenuEntry(stringResource(R.string.feature_dialer_wait), onClick = onWait))
            }
            add(MenuEntry(stringResource(R.string.feature_dialer_paste), onClick = onPaste))
            add(MenuEntry(stringResource(R.string.feature_dialer_speed_dial), onClick = onSpeedDial))
            add(MenuEntry(stringResource(R.string.feature_dialer_settings), onClick = onSettings))
        },
    )
}

/** How far below the line a new digit starts, as a fraction of the text size. */
private const val DIGIT_RISE = 0.25f
