package com.ridehead.app.util

import android.content.Context
import android.net.Uri
import com.ridehead.app.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Backs up / restores the entire local database (rides, segments, known areas,
 * personal records — everything) as a single file the person controls directly,
 * independent of whether any given app update's schema migration goes smoothly.
 */
object BackupManager {

    suspend fun exportBackup(context: Context, destinationUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val db = AppDatabase.get(context)
            // Flush the write-ahead log into the main database file first, so the
            // copy below is complete and consistent rather than missing recent writes.
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }

            val dbFile = context.getDatabasePath(AppDatabase.DB_FILE_NAME)
            val out = context.contentResolver.openOutputStream(destinationUri) ?: return@withContext false
            out.use { output -> dbFile.inputStream().use { input -> input.copyTo(output) } }
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun importBackup(context: Context, sourceUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            AppDatabase.closeAndReset()
            val dbFile = context.getDatabasePath(AppDatabase.DB_FILE_NAME)

            // Clear any stale write-ahead-log / shared-memory sidecar files so they
            // can't conflict with the database file being restored.
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()

            val input = context.contentResolver.openInputStream(sourceUri) ?: return@withContext false
            input.use { inStream -> dbFile.outputStream().use { output -> inStream.copyTo(output) } }
            true
        } catch (e: Exception) {
            false
        }
    }
}
