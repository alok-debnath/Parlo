package io.github.alokdebnath.parlo.core.updater

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.updaterStore: DataStore<Preferences> by preferencesDataStore(name = "updater")

/** What the updater keeps between runs: the switch, the last answer from GitHub and the dismissed card. */
@Singleton
internal class UpdateStore @Inject constructor(@ApplicationContext private val context: Context) {
    private val store get() = context.updaterStore

    val autoCheck: Flow<Boolean> = store.data.map { it[AUTO_CHECK] ?: true }.distinctUntilChanged()

    val dismissedVersion: Flow<String?> = store.data.map { it[DISMISSED_VERSION] }.distinctUntilChanged()

    suspend fun lastCheckMillis(): Long = store.data.first()[LAST_CHECK] ?: 0L

    /** The last release answer and its ETag; both null before the first answer. */
    suspend fun cachedRelease(): Pair<String?, String?> = store.data.first().let {
        it[RELEASE_BODY] to it[RELEASE_ETAG]
    }

    suspend fun setAutoCheck(enabled: Boolean) = store.edit { it[AUTO_CHECK] = enabled }

    suspend fun setDismissed(version: String) = store.edit { it[DISMISSED_VERSION] = version }

    suspend fun saveRelease(body: String, etag: String?, nowMillis: Long) = store.edit {
        it[RELEASE_BODY] = body
        if (etag != null) it[RELEASE_ETAG] = etag else it.remove(RELEASE_ETAG)
        it[LAST_CHECK] = nowMillis
    }

    suspend fun markChecked(nowMillis: Long) = store.edit { it[LAST_CHECK] = nowMillis }

    private companion object {
        val AUTO_CHECK = booleanPreferencesKey("auto_check")
        val DISMISSED_VERSION = stringPreferencesKey("dismissed_version")
        val LAST_CHECK = longPreferencesKey("last_check")
        val RELEASE_BODY = stringPreferencesKey("release_body")
        val RELEASE_ETAG = stringPreferencesKey("release_etag")
    }
}
