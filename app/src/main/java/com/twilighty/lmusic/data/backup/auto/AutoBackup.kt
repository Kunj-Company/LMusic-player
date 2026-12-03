package com.twilighty.lmusic.data.backup.auto

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.twilighty.lmusic.data.backup.BackupManager
import com.twilighty.lmusic.data.backup.model.BackupSection
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import timber.log.Timber
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private val Context.autoBackupDataStore: DataStore<Preferences> by preferencesDataStore(name = "lmusic_auto_backup")

/**
 * Optional weekly backup of every section to the app's own external files folder
 * (Android/data/<package>/files/backups). Only the newest [KEEP_FILES] are kept.
 *
 * That folder is removed with the app, so this protects against data loss inside the app (a bad
 * restore, a database reset), not against uninstalling: the Settings screen tells people to copy
 * a file elsewhere, or to use "Create backup" for a file they keep.
 */
@Singleton
class AutoBackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val store get() = context.autoBackupDataStore

    val enabled: Flow<Boolean> = store.data.map { it[ENABLED] ?: false }
    val lastBackupAt: Flow<Long> = store.data.map { it[LAST_AT] ?: 0L }

    val folder: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "backups")

    suspend fun setEnabled(enabled: Boolean) {
        store.edit { it[ENABLED] = enabled }
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(7, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).build())
            .setInitialDelay(1, TimeUnit.HOURS)
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    internal suspend fun markBackedUp(at: Long) {
        store.edit { it[LAST_AT] = at }
    }

    companion object {
        const val WORK_NAME = "lmusic_auto_backup"
        const val KEEP_FILES = 4
        const val FILE_PREFIX = "LMusic_auto_"
        private val ENABLED = booleanPreferencesKey("enabled")
        private val LAST_AT = longPreferencesKey("last_backup_at")

        /** Files beyond the newest [keep] auto backups, oldest first. Pure, for tests. */
        fun filesToPrune(names: List<String>, keep: Int = KEEP_FILES): List<String> =
            names.filter { it.startsWith(FILE_PREFIX) && it.endsWith(".pxpl") }
                .sorted() // the timestamp in the name sorts by age
                .dropLast(keep)
    }
}

@HiltWorker
class AutoBackupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val backupManager: BackupManager,
    private val repository: AutoBackupRepository,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val folder = repository.folder.apply { mkdirs() }
        val now = System.currentTimeMillis()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
        val file = File(folder, "${AutoBackupRepository.FILE_PREFIX}$stamp.pxpl")

        val result = backupManager.export(Uri.fromFile(file), BackupSection.entries.toSet()) { }
        if (result.isFailure) {
            Timber.w(result.exceptionOrNull(), "Automatic backup failed")
            file.delete()
            return if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
        repository.markBackedUp(now)
        AutoBackupRepository.filesToPrune(folder.list()?.toList().orEmpty())
            .forEach { File(folder, it).delete() }
        return Result.success()
    }
}
