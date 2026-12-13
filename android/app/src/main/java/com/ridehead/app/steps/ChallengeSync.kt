package com.ridehead.app.steps

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

data class DailyStepEntry(
    val deviceId: String,
    val displayName: String,
    val date: String, // yyyy-MM-dd
    val steps: Long
)

object ChallengeSync {
    /** True once google-services.json has been added and the app rebuilt — before that,
     *  every function here safely does nothing instead of crashing. */
    fun isFirebaseConfigured(context: Context): Boolean =
        try { FirebaseApp.getApps(context).isNotEmpty() } catch (e: Exception) { false }

    private fun db() = FirebaseFirestore.getInstance()

    suspend fun pushDailySteps(context: Context, pairCode: String, deviceId: String, displayName: String, steps: Long) {
        if (!isFirebaseConfigured(context)) return
        val date = LocalDate.now().toString()
        val docId = "${deviceId}_$date"
        val data = mapOf(
            "deviceId" to deviceId,
            "displayName" to displayName,
            "date" to date,
            "steps" to steps,
            "updatedAtMillis" to System.currentTimeMillis()
        )
        try {
            db().collection("pairs").document(pairCode)
                .collection("daily_steps").document(docId)
                .set(data)
                .await()
        } catch (e: Exception) {
            // Best-effort sync — a failed push here (offline, etc.) just means it'll
            // catch up on the next periodic sync rather than crashing anything.
        }
    }

    /** Live updates for every daily entry within [startDate, endDate] (inclusive), for both people. */
    fun observeRange(context: Context, pairCode: String, startDate: String, endDate: String): Flow<List<DailyStepEntry>> = callbackFlow {
        if (!isFirebaseConfigured(context)) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val registration: ListenerRegistration = db().collection("pairs").document(pairCode)
            .collection("daily_steps")
            .whereGreaterThanOrEqualTo("date", startDate)
            .whereLessThanOrEqualTo("date", endDate)
            .addSnapshotListener { snapshot, _ ->
                val entries = snapshot?.documents?.mapNotNull { doc ->
                    val deviceId = doc.getString("deviceId") ?: return@mapNotNull null
                    val displayName = doc.getString("displayName") ?: "Player"
                    val date = doc.getString("date") ?: return@mapNotNull null
                    val steps = doc.getLong("steps") ?: 0L
                    DailyStepEntry(deviceId, displayName, date, steps)
                } ?: emptyList()
                trySend(entries)
            }
        awaitClose { registration.remove() }
    }
}
