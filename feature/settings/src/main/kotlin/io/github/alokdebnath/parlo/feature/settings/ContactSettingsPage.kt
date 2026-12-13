package io.github.alokdebnath.parlo.feature.settings

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.RadioRow
import io.github.alokdebnath.parlo.core.designsystem.component.SwitchRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.model.ContactAccount

@Composable
internal fun ContactSettingsPage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    Page(R.string.feature_settings_contacts, navigator, loaded = state.loaded) {
        if (state.sources.size > 1) {
            cardGroup(
                "sources",
                header = resources.getString(R.string.feature_settings_contacts_to_display),
                rows = state.sources.map { source ->
                    {
                        val key = source.account.key
                        SwitchRow(
                            title = if (source.account.isDevice) {
                                stringResource(R.string.feature_settings_storage_phone)
                            } else {
                                source.account.label
                            },
                            subtitle = pluralStringResource(
                                R.plurals.feature_settings_contact_count,
                                source.contactCount,
                                source.contactCount,
                            ),
                            checked = key !in state.contacts.hiddenAccounts,
                            onCheckedChange = { show ->
                                viewModel.updateContacts {
                                    it.copy(
                                        hiddenAccounts = if (show) {
                                            it.hiddenAccounts - key
                                        } else {
                                            it.hiddenAccounts +
                                                key
                                        },
                                    )
                                }
                            },
                        )
                    }
                },
            )
        }
        cardGroup(
            "sort",
            header = resources.getString(R.string.feature_settings_sort_by),
            rows = listOf(false, true).map { byFamily ->
                {
                    RadioRow(
                        title = stringResource(
                            pick(byFamily, R.string.feature_settings_last_name, R.string.feature_settings_first_name),
                        ),
                        selected = state.contacts.sortByFamilyName == byFamily,
                        onSelect = { viewModel.updateContacts { it.copy(sortByFamilyName = byFamily) } },
                    )
                }
            },
        )
        cardGroup(
            "format",
            header = resources.getString(R.string.feature_settings_name_format),
            rows = listOf(false, true).map { familyFirst ->
                {
                    RadioRow(
                        title = stringResource(
                            pick(
                                familyFirst,
                                R.string.feature_settings_last_name_first,
                                R.string.feature_settings_first_name_first,
                            ),
                        ),
                        selected = state.contacts.familyNameFirst == familyFirst,
                        onSelect = { viewModel.updateContacts { it.copy(familyNameFirst = familyFirst) } },
                    )
                }
            },
        )
        // The accounts come from a slower query: the choice shows once it answers, never with a wrong one selected.
        if (state.accountsKnown) {
            val target = ContactAccount.saveTarget(state.contacts.defaultAccount, state.accounts)
            cardGroup(
                "storage",
                header = resources.getString(R.string.feature_settings_default_storage),
                rows = listOf<@Composable () -> Unit>({
                    RadioRow(
                        title = stringResource(R.string.feature_settings_storage_ask),
                        selected = state.contacts.askForAccount,
                        onSelect = { viewModel.updateContacts { it.copy(askForAccount = true) } },
                    )
                }) + state.accounts.map { account ->
                    {
                        RadioRow(
                            title = if (account.isDevice) {
                                stringResource(
                                    R.string.feature_settings_storage_phone,
                                )
                            } else {
                                account.label
                            },
                            subtitle = account.type,
                            // Never chosen yet means the phone, where a first contact would go.
                            selected = !state.contacts.askForAccount &&
                                target.key == account.key,
                            onSelect = {
                                viewModel.updateContacts { it.copy(askForAccount = false, defaultAccount = account) }
                            },
                        )
                    }
                },
            )
        }
    }
}
