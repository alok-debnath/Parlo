package io.github.alokdebnath.parlo.core.data.calllog

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.CallLog.Calls
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.notes.CallNotesRepository
import io.github.alokdebnath.parlo.core.data.util.PermissionsChanged
import io.github.alokdebnath.parlo.core.data.util.observe
import io.github.alokdebnath.parlo.core.data.util.queryList
import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallType
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import io.github.alokdebnath.parlo.core.model.PhoneAccount
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withContext

@Singleton
internal class SystemCallLogRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notes: CallNotesRepository,
    @ApplicationScope private val appScope: CoroutineScope,
    private val permissions: PermissionsChanged,
) : CallLogRepository {
    private val resolver get() = context.contentResolver

    // Shared, so Recents and the others read the log once per change, not once each. Built when sharing starts,
    // so the permission and the SIMs are looked at again then and on every permission change. The last value is
    // dropped a while after the last screen leaves, so the next one never starts on a stale list.
    private val calls = permissions.changes
        .flatMapLatest { observe(selection = null, args = null) }
        .shareIn(appScope, SharingStarted.WhileSubscribed(SHARE_KEEP_ALIVE_MS, SHARE_REPLAY_MS), replay = 1)

    override fun observeCalls(): Flow<List<CallLogEntry>> = calls

    override fun observeCallsWith(number: String): Flow<List<CallLogEntry>> =
        observe(selection = "${Calls.NUMBER} = ?", args = arrayOf(number))

    override suspend fun delete(ids: Collection<Long>) {
        if (ids.isEmpty() || !can(Manifest.permission.WRITE_CALL_LOG)) return
        withContext(Dispatchers.IO) {
            // A call's note goes with it; read the calls first, as the note is matched by number and time.
            val doomed = ids.chunked(MAX_SQL_ARGS).flatMap { chunk -> query(idsIn(chunk), idArgs(chunk)) }
            // The other calls to those numbers, so a note is only dropped if it belongs to a deleted call.
            val doomedIds = doomed.mapTo(HashSet()) { it.id }
            val kept = doomed.map { it.number }.distinct().chunked(MAX_SQL_ARGS).flatMap { numbers ->
                val placeholders = numbers.joinToString(",") { "?" }
                query("${Calls.NUMBER} IN ($placeholders)", numbers.toTypedArray())
            }.filter { it.id !in doomedIds }
            ids.chunked(MAX_SQL_ARGS).forEach { chunk ->
                resolver.delete(Calls.CONTENT_URI, idsIn(chunk), idArgs(chunk))
            }
            notes.deleteForCalls(doomed, kept)
        }
    }

    override suspend fun deleteAll() {
        if (!can(Manifest.permission.WRITE_CALL_LOG)) return
        withContext(Dispatchers.IO) {
            resolver.delete(Calls.CONTENT_URI, null, null)
            notes.deleteAll()
        }
    }

    @SuppressLint("MissingPermission") // The default dialer may cancel the notification.
    override suspend fun markMissedCallsRead() {
        withContext(Dispatchers.IO) {
            runCatching { context.getSystemService<TelecomManager>()?.cancelMissedCallsNotification() }
            if (!can(Manifest.permission.WRITE_CALL_LOG)) return@withContext
            val values = ContentValues().apply {
                put(Calls.NEW, 0)
                put(Calls.IS_READ, 1)
            }
            resolver.update(
                Calls.CONTENT_URI,
                values,
                "${Calls.NEW} = 1 AND ${Calls.TYPE} = ${Calls.MISSED_TYPE}",
                null,
            )
        }
    }

    /** Re-reads the log on every change, off the main thread; bursts collapse into one read. */
    private fun observe(selection: String?, args: Array<String>?): Flow<List<CallLogEntry>> {
        val accounts = AccountCache(context)
        return resolver.observe(Calls.CONTENT_URI) {
            if (can(Manifest.permission.READ_CALL_LOG)) query(selection, args, accounts) else emptyList()
        }
    }

    /** The matching calls, newest first; without [accounts] the SIM of each call is left out. */
    private fun query(selection: String?, args: Array<String>?, accounts: AccountCache? = null): List<CallLogEntry> =
        resolver.queryList(Calls.CONTENT_URI, PROJECTION, selection, args, "${Calls.DATE} DESC") {
            it.toEntry(accounts)
        }

    private fun idsIn(chunk: List<Long>) = "${Calls._ID} IN (${chunk.joinToString(",") { "?" }})"

    private fun idArgs(chunk: List<Long>) = Array(chunk.size) { chunk[it].toString() }

    private fun Cursor.toEntry(accounts: AccountCache?): CallLogEntry {
        val componentName = getString(COL_ACCOUNT_COMPONENT)
        val accountId = getString(COL_ACCOUNT_ID)
        return CallLogEntry(
            id = getLong(COL_ID),
            number = getString(COL_NUMBER).orEmpty(),
            presentation = when (getInt(COL_PRESENTATION)) {
                Calls.PRESENTATION_ALLOWED -> NumberPresentation.Allowed
                Calls.PRESENTATION_RESTRICTED -> NumberPresentation.Restricted
                Calls.PRESENTATION_PAYPHONE -> NumberPresentation.Payphone
                else -> NumberPresentation.Unknown
            },
            type = when (getInt(COL_TYPE)) {
                Calls.INCOMING_TYPE -> CallType.Incoming
                Calls.OUTGOING_TYPE -> CallType.Outgoing
                Calls.MISSED_TYPE -> CallType.Missed
                Calls.REJECTED_TYPE -> CallType.Rejected
                Calls.BLOCKED_TYPE -> CallType.Blocked
                Calls.VOICEMAIL_TYPE -> CallType.Voicemail
                Calls.ANSWERED_EXTERNALLY_TYPE -> CallType.AnsweredElsewhere
                else -> CallType.Incoming
            },
            dateMillis = getLong(COL_DATE),
            durationSeconds = getLong(COL_DURATION),
            account = accounts?.describe(componentName, accountId),
            cachedName = getString(COL_NAME)?.takeIf { it.isNotBlank() },
            cachedNumberLabel = getString(COL_LABEL)?.takeIf { it.isNotBlank() },
            cachedPhotoUri = getString(COL_PHOTO)?.takeIf { it.isNotBlank() },
            isNew = getInt(COL_NEW) == 1 && getInt(COL_IS_READ) == 0,
            isVideo = (getInt(COL_FEATURES) and Calls.FEATURES_VIDEO) != 0,
            location = getString(COL_LOCATION)?.takeIf { it.isNotBlank() },
        )
    }

    private fun can(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Describes each SIM once per query instead of once per call. */
    private class AccountCache(private val context: Context) {
        private val cache = mutableMapOf<String, PhoneAccount?>()
        private val telecom = context.getSystemService<TelecomManager>()
        private val multiSim = runCatching {
            @SuppressLint("MissingPermission")
            val count = telecom?.callCapablePhoneAccounts?.size ?: 0
            count > 1
        }.getOrDefault(false)

        fun describe(component: String?, id: String?): PhoneAccount? {
            if (!multiSim || component == null || id == null) return null
            val key = "$component/$id"
            if (key in cache) return cache[key]
            val account = run {
                val handle =
                    PhoneAccountHandle(ComponentName.unflattenFromString(component) ?: return@run null, id)
                runCatching { telecom?.getPhoneAccount(handle) }.getOrNull()?.let {
                    PhoneAccount(
                        id = "$component/$id",
                        label = it.label?.toString().orEmpty(),
                        simSlot = null,
                        color = it.highlightColor.takeIf { c -> c != 0 },
                    )
                }
            }
            cache[key] = account
            return account
        }
    }

    private companion object {
        const val MAX_SQL_ARGS = 500
        const val SHARE_KEEP_ALIVE_MS = 5_000L
        const val SHARE_REPLAY_MS = 30_000L
        val PROJECTION = arrayOf(
            Calls._ID,
            Calls.NUMBER,
            Calls.NUMBER_PRESENTATION,
            Calls.TYPE,
            Calls.DATE,
            Calls.DURATION,
            Calls.PHONE_ACCOUNT_COMPONENT_NAME,
            Calls.PHONE_ACCOUNT_ID,
            Calls.CACHED_NAME,
            Calls.CACHED_NUMBER_LABEL,
            Calls.CACHED_PHOTO_URI,
            Calls.NEW,
            Calls.IS_READ,
            Calls.FEATURES,
            Calls.GEOCODED_LOCATION,
        )
        const val COL_ID = 0
        const val COL_NUMBER = 1
        const val COL_PRESENTATION = 2
        const val COL_TYPE = 3
        const val COL_DATE = 4
        const val COL_DURATION = 5
        const val COL_ACCOUNT_COMPONENT = 6
        const val COL_ACCOUNT_ID = 7
        const val COL_NAME = 8
        const val COL_LABEL = 9
        const val COL_PHOTO = 10
        const val COL_NEW = 11
        const val COL_IS_READ = 12
        const val COL_FEATURES = 13
        const val COL_LOCATION = 14
    }
}
