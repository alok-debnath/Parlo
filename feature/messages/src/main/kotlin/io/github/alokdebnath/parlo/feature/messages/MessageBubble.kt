package io.github.alokdebnath.parlo.feature.messages

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.designsystem.format.rememberTimeOfDay
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import io.github.alokdebnath.parlo.core.messaging.insight.Due
import io.github.alokdebnath.parlo.core.messaging.insight.Sender
import io.github.alokdebnath.parlo.core.messaging.insight.Transaction
import io.github.alokdebnath.parlo.core.messaging.insight.TransactionDirection
import io.github.alokdebnath.parlo.core.messaging.insight.findOneTimeCode
import io.github.alokdebnath.parlo.core.messaging.insight.parseDue
import io.github.alokdebnath.parlo.core.messaging.insight.parseSender
import io.github.alokdebnath.parlo.core.messaging.insight.parseTransaction
import io.github.alokdebnath.parlo.core.model.DeliveryState
import io.github.alokdebnath.parlo.core.model.Message
import io.github.alokdebnath.parlo.core.model.MessageAttachment
import io.github.alokdebnath.parlo.core.telecom.ExternalActions

@Composable
internal fun MessageBubble(
    row: ChatRow.Bubble,
    senderName: String?,
    selecting: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
    onRetry: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    starred: Boolean = false,
    onRemind: (Due) -> Unit = {},
    /** This is the conversation's newest message of mine: it says whether it was delivered. */
    newestMine: Boolean = false,
    /** It arrived (or was sent) while the chat was open: it pops in rather than just being there. */
    entering: Boolean = false,
    /** The message flying in from the text field; this bubble waits hidden if it is the one. */
    flight: MessageFlight? = null,
    /** The colours of my bubbles in this conversation; null takes the app's accent. */
    mineColors: BubbleColors? = null,
    /** A long press holds the bubble, giving all of its row's bounds in the window, not only what is in view; null while selecting or in a copy. */
    onHold: ((Rect) -> Unit)? = null,
    /** This bubble is lifted into the message menu, where a copy of it is drawn: it waits invisible here. */
    hidden: Boolean = false,
    /** How far this bubble is lifted off the chat, 0 to 1; read as it draws. A copy in the menu is inert. */
    lift: (() -> Float)? = null,
) {
    val message = row.message
    val mine = !message.isIncoming
    val colors = MaterialTheme.colorScheme
    val highlight by animateColorAsState(
        if (selected) colors.colorOf(Backdrop.Highlight) else Color.Transparent,
        ParloMotion.standard(),
        label = "selected",
    )
    // Tapping a bubble shows its time and status, as in iMessage; tapping again hides them.
    var revealed by rememberSaveable(message.key.kind, message.key.id) { mutableStateOf(false) }
    val selectLabel = stringResource(R.string.feature_messages_select)
    val showTimeLabel = stringResource(R.string.feature_messages_show_time)
    val tapLabel = when {
        selecting -> selectLabel
        message.failed && mine -> stringResource(R.string.feature_messages_retry)
        message.awaitingDownload -> stringResource(R.string.feature_messages_download)
        else -> showTimeLabel
    }
    val inert = lift != null
    val holdLabel = stringResource(R.string.feature_messages_message_actions)
    var placed by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val tap: () -> Unit = when {
        selecting -> onToggle
        message.failed && mine -> onRetry
        message.awaitingDownload -> onDownload
        else -> ({ revealed = !revealed })
    }
    // Hidden while the copy of it flies in from the text field; shown the moment it lands.
    val inFlight = mine && flight?.claims(message.key, message.body, message.dateMillis) == true
    val entrance = remember { Animatable(if (entering && !inFlight) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (entrance.value <
            1f
        ) {
            entrance.animateTo(1f, spring(dampingRatio = ENTER_DAMPING, stiffness = ENTER_STIFFNESS))
        }
    }
    val shift = with(LocalDensity.current) { ENTER_SHIFT.toPx() } * if (mine) 1f else -1f
    val time = rememberTimeOfDay(message.dateMillis)
    val context = LocalContext.current
    Column(
        modifier
            .fillMaxWidth()
            .onPlaced { placed = it }
            .graphicsLayer { alpha = if (hidden) 0f else 1f }
            // Not clipped: the lifted copy's shadow falls outside the row.
            .background(highlight, RoundedCornerShape(12.dp))
            .padding(top = if (row.firstInGroup) 6.dp else 1.dp, bottom = if (row.lastInGroup) 2.dp else 1.dp),
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
    ) {
        if (senderName != null) {
            Text(
                senderName,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 14.dp + BubbleShape.TAIL, bottom = 2.dp),
            )
        }
        val (fill, onFill) = if (mine) {
            (mineColors?.bubble ?: colors.primary) to (mineColors?.onBubble ?: colors.onPrimary)
        } else {
            colors.colorOf(Backdrop.Card) to
                colors.onSurface
        }
        val shape = remember(mine, row.lastInGroup, row.firstInGroup) {
            BubbleShape(mine = mine, tail = row.lastInGroup, first = row.firstInGroup)
        }
        // The tail lives in a strip on the sender's side, so the text keeps clear of it.
        val startPad = if (mine) 0.dp else BubbleShape.TAIL
        val endPad = if (mine) BubbleShape.TAIL else 0.dp
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .graphicsLayer {
                    val p = entrance.value
                    alpha = if (inFlight) 0f else p.coerceIn(0f, 1f)
                    val lifted = lift?.invoke() ?: 0f
                    val scale = (ENTER_SCALE + (1f - ENTER_SCALE) * p) * (1f + LIFT_SCALE * lifted)
                    scaleX = scale
                    scaleY = scale
                    translationX = (1f - p) * shift
                    transformOrigin = if (lifted > 0f) {
                        TransformOrigin.Center
                    } else {
                        TransformOrigin(if (mine) 1f else 0f, 1f)
                    }
                    // Lifted off the chat: a shadow that grows with it.
                    shadowElevation = LIFT_SHADOW.toPx() * lifted
                    this.shape = shape
                    clip = false
                }
                .then(
                    if (inFlight) {
                        Modifier.onGloballyPositioned { flight?.land(message.key, it.boundsInWindow()) }
                    } else {
                        Modifier
                    },
                )
                // Read as one by TalkBack, with its time; the code chip and reactions below stay separate.
                .semantics(mergeDescendants = true) { stateDescription = time }
                .clip(shape)
                .background(fill)
                .pressable(
                    onClick = if (inert) null else tap,
                    onLongClick = when {
                        inert -> null

                        selecting -> onToggle

                        else -> onHold?.let { hold ->
                            {
                                placed?.takeIf {
                                    it.isAttached
                                }?.let { hold(Rect(it.positionInWindow(), it.size.toSize())) }
                            }
                        }
                    },
                    role = null,
                    pressedScale = 0.97f,
                    onClickLabel = tapLabel,
                    onLongClickLabel = if (selecting) selectLabel else holdLabel,
                )
                .padding(start = startPad, end = endPad),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            message.attachments.forEach { Attachment(it, onFill, mine) }
            if (message.awaitingDownload) {
                Text(
                    stringResource(R.string.feature_messages_tap_to_download),
                    style = MaterialTheme.typography.bodyLarge,
                    color = onFill,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
            message.subject?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.titleSmall,
                    color = onFill,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 9.dp),
                )
            }
            // A payment message leads with what it says: how much, which way, which account.
            // Only from a business sender: anyone can type "Rs 5,000 credited" in a text.
            val transaction = remember(message.body) {
                if (mine || parseSender(message.address) is Sender.Phone) null else parseTransaction(message.body)
            }
            transaction?.let { TransactionCard(it, onFill) }
            if (message.body.isNotEmpty()) {
                val linkColor = if (mine) onFill else colors.primary
                val reference = remember(message.dateMillis) { message.dateMillis.toLocalDate() }
                val text = remember(message.body, linkColor, reference, context) {
                    linkify(message.body, linkColor, reference) { openLink(context, it, message.body) }
                }
                Text(
                    text,
                    style = chatTextStyle(MaterialTheme.typography.bodyLarge),
                    color = onFill,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
        }
        Reactions(row.reactions)
        val code = remember(message.body) { if (mine) null else findOneTimeCode(message.body) }
        code?.let { CopyCodeChip(it) }
        // A bill or a pack about to run out: one tap sets a reminder for the day before.
        val due = remember(message.body, message.dateMillis) {
            if (mine || parseSender(message.address) is Sender.Phone) {
                null
            } else {
                parseDue(message.body, message.dateMillis.toLocalDate())
                    ?.takeIf { reminderTime(it.dueDate, java.time.LocalDateTime.now()) != null }
            }
        }
        due?.let { RemindChip(it, onClick = { onRemind(it) }) }
        MessageStatus(
            message,
            show = revealed || message.failed || message.isSending || starred ||
                (newestMine && message.delivery == DeliveryState.Delivered),
            starred = starred,
        )
    }
}

/** iPhone reactions on this message, as a small row of emoji under it. */
@Composable
private fun Reactions(reactions: List<String>) {
    val shown = reactions.groupingBy { it }.eachCount()
    val label = stringResource(R.string.feature_messages_reactions, reactions.joinToString(" "))
    AnimatedVisibility(
        visible = shown.isNotEmpty(),
        enter = scaleIn(ParloMotion.bouncy()) + fadeIn(ParloMotion.standard()),
        exit = scaleOut(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
    ) {
        Row(
            Modifier
                .padding(horizontal = 10.dp)
                .offset(y = (-6).dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Page))
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .semantics { contentDescription = label },
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            shown.forEach { (emoji, count) ->
                Text(if (count > 1) "$emoji$count" else emoji, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** Offers a reminder for what a message says is due, naming the date. */
@Composable
private fun RemindChip(due: Due, onClick: () -> Unit) {
    val date = remember(due.dueDate) {
        due.dueDate.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM))
    }
    Row(
        Modifier
            .padding(top = 4.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Page))
            .pressable(onClick = onClick, pressedScale = PressScale.Button)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            ParloIcons.ClockCircle,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(R.string.feature_messages_remind_me, date),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** One tap copies a message's one-time code; Android 13+ confirms the copy itself. */
@Composable
private fun CopyCodeChip(code: String) {
    val context = LocalContext.current
    val messenger = rememberMessenger()
    val copied = stringResource(R.string.feature_messages_code_copied)
    Row(
        Modifier
            .padding(top = 4.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Page))
            .pressable(onClick = {
                ExternalActions.copy(context, "code", code, sensitive = true)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) messenger.show(copied)
            }, pressedScale = PressScale.Button)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            ParloIcons.Copy,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(R.string.feature_messages_copy_code, code),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** The amount, its direction, the account and the balance a bank or wallet message reports. */
@Composable
private fun TransactionCard(transaction: Transaction, onFill: Color) {
    val amount = remember(transaction) { formatMoney(transaction.amount, transaction.currency) }
    val credit = transaction.direction == TransactionDirection.Credit
    Column(
        Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            stringResource(
                if (credit) R.string.feature_messages_money_in else R.string.feature_messages_money_out,
                amount,
            ),
            style = MaterialTheme.typography.titleLarge,
            color = onFill,
        )
        val details = listOfNotNull(
            transaction.accountTail?.let { stringResource(R.string.feature_messages_account_tail, it) },
            transaction.counterparty?.let {
                stringResource(
                    if (credit) R.string.feature_messages_from_party else R.string.feature_messages_to_party,
                    it,
                )
            },
            transaction.availableBalance?.let {
                stringResource(R.string.feature_messages_balance, formatMoney(it, transaction.currency))
            },
        )
        if (details.isNotEmpty()) {
            Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = onFill)
        }
    }
}

/** [amount] in [currency] as the user's locale writes money; a plain number when the currency is unknown. */
internal fun formatMoney(amount: java.math.BigDecimal, currency: String?): String {
    val format = currency?.let { code ->
        runCatching {
            java.text.NumberFormat.getCurrencyInstance().apply {
                this.currency =
                    java.util.Currency.getInstance(code)
            }
        }.getOrNull()
    } ?: java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 }
    return format.format(amount)
}

@Composable
private fun MessageStatus(message: Message, show: Boolean, starred: Boolean) {
    val time = rememberTimeOfDay(message.dateMillis)
    val text = when {
        message.failed && !message.isIncoming -> stringResource(R.string.feature_messages_status_failed)

        message.isSending -> stringResource(R.string.feature_messages_status_sending)

        !message.isIncoming && message.delivery == DeliveryState.Delivered ->
            stringResource(R.string.feature_messages_status_delivered, time)

        else -> time
    }
    AnimatedVisibility(
        visible = show,
        enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
        exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(
                visible = starred,
                enter = scaleIn(ParloMotion.bouncy()) + fadeIn(ParloMotion.standard()),
                exit = scaleOut(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
            ) {
                Icon(
                    ParloIcons.StarFill,
                    contentDescription = stringResource(R.string.feature_messages_starred),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 14.dp).size(12.dp),
                )
            }
            Text(
                text,
                style = MaterialTheme.typography.labelSmall,
                color = if (message.failed && !message.isIncoming) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun Attachment(attachment: MessageAttachment, onFill: Color, mine: Boolean) {
    val context = LocalContext.current
    val open = { openAttachment(context, attachment) }
    // A voice message plays in place; a contact card shows the person, with Add to contacts.
    if (attachment.mimeType.startsWith("audio/")) {
        AudioMessage(attachment.uri.toUri(), attachment.mimeType, mine)
        return
    }
    if (attachment.mimeType.contains("vcard")) {
        ContactCardPart(attachment.uri.toUri())
        return
    }
    if (attachment.mimeType.startsWith("image/")) {
        val label = stringResource(R.string.feature_messages_photo)
        AsyncImage(
            model = attachment.uri,
            contentDescription = label,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .sizeIn(maxWidth = 300.dp, maxHeight = 320.dp)
                .heightIn(min = 120.dp)
                .fillMaxWidth()
                .pressable(onClick = open, role = null, pressedScale = 1f),
        )
    } else {
        Row(
            Modifier
                .pressable(onClick = open, role = null, pressedScale = 1f)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                when {
                    attachment.mimeType.startsWith("video/") -> ParloIcons.PlayFill
                    else -> ParloIcons.TrayArrowDown
                },
                contentDescription = null,
                tint = onFill,
                modifier = Modifier.size(22.dp),
            )
            Text(
                attachment.name ?: attachmentLabel(attachment.mimeType),
                style = MaterialTheme.typography.bodyLarge,
                color = onFill,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { contentDescription = attachment.name ?: attachment.mimeType },
            )
        }
    }
}

@Composable
private fun attachmentLabel(mimeType: String): String = stringResource(
    when {
        mimeType.startsWith("video/") -> R.string.feature_messages_video
        mimeType.startsWith("audio/") -> R.string.feature_messages_audio
        mimeType.contains("vcard") -> R.string.feature_messages_contact_card
        else -> R.string.feature_messages_attachment
    },
)

/** Opens an attachment in the app the user picks for its kind. */
private fun openAttachment(context: Context, attachment: MessageAttachment) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(attachment.uri.toUri(), attachment.mimeType)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Nothing can open this kind of file.
    } catch (_: SecurityException) {
        // The file can't be shared with other apps.
    }
}

/** [base] at the size the user pinched the chat's text to. */
@Composable
private fun chatTextStyle(base: TextStyle): TextStyle {
    val scale = LocalChatTextScale.current.value
    return if (scale == 1f) base else base.copy(fontSize = base.fontSize * scale, lineHeight = base.lineHeight * scale)
}

/**
 * Web links, email addresses, phone numbers and dates in [text], made tappable: each opens through
 * [onOpen]. [reference] is the day it was written, for dates that don't say the year.
 */
internal fun linkify(
    text: String,
    linkColor: Color,
    reference: java.time.LocalDate,
    onOpen: (LinkTarget) -> Unit,
): AnnotatedString = buildAnnotatedString {
    append(text)
    val style = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
    for (link in findLinks(text, reference)) {
        val listener = LinkInteractionListener { onOpen(link.target) }
        addLink(LinkAnnotation.Clickable(link.target.toString(), style, listener), link.start, link.end)
    }
}

/** How much larger a lifted bubble is drawn. */
internal const val LIFT_SCALE = 0.04f
private val LIFT_SHADOW = 24.dp
private const val ENTER_SCALE = 0.86f
private const val ENTER_DAMPING = 0.72f
private const val ENTER_STIFFNESS = 420f
private val ENTER_SHIFT = 36.dp
