package io.github.alokdebnath.parlo.core.data.calllog

import android.Manifest
import android.annotation.SuppressLint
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
import io.github.alokdebnath.parlo.core.data.notes.CallNotesRepository
import io.github.alokdebnath.parlo.core.data.util.observe
import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.CallType
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import io.github.alokdebnath.parlo.core.model.PhoneAccount
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

@Singleton
internal class SystemCallLogRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notes: CallNotesRepository,
) : CallLogRepository {
    private val resolver get() = context.contentResolver

    override fun observeCalls(): Flow<List<CallLogEntry>> = observe(selection = null, args = null)

    override fun observeCallsWith(number: String): Flow<List<CallLogEntry>> =
        observe(selection = "${Calls.NUMBER} = ?", args = arrayOf(number))

    override suspend fun delete(ids: Collection<Long>) {
        if (ids.isEmpty() || !can(Manifest.permission.WRITE_CALL_LOG)) return
        withContext(Dispatchers.IO) {
            // A call's note goes with it; read the calls first, as the note is matched by number and time.
            val doomed = ids.chunked(MAX_SQL_ARGS).flatMap { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                query(
                    "${Calls._ID} IN ($placeholders)",
                    chunk.map(Long::toString).toTypedArray(),
                    AccountCache(context),
                )
            }
            // The other calls to those numbers, so a note is only dropped if it belongs to a deleted call.
            val doomedIds = doomed.mapTo(HashSet()) { it.id }
            val kept = doomed.map { it.number }.distinct().flatMap { number ->
                query("${Calls.NUMBER} = ?", arrayOf(number), AccountCache(context))
            }.filter { it.id !in doomedIds }
            ids.chunked(MAX_SQL_ARGS).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                resolver.delete(
                    Calls.CONTENT_URI,
                    "${Calls._ID} IN ($placeholders)",
                    chunk.map(Long::toString).toTypedArray(),
                )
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

    private fun query(selection: String?, args: Array<String>?, accounts: AccountCache): List<CallLogEntry> =
        runCatching {
            resolver.query(Calls.CONTENT_URI, PROJECTION, selection, args, "${Calls.DATE} DESC")?.use { cursor ->
                buildList(cursor.count) {
                    while (cursor.moveToNext()) add(cursor.toEntry(accounts))
                }
            }
        }.getOrNull().orEmpty()

    private fun Cursor.toEntry(accounts: AccountCache): CallLogEntry {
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
            account = accounts.describe(componentName, accountId),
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
            return cache.getOrPut("$component/$id") {
                val handle =
                    PhoneAccountHandle(
                        android.content.ComponentName.unflattenFromString(component) ?: return@getOrPut null,
                        id,
                    )
                runCatching { telecom?.getPhoneAccount(handle) }.getOrNull()?.let {
                    PhoneAccount(
                        id = "$component/$id",
                        label = it.label?.toString().orEmpty(),
                        simSlot = null,
                        color = it.highlightColor.takeIf { c ->
                            c !=
                                0
                        },
                    )
                }
            }
        }
    }

    private companion object {
        const val MAX_SQL_ARGS = 500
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
