package com.example.universalcopy

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.UUID
import java.util.concurrent.TimeUnit

class ClipboardUploadWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val room = inputData.getString(KEY_ROOM).orEmpty()
        val text = inputData.getString(KEY_TEXT).orEmpty()
        if (room.isBlank() || text.isBlank() || FirebaseApp.getApps(applicationContext).isEmpty()) return Result.failure()
        return try {
            val auth = FirebaseAuth.getInstance()
            if (auth.currentUser == null) Tasks.await(auth.signInAnonymously())
            Tasks.await(
                FirebaseFirestore.getInstance().collection("rooms").document(room).collection("clips").add(
                    mapOf(
                        "text" to text.take(10_000),
                        "device" to android.os.Build.MODEL,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "senderId" to auth.currentUser!!.uid
                    )
                )
            )
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < 5) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val KEY_ROOM = "room"
        private const val KEY_TEXT = "text"

        fun enqueue(context: Context, room: String, text: String) {
            val request = OneTimeWorkRequestBuilder<ClipboardUploadWorker>()
                .setInputData(Data.Builder().putString(KEY_ROOM, room).putString(KEY_TEXT, text).build())
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("clipboard-${UUID.randomUUID()}", ExistingWorkPolicy.KEEP, request)
        }
    }
}
