package com.ridehead.app.steps

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ridehead.app.util.AppPrefs

class StepSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val raw = StepReader.readRawCumulativeSteps(applicationContext) ?: return Result.success()
        val todaySteps = StepBaselineStore.applyReading(applicationContext, raw)

        val pairCode = AppPrefs.getPairCode(applicationContext)
        if (pairCode != null) {
            ChallengeSync.pushDailySteps(
                context = applicationContext,
                pairCode = pairCode,
                deviceId = AppPrefs.getDeviceId(applicationContext),
                displayName = AppPrefs.getDisplayName(applicationContext),
                steps = todaySteps
            )
        }
        return Result.success()
    }
}
