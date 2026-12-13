package io.github.alokdebnath.parlo.feature.settings

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.archive.CallHistoryCsv
import io.github.alokdebnath.parlo.core.data.caller.CallerInfoRepository
import io.github.alokdebnath.parlo.core.data.calllog.CallLogRepository
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.typed.TypedDigitsRepository
import io.github.alokdebnath.parlo.core.designsystem.component.ParloDialog
import io.github.alokdebnath.parlo.core.designsystem.component.ParloRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.rememberDeviceAuth
import io.github.alokdebnath.parlo.core.designsystem.component.rememberMessenger
import io.github.alokdebnath.parlo.core.designsystem.component.show
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Settings › Call history: the call log's rarely used tools (export, delete everything), kept
 * here instead of in Recents' menu, as One UI tucks them away. Deleting calls one by one or by
 * selection stays in Recents.
 */
@Composable
internal fun CallHistoryPage(navigator: SettingsNavigator, viewModel: CallHistoryViewModel = hiltViewModel()) {
    val messenger = rememberMessenger()
    val scope = rememberCoroutineScope()
    val exported = stringResource(R.string.feature_settings_history_exported)
    val exportFailed = stringResource(R.string.feature_settings_history_export_failed)
    val deleted = stringResource(R.string.feature_settings_history_deleted)
    val exporting by viewModel.exporting.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val auth = rememberDeviceAuth()
    val authTitle = stringResource(R.string.feature_settings_history_delete_all_auth)
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { scope.launch { messenger.show(if (viewModel.export(it)) exported else exportFailed) } }
    }
    Page(R.string.feature_settings_history, navigator) {
        cardGroup(
            "export",
            rows = listOf {
                ParloRow(
                    title = stringResource(R.string.feature_settings_history_export),
                    subtitle = if (exporting) {
                        stringResource(R.string.feature_settings_working)
                    } else {
                        stringResource(R.string.feature_settings_history_export_summary)
                    },
                    onClick = if (exporting) null else ({ exporter.launch("call-history.csv") }),
                )
            },
        )
        cardGroup(
            "delete",
            rows = listOf {
                ParloRow(
                    title = stringResource(R.string.feature_settings_history_delete_all),
                    titleColor = MaterialTheme.colorScheme.error,
                    onClick = { confirmDelete = true },
                )
            },
        )
    }
    ParloDialog(
        visible = confirmDelete,
        title = stringResource(R.string.feature_settings_history_delete_all_title),
        text = stringResource(R.string.feature_settings_history_delete_all_message),
        confirmLabel = stringResource(R.string.feature_settings_delete),
        destructive = true,
        // Wiping every call can't be undone, so it also takes the phone's screen lock.
        onConfirm = {
            auth.confirm(authTitle) {
                viewModel.deleteAll()
                messenger.show(deleted)
            }
        },
        onDismiss = { confirmDelete = false },
    )
}

@HiltViewModel
internal class CallHistoryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val callLog: CallLogRepository,
    private val callerInfo: CallerInfoRepository,
    private val typedDigits: TypedDigitsRepository,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val _exporting = MutableStateFlow(false)
    val exporting: StateFlow<Boolean> = _exporting.asStateFlow()

    /**
     * Writes the whole call log to [uri] as CSV, with each number's contact name. False on failure.
     * It runs on the app's scope, so leaving the page never leaves a half-written file.
     */
    suspend fun export(uri: Uri): Boolean = appScope.async(Dispatchers.IO) {
        _exporting.value = true
        try {
            runCatching {
                val calls = callLog.observeCalls().first()
                val names = coroutineScope {
                    val numbers = calls.map { it.number }.filter { it.isNotEmpty() }.distinct()
                    numbers.chunked(LOOKUP_BATCH).flatMap { batch ->
                        batch.map { number -> async { number to callerInfo.lookup(number).name } }.awaitAll()
                    }.toMap()
                }
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { out ->
                    CallHistoryCsv.write(out, calls) { names[it.number] }
                } ?: error("No output stream")
            }.isSuccess
        } finally {
            _exporting.value = false
        }
    }.await()

    /**
     * Deletes every call, and what was typed during them; runs on the app's scope, so leaving the
     * page can't cut it short.
     */
    fun deleteAll() {
        appScope.launch(Dispatchers.IO) {
            callLog.deleteAll()
            typedDigits.deleteAll()
        }
    }

    private companion object {
        const val LOOKUP_BATCH = 50
    }
}
