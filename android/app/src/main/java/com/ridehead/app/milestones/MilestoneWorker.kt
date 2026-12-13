package com.ridehead.app.milestones

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ridehead.app.MainActivity
import com.ridehead.app.R
import com.ridehead.app.data.ActivityType
import com.ridehead.app.data.AppDatabase
import com.ridehead.app.data.RideEntity
import com.ridehead.app.util.AppPrefs
import com.ridehead.app.util.fmtElapsed
import com.ridehead.app.util.metersToMiles
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class MilestoneWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    companion object {
        const val CHANNEL_ID = "ridehead_milestones"
        private const val BASE_NOTIF_ID = 5000
    }

    override suspend fun doWork(): Result {
        val db = AppDatabase.get(applicationContext)
        val allRides = db.rideDao().getAllRidesOnce()
        val ridesByDate = allRides.mapNotNull { ride ->
            try { Instant.parse(ride.dateIso).atZone(ZoneId.systemDefault()).toLocalDate() to ride }
            catch (e: Exception) { null }
        }

        val today = LocalDate.now()
        val isLastDayOfMonth = today.plusDays(1).monthValue != today.monthValue
        if (!isLastDayOfMonth) return Result.success() // only ever a milestone on the last day of a month

        createChannelIfNeeded()

        // Monthly — always fires on the last day of every month.
        sendMilestoneIfNew(
            key = "month_${today.year}-${today.monthValue}",
            title = "📅 ${today.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())} Recap",
            start = today.withDayOfMonth(1), end = today, ridesByDate = ridesByDate, notifId = 1
        )

        // Quarterly — last day of March, June, September, December.
        if (today.monthValue % 3 == 0) {
            val quarter = today.monthValue / 3
            val start = LocalDate.of(today.year, today.monthValue - 2, 1)
            sendMilestoneIfNew(
                key = "quarter_${today.year}-Q$quarter",
                title = "📅 Q$quarter ${today.year} Recap",
                start = start, end = today, ridesByDate = ridesByDate, notifId = 2
            )
        }

        // Half-year — last day of June or December.
        if (today.monthValue == 6 || today.monthValue == 12) {
            val half = if (today.monthValue == 6) 1 else 2
            val start = if (half == 1) LocalDate.of(today.year, 1, 1) else LocalDate.of(today.year, 7, 1)
            sendMilestoneIfNew(
                key = "half_${today.year}-H$half",
                title = "📅 First Half of ${today.year} Recap".takeIf { half == 1 } ?: "📅 Second Half of ${today.year} Recap",
                start = start, end = today, ridesByDate = ridesByDate, notifId = 3
            )
        }

        // Yearly — December 31st.
        if (today.monthValue == 12) {
            sendMilestoneIfNew(
                key = "year_${today.year}",
                title = "🎉 ${today.year} Year in Review",
                start = LocalDate.of(today.year, 1, 1), end = today, ridesByDate = ridesByDate, notifId = 4
            )
        }

        return Result.success()
    }

    private fun sendMilestoneIfNew(
        key: String, title: String, start: LocalDate, end: LocalDate,
        ridesByDate: List<Pair<LocalDate, RideEntity>>, notifId: Int
    ) {
        if (AppPrefs.isMilestoneSent(applicationContext, key)) return

        val periodRides = ridesByDate.filter { (date, _) -> !date.isBefore(start) && !date.isAfter(end) }.map { it.second }
        AppPrefs.markMilestoneSent(applicationContext, key)
        if (periodRides.isEmpty()) return // nothing to celebrate — skip silently, don't spam an empty recap

        val totalMiles = periodRides.sumOf { metersToMiles(it.distanceM) }
        val totalDurationMs = periodRides.sumOf { (it.durationS * 1000).toLong() }
        val totalCalories = periodRides.sumOf { it.caloriesBurned ?: 0 }
        val byActivity = periodRides.groupBy { ActivityType.fromLabel(it.activityType) }

        val summaryLine = "${periodRides.size} activities · ${"%.1f".format(totalMiles)} mi · ${fmtElapsed(totalDurationMs)}" +
            if (totalCalories > 0) " · $totalCalories kcal" else ""

        val breakdown = byActivity.entries.joinToString("\n") { (type, list) ->
            "${type.emoji} ${type.label}: ${list.size} · ${"%.1f".format(list.sumOf { metersToMiles(it.distanceM) })} mi"
        }

        postNotification(notifId, title, summaryLine, "$summaryLine\n\n$breakdown")
    }

    private fun postNotification(notifId: Int, title: String, shortText: String, bigText: String) {
        val openAppIntent = Intent(applicationContext, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            applicationContext, notifId, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(shortText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setSmallIcon(R.drawable.ic_notification)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.notify(BASE_NOTIF_ID + notifId, notification)
    }

    private fun createChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Activity recaps", NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Monthly, quarterly, half-year, and yearly totals — a little reward for your progress" }
            applicationContext.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}
