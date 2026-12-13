package com.ridehead.app

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.ridehead.app.milestones.MilestoneWorker
import com.ridehead.app.steps.StepSyncWorker
import org.osmdroid.config.Configuration
import java.util.concurrent.TimeUnit

class RideheadApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Configuration.getInstance().userAgentValue = packageName
        // A bigger persistent tile cache means tiles already seen don't need to be
        // re-downloaded every time the map rotates or zooms, which was the main
        // cause of the white flashing while riding.
        Configuration.getInstance().tileFileSystemCacheMaxBytes = 300L * 1024 * 1024
        Configuration.getInstance().tileFileSystemCacheTrimBytes = 250L * 1024 * 1024

        // Keeps daily step counts current (and synced to the challenge, once paired)
        // even when the app isn't open. 15 minutes is WorkManager's minimum interval
        // for periodic work — plenty granular for a daily/weekly/monthly step challenge.
        val stepSyncRequest = PeriodicWorkRequestBuilder<StepSyncWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "step_sync", ExistingPeriodicWorkPolicy.KEEP, stepSyncRequest
        )

        // Checks once a day whether today completes a month/quarter/half-year/year,
        // and if so sends a celebratory recap notification of everything done in it.
        val milestoneRequest = PeriodicWorkRequestBuilder<MilestoneWorker>(24, TimeUnit.HOURS).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "milestone_check", ExistingPeriodicWorkPolicy.KEEP, milestoneRequest
        )
    }
}
