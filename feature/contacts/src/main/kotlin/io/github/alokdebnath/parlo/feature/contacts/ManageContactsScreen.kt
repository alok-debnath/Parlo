package io.github.alokdebnath.parlo.feature.contacts

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import io.github.alokdebnath.parlo.core.model.ContactAccount
import kotlinx.coroutines.launch

/** The contacts tools that aren't for every day: moving contacts in and out, tidying, the trash. */
@Composable
fun ManageContactsScreen(navigator: ContactsNavigator, viewModel: ManageContactsViewModel = hiltViewModel()) {
    val duplicateSets by viewModel.duplicateSets.collectAsStateWithLifecycle()
    val trashed by viewModel.trashed.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val messenger = rememberMessenger()
    val scope = rememberCoroutineScope()
    var pendingImport by remember { mutableStateOf<android.net.Uri?>(null) }
    var accounts by remember { mutableStateOf<List<ContactAccount>>(emptyList()) }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                accounts = viewModel.writableAccounts()
                if (accounts.size <= 1) {
                    val count = viewModel.import(uri, null)
                    messenger.show(resources.getQuantityString(R.plurals.feature_contacts_imported, count, count))
                } else {
                    pendingImport = uri
                }
            }
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-vcard")) { uri ->
        if (uri != null) {
            scope.launch {
                val count = viewModel.exportAll(uri)
                messenger.show(resources.getQuantityString(R.plurals.feature_contacts_exported, count, count))
            }
        }
    }

    LargeHeaderList(
        title = stringResource(R.string.feature_contacts_manage),
        navigationIcon = { ParloBackButton(navigator::back) },
    ) {
        cardGroup(
            "transfer",
            rows = listOf(
                {
                    ParloRow(
                        title = stringResource(R.string.feature_contacts_import),
                        onClick = { importer.launch(arrayOf("text/x-vcard", "text/vcard", "text/directory", "*/*")) },
                    )
                },
                {
                    ParloRow(
                        title = stringResource(R.string.feature_contacts_export),
                        onClick = { exporter.launch("contacts.vcf") },
                    )
                },
            ),
        )
        cardGroup(
            "tidy",
            rows = listOf(
                {
                    ParloRow(
                        title = stringResource(R.string.feature_contacts_duplicates),
                        subtitle = duplicateSets?.takeIf { it > 0 }?.let {
                            pluralStringResource(R.plurals.feature_contacts_duplicate_sets, it, it)
                        },
                        onClick = navigator::openDuplicates,
                    )
                },
                {
                    ParloRow(
                        title = stringResource(R.string.feature_contacts_trash),
                        subtitle = trashed?.takeIf { it > 0 }?.let {
                            pluralStringResource(R.plurals.feature_contacts_count, it, it)
                        },
                        onClick = navigator::openTrash,
                    )
                },
            ),
        )
    }

    pendingImport?.let { uri ->
        AccountPickerSheet(
            accounts = accounts,
            onPick = { account ->
                pendingImport = null
                scope.launch {
                    val count = viewModel.import(uri, account.takeUnless { it.isDevice })
                    messenger.show(resources.getQuantityString(R.plurals.feature_contacts_imported, count, count))
                }
            },
            onDismiss = { pendingImport = null },
        )
    }
}
