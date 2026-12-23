package com.hk.dial.data.contacts

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Daily purge of Trash entries older than 30 days. */
class ContactTrashWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = runCatching {
        ContactTrashStore.purge(applicationContext)
        Result.success()
    }.getOrElse {
        Log.e(TAG, "Trash purge failed", it)
        Result.retry()
    }

    companion object {
        private const val TAG = "DialTrash"
        private const val UNIQUE_NAME = "contact-trash-purge"

        /** Enqueues the daily purge; an existing schedule is kept. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ContactTrashWorker>(1, TimeUnit.DAYS).build()
            runCatching {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    UNIQUE_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
            }.onFailure { Log.e(TAG, "Could not schedule the trash purge", it) }
        }
    }
}
