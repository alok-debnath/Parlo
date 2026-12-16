package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.designsystem.component.EmptyState
import io.github.alokdebnath.parlo.core.designsystem.component.HideTabBar
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.ParloTextField
import io.github.alokdebnath.parlo.core.designsystem.component.RowDivider
import io.github.alokdebnath.parlo.core.designsystem.component.groupedItem
import io.github.alokdebnath.parlo.core.designsystem.component.singleCard
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import io.github.alokdebnath.parlo.core.messaging.BlockRule
import io.github.alokdebnath.parlo.core.messaging.BlockRules
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object BlockRulesKey : NavKey

@HiltViewModel
class BlockRulesViewModel @Inject constructor(private val rules: BlockRules) : ViewModel() {
    val rulesState: StateFlow<List<BlockRule>?> =
        rules.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(kind: BlockRule.Kind, pattern: String) {
        viewModelScope.launch { rules.add(kind, pattern) }
    }

    fun remove(rule: BlockRule) {
        viewModelScope.launch { rules.remove(rule.id) }
    }
}

/** Words, patterns and senders whose messages arrive quietly, filed under Blocked. */
@Composable
fun BlockRulesScreen(onBack: () -> Unit, viewModel: BlockRulesViewModel = hiltViewModel()) {
    HideTabBar()
    val rules by viewModel.rulesState.collectAsStateWithLifecycle()
    val field = rememberTextFieldState()
    var kind by rememberSaveable { mutableStateOf(BlockRule.Kind.Keyword) }
    val removeLabel = stringResource(R.string.feature_messages_remove)
    LargeHeaderList(
        title = stringResource(R.string.feature_messages_block_rules),
        navigationIcon = { ParloBackButton(onBack) },
    ) {
        item(key = "about", contentType = "note") {
            Text(
                stringResource(R.string.feature_messages_block_rules_about),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp).animateItem(),
            )
        }
        singleCard(key = "add") {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BlockRule.Kind.entries.forEach { option ->
                        KindChip(option.label(), selected = option == kind, onClick = { kind = option })
                    }
                }
                ParloTextField(
                    state = field,
                    hint = stringResource(kind.hint()),
                    clearDescription = stringResource(R.string.feature_messages_clear),
                )
                ParloButton(
                    text = stringResource(R.string.feature_messages_block_rule_add),
                    enabled = BlockRule.isValid(kind, field.text.toString()),
                    onClick = {
                        viewModel.add(kind, field.text.toString())
                        field.clearText()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        val list = rules.orEmpty()
        if (rules != null && list.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                EmptyState(
                    icon = ParloIcons.Prohibit,
                    title = stringResource(R.string.feature_messages_block_rules_empty),
                    message = null,
                    modifier = Modifier.padding(top = 24.dp).animateItem(),
                )
            }
        }
        list.forEachIndexed { index, rule ->
            item(key = rule.id, contentType = "rule") {
                val last = index == list.lastIndex
                Column(Modifier.groupedItem(roundTop = index == 0, roundBottom = last).animateItem()) {
                    ParloRow(
                        title = rule.pattern,
                        subtitle = stringResource(rule.kind.label()),
                        trailing = {
                            ParloIconButton(
                                ParloIcons.X,
                                contentDescription = "$removeLabel ${rule.pattern}",
                                onClick = { viewModel.remove(rule) },
                            )
                        },
                    )
                    if (!last) RowDivider()
                }
            }
        }
    }
}

@Composable
private fun KindChip(label: Int, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) colors.primary else colors.raisedOn(Backdrop.Card))
            .pressable(onClick = onClick, pressedScale = PressScale.Button, role = Role.RadioButton)
            .semantics { this.selected = selected }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) colors.onPrimary else colors.onSurface,
        )
    }
}

private fun BlockRule.Kind.label(): Int = when (this) {
    BlockRule.Kind.Keyword -> R.string.feature_messages_block_kind_word
    BlockRule.Kind.Pattern -> R.string.feature_messages_block_kind_pattern
    BlockRule.Kind.Sender -> R.string.feature_messages_block_kind_sender
}

private fun BlockRule.Kind.hint(): Int = when (this) {
    BlockRule.Kind.Keyword -> R.string.feature_messages_block_hint_word
    BlockRule.Kind.Pattern -> R.string.feature_messages_block_hint_pattern
    BlockRule.Kind.Sender -> R.string.feature_messages_block_hint_sender
}
