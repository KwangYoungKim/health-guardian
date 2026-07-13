package com.example.alarmapp

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import java.io.File

class ImageSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val context = applicationContext
            val sourceDir = File(context.filesDir, "memo_images")
            if (!sourceDir.exists() || !sourceDir.isDirectory) {
                return@withContext Result.success()
            }

            // Keep track of uploaded files in SharedPreferences to avoid re-uploading
            val prefs = context.getSharedPreferences("image_sync_prefs", Context.MODE_PRIVATE)
            val files = sourceDir.listFiles() ?: return@withContext Result.success()

            for (file in files) {
                if (file.isFile && !prefs.getBoolean(file.name, false)) {
                    // Upload this file
                    val requestFile = RequestBody.create(MediaType.parse("image/*"), file)
                    val body = MultipartBody.Part.createFormData("file", file.name, requestFile)
                    val filenameBody = RequestBody.create(MediaType.parse("text/plain"), file.name)

                    val response = ApiClient.instance.uploadImage(body, filenameBody)
                    if (response.isSuccessful) {
                        // Mark as uploaded
                        prefs.edit().putBoolean(file.name, true).apply()
                    }
                }
            }

            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.retry()
        }
    }

    companion object {
        fun scheduleImageSync(context: Context, hour: Int) {
            val currentTime = java.util.Calendar.getInstance()
            val targetTime = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, hour)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                if (before(currentTime)) {
                    add(java.util.Calendar.DAY_OF_MONTH, 1)
                }
            }
            val initialDelay = targetTime.timeInMillis - currentTime.timeInMillis

            val workRequest = androidx.work.PeriodicWorkRequestBuilder<ImageSyncWorker>(24, java.util.concurrent.TimeUnit.HOURS)
                .setInitialDelay(initialDelay, java.util.concurrent.TimeUnit.MILLISECONDS)
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .build()

            androidx.work.WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "ImageSync",
                androidx.work.ExistingPeriodicWorkPolicy.UPDATE,
                workRequest
            )
        }
    }
}
