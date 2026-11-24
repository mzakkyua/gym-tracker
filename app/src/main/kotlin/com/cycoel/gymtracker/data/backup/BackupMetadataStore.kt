package com.cycoel.gymtracker.data.backup

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.backupStatusDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "gym_tracker_backup_status",
)

data class AutoBackupStatusMetadata(
    val lastSuccessEpochMs: Long? = null,
    val lastSuccessLocalDate: String? = null,
    val lastFailureEpochMs: Long? = null,
    val lastFailureMessage: String? = null,
    val retryPending: Boolean = false,
)

/**
 * Operational metadata store for Automatic Backup status, intentionally separated from
 * `UserPreferences` so Reset All Data clears backup status while preserving App Settings (PRD §5.18).
 */
interface BackupMetadataStore {
    val status: Flow<AutoBackupStatusMetadata>
    suspend fun getSnapshot(): AutoBackupStatusMetadata
    suspend fun recordSuccess(epochMs: Long, localDateIso: String)
    suspend fun recordFailure(epochMs: Long, message: String, retryScheduled: Boolean)
    suspend fun clear()
}

@Singleton
class DataStoreBackupMetadataStore(
    private val dataStore: DataStore<Preferences>,
) : BackupMetadataStore {

    @Inject
    constructor(@ApplicationContext context: Context) : this(context.backupStatusDataStore)

    override val status: Flow<AutoBackupStatusMetadata> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            AutoBackupStatusMetadata(
                lastSuccessEpochMs = prefs[Keys.LAST_SUCCESS_EPOCH_MS],
                lastSuccessLocalDate = prefs[Keys.LAST_SUCCESS_LOCAL_DATE],
                lastFailureEpochMs = prefs[Keys.LAST_FAILURE_EPOCH_MS],
                lastFailureMessage = prefs[Keys.LAST_FAILURE_MESSAGE],
                retryPending = prefs[Keys.RETRY_PENDING] ?: false,
            )
        }

    override suspend fun getSnapshot(): AutoBackupStatusMetadata = status.first()

    override suspend fun recordSuccess(epochMs: Long, localDateIso: String) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_SUCCESS_EPOCH_MS] = epochMs
            prefs[Keys.LAST_SUCCESS_LOCAL_DATE] = localDateIso
            prefs.remove(Keys.LAST_FAILURE_EPOCH_MS)
            prefs.remove(Keys.LAST_FAILURE_MESSAGE)
            prefs[Keys.RETRY_PENDING] = false
        }
    }

    override suspend fun recordFailure(epochMs: Long, message: String, retryScheduled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_FAILURE_EPOCH_MS] = epochMs
            prefs[Keys.LAST_FAILURE_MESSAGE] = message
            prefs[Keys.RETRY_PENDING] = retryScheduled
        }
    }

    override suspend fun clear() {
        dataStore.edit { it.clear() }
    }

    private object Keys {
        val LAST_SUCCESS_EPOCH_MS = longPreferencesKey("last_success_epoch_ms")
        val LAST_SUCCESS_LOCAL_DATE = stringPreferencesKey("last_success_local_date")
        val LAST_FAILURE_EPOCH_MS = longPreferencesKey("last_failure_epoch_ms")
        val LAST_FAILURE_MESSAGE = stringPreferencesKey("last_failure_message")
        val RETRY_PENDING = booleanPreferencesKey("retry_pending")
    }
}
