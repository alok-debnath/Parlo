package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloSheet
import io.github.alokdebnath.parlo.core.designsystem.format.rememberDateAndTime
import io.github.alokdebnath.parlo.core.messaging.MessagingSim
import io.github.alokdebnath.parlo.core.model.DeliveryState
import io.github.alokdebnath.parlo.core.model.Message
import io.github.alokdebnath.parlo.core.model.MessageKind

/** A message's details: who, when it was sent and received, its SIM, kind and delivery. */
@Composable
internal fun MessageDetailsSheet(message: Message, sims: List<MessagingSim>, onDismiss: () -> Unit) {
    ParloSheet(onDismiss = onDismiss) {
        Text(
            stringResource(R.string.feature_messages_details),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
        ParloRow(
            title = stringResource(if (message.isIncoming) FROM else TO),
            value = message.address.split(',').joinToString(", ") { displayAddress(it.trim()) },
        )
        ParloRow(
            title = stringResource(if (message.isIncoming) RECEIVED else SENT),
            value = rememberDateAndTime(message.dateMillis),
        )
        message.sentAtMillis?.takeIf { message.isIncoming }?.let {
            ParloRow(title = stringResource(R.string.feature_messages_details_sent), value = rememberDateAndTime(it))
        }
        ParloRow(
            title = stringResource(R.string.feature_messages_details_kind),
            value = stringResource(if (message.key.kind == MessageKind.Sms) SMS else MMS),
        )
        sims.firstOrNull { it.subscriptionId == message.subscriptionId }?.takeIf { sims.size > 1 }?.let { sim ->
            ParloRow(
                title = stringResource(R.string.feature_messages_details_sim),
                value = stringResource(R.string.feature_messages_details_sim_value, sim.slot + 1, sim.label),
            )
        }
        if (!message.isIncoming && message.delivery != DeliveryState.None) {
            ParloRow(
                title = stringResource(R.string.feature_messages_details_delivery),
                value = stringResource(
                    when (message.delivery) {
                        DeliveryState.Delivered -> R.string.feature_messages_details_delivered
                        DeliveryState.Failed -> R.string.feature_messages_details_not_delivered
                        else -> R.string.feature_messages_details_pending
                    },
                ),
            )
        }
    }
}

private val FROM = R.string.feature_messages_details_from
private val TO = R.string.feature_messages_details_to
private val RECEIVED = R.string.feature_messages_details_received
private val SENT = R.string.feature_messages_details_sent
private val SMS = R.string.feature_messages_details_sms
private val MMS = R.string.feature_messages_details_mms
