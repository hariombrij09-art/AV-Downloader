
package com.avdownloader.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

class DownloadService : Service() {

    companion object {
        const val ACTION_PROGRESS =
            "com.avdownloader.app.DOWNLOAD_PROGRESS"

        private const val CHANNEL_ID = "av_download_channel"
        private const val NOTIFICATION_ID = 701
        private const val PREFS_NAME =
            "AV_DOWNLOADER_CUSTOM_DOWNLOADS"
    }

    private class DownloadTask(
        val id: String,
        val url: String,
        val fileName: String,
        val userAgent: String,
        val cookie: String?,
        val mimeType: String?
    ) {
        @Volatile var paused = false
        @Volatile var cancelled = false
        @Volatile var connection: HttpURLConnection? = null
        @Volatile var inputStream: InputStream? = null
        @Volatile var thread: Thread? = null
        @Volatile var status = "Pending"
        @Volatile var downloaded = 0L
        @Volatile var total = -1L
        @Volatile var savedUri: String? = null
        @Volatile var savedPath: String? = null
    }

    private val tasks =
        ConcurrentHashMap<String, DownloadTask>()

    private data class SavedFile(
        val uri: String? = null,
        val path: String? = null
    )

    private fun prefs() =
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)

    private fun key(id: String, field: String) =
        "download_${id}_$field"

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        recoverInterruptedDownloads()
    }

    private fun recoverInterruptedDownloads() {
        val preferences = prefs()
        val editor = preferences.edit()
        var changed = false

        for (entry in preferences.all) {
            if (!entry.key.startsWith("download_") ||
                !entry.key.endsWith("_status")) {
                continue
            }

            val status = entry.value as? String ?: continue

            if (status == "Running" || status == "Pending") {
                editor.putString(entry.key, "Paused")
                changed = true
            }
        }

        if (changed) {
            editor.apply()
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        startForeground(
            NOTIFICATION_ID,
            createNotification("AV Downloader तैयार है")
        )

        val action = intent?.action ?: return START_NOT_STICKY

        val id = intent.getStringExtra(
            DownloadController.EXTRA_ID
        ) ?: return START_NOT_STICKY

        when (action) {

            DownloadController.ACTION_START -> {

                val url = intent.getStringExtra(
                    DownloadController.EXTRA_URL
                ) ?: return START_NOT_STICKY

                val task = DownloadTask(
                    id = id,
                    url = url,
                    fileName = intent.getStringExtra(
                        DownloadController.EXTRA_FILE_NAME
                    ) ?: "download_file",
                    userAgent = intent.getStringExtra(
                        DownloadController.EXTRA_USER_AGENT
                    ) ?: "",
                    cookie = intent.getStringExtra(
                        DownloadController.EXTRA_COOKIE
                    ),
                    mimeType = intent.getStringExtra(
                        DownloadController.EXTRA_MIME_TYPE
                    )
                )

                tasks[id] = task
                saveTaskRecord(task)

                updateNotification(
                    "नई डाउनलोड: ${task.fileName}"
                )

                startDownload(task)
            }

            DownloadController.ACTION_PAUSE -> {
                pauseDownload(id)
            }

            DownloadController.ACTION_RESUME -> {
                resumeDownload(id)
            }

            DownloadController.ACTION_CANCEL -> {
                cancelDownload(id)
            }
        }

        return START_NOT_STICKY
    }

    private fun startDownload(task: DownloadTask) {

        if (task.thread?.isAlive == true) return

        task.paused = false
        task.cancelled = false
        task.status = "Running"

        sendProgress(task)

        task.thread = Thread {
            downloadFile(task)
        }.also {
            it.start()
        }
    }

    private fun pauseDownload(id: String) {

        val task = tasks[id] ?: restoreTask(id) ?: return

        if (task.status != "Running") return

        task.paused = true

        try {
            task.connection?.disconnect()
        } catch (_: Exception) {
        }

        updateNotification(
            "डाउनलोड रोका जा रहा है: ${task.fileName}"
        )
    }

    private fun resumeDownload(id: String) {

        val task = tasks[id] ?: restoreTask(id) ?: return

        if (task.status != "Paused" &&
            task.status != "Failed") {
            return
        }

        startDownload(task)
    }

    private fun cancelDownload(id: String) {

        val task = tasks[id] ?: restoreTask(id) ?: return

        if (task.status == "Completed" ||
            task.status == "Cancelled") {
            return
        }

        task.cancelled = true
        task.paused = false

        task.connection?.disconnect()

        if (task.thread?.isAlive != true) {

            partialFile(task).delete()

            task.status = "Cancelled"

            sendProgress(task)
        }

        updateNotification(
            "डाउनलोड Cancel किया जा रहा है: ${task.fileName}"
        )
    }

    private fun restoreTask(id: String): DownloadTask? {

        val preferences = prefs()

        val url = preferences.getString(
            key(id, "url"), null
        ) ?: return null

        val fileName = preferences.getString(
            key(id, "name"), "download_file"
        ) ?: "download_file"

        val task = DownloadTask(
            id = id,
            url = url,
            fileName = fileName,
            userAgent = preferences.getString(
                key(id, "user_agent"), ""
            ) ?: "",
            cookie = null,
            mimeType = preferences.getString(
                key(id, "mime_type"), null
            )
        )

        task.downloaded = preferences.getLong(
            key(id, "downloaded"), 0L
        )

        task.total = preferences.getLong(
            key(id, "total"), -1L
        )

        task.status = preferences.getString(
            key(id, "status"), "Paused"
        ) ?: "Paused"

        task.savedUri = preferences.getString(
            key(id, "uri"), null
        )

        task.savedPath = preferences.getString(
            key(id, "path"), null
        )

        tasks[id] = task

        return task
    }

    private fun downloadFile(task: DownloadTask) {

        var connection: HttpURLConnection? = null

        try {

            val file = partialFile(task)
            file.parentFile?.mkdirs()

            var offset = if (file.exists()) {
                file.length()
            } else {
                0L
            }

            connection = URL(task.url).openConnection()
                as HttpURLConnection

            task.connection = connection

            connection.connectTimeout = 20000
            connection.readTimeout = 3000
            connection.instanceFollowRedirects = true
            connection.requestMethod = "GET"

            if (task.userAgent.isNotBlank()) {
                connection.setRequestProperty(
                    "User-Agent",
                    task.userAgent
                )
            }

            if (!task.cookie.isNullOrBlank()) {
                connection.setRequestProperty(
                    "Cookie",
                    task.cookie
                )
            }

            if (offset > 0) {
                connection.setRequestProperty(
                    "Range",
                    "bytes=$offset-"
                )
            }

            connection.connect()

            val response = connection.responseCode

            if (response !in 200..299) {
                throw Exception("Server Error: $response")
            }

            val append = offset > 0 && response == 206

            if (!append && offset > 0) {
                offset = 0L
                file.delete()
            }

            val contentLength = connection.contentLengthLong

            task.total = if (append) {
                val range = connection.getHeaderField(
                    "Content-Range"
                )

                val totalFromRange = range
                    ?.substringAfterLast("/")
                    ?.toLongOrNull()

                totalFromRange ?: (offset + contentLength)
            } else {
                contentLength
            }

            task.downloaded = offset
            task.status = "Running"

            sendProgress(task)

            val input = connection.inputStream
            task.inputStream = input

            input.use { stream ->

                FileOutputStream(file, append).use { output ->

                    val buffer = ByteArray(16 * 1024)

                    while (true) {

                        if (task.paused || task.cancelled) {
                            break
                        }

                        val count = stream.read(buffer)

                        if (count == -1) break

                        output.write(buffer, 0, count)

                        task.downloaded += count

                        sendProgress(task)
                    }
                }
            }

            when {

                task.cancelled -> {
                    file.delete()
                    task.status = "Cancelled"
                }

                task.paused -> {
                    task.status = "Paused"
                }

                else -> {
                    val savedFile = saveToDownloads(
                        task,
                        file
                    )

                    task.savedUri = savedFile.uri
                    task.savedPath = savedFile.path
                    task.status = "Completed"
                }
            }

        } catch (e: Exception) {

            when {

                task.cancelled -> {
                    task.status = "Cancelled"
                    partialFile(task).delete()
                }

                task.paused -> {
                    task.status = "Paused"
                }

                else -> {
                    task.status = "Failed"
                }
            }

        } finally {

            connection?.disconnect()

            task.connection = null
            task.inputStream = null
            task.thread = null

            sendProgress(task)

            updateNotification(
                "${task.fileName}: ${task.status}"
            )
        }
    }

    private fun partialFile(task: DownloadTask): File {

        val directory = File(
            filesDir,
            "av_download_parts"
        )

        return File(
            directory,
            "${task.id}.part"
        )
    }

    private fun saveToDownloads(
        task: DownloadTask,
        sourceFile: File
    ): SavedFile {

        val extension = task.fileName
            .substringAfterLast(".", "")
            .lowercase()

        val folder = when (extension) {

            "mp4", "mkv", "webm", "3gp", "avi", "mov" ->
                "AV Downloader/AV Downloader Video"

            "mp3", "m4a", "aac", "wav",
            "flac", "ogg", "opus" ->
                "AV Downloader/AV Downloader Audio"

            else ->
                "AV Downloader/AV Downloader Other"
        }

        val mime = task.mimeType
            ?: MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(extension)
            ?: "application/octet-stream"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {

            val values = ContentValues().apply {
                put(
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    task.fileName
                )
                put(
                    MediaStore.MediaColumns.MIME_TYPE,
                    mime
                )
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DOWNLOADS}/$folder"
                )
                put(
                    MediaStore.MediaColumns.IS_PENDING,
                    1
                )
            }

            val uri = contentResolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                values
            ) ?: throw Exception("File save नहीं हो सकी")

            try {

                contentResolver.openOutputStream(uri)?.use { output ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(output)
                    }
                } ?: throw Exception("File write नहीं हो सकी")

                val completedValues = ContentValues().apply {
                    put(
                        MediaStore.MediaColumns.IS_PENDING,
                        0
                    )
                }

                val updated = contentResolver.update(
                    uri,
                    completedValues,
                    null,
                    null
                )

                if (updated <= 0) {
                    throw Exception("File publish नहीं हो सकी")
                }

                sourceFile.delete()

                return SavedFile(
                    uri = uri.toString()
                )

            } catch (e: Exception) {

                contentResolver.delete(uri, null, null)
                throw e
            }

        } else {

            val directory = File(
                Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS
                ),
                folder
            )

            directory.mkdirs()

            val destination = File(
                directory,
                task.fileName
            )

            sourceFile.copyTo(
                destination,
                overwrite = true
            )

            sourceFile.delete()

            return SavedFile(
                path = destination.absolutePath
            )
        }
    }

    private fun saveTaskRecord(task: DownloadTask) {

        prefs().edit()
            .putString(key(task.id, "name"), task.fileName)
            .putString(key(task.id, "url"), task.url)
            .putString(key(task.id, "user_agent"), task.userAgent)
            .putString(key(task.id, "mime_type"), task.mimeType)
            .putLong(key(task.id, "downloaded"), task.downloaded)
            .putLong(key(task.id, "total"), task.total)
            .putString(key(task.id, "status"), task.status)
            .apply()
    }

    private fun sendProgress(task: DownloadTask) {

        val editor = prefs().edit()
            .putString(key(task.id, "name"), task.fileName)
            .putLong(key(task.id, "downloaded"), task.downloaded)
            .putLong(key(task.id, "total"), task.total)
            .putString(key(task.id, "status"), task.status)
            .putString(key(task.id, "url"), task.url)
            .putString(key(task.id, "user_agent"), task.userAgent)
            .putString(key(task.id, "mime_type"), task.mimeType)

        if (task.savedUri != null) {
            editor.putString(
                key(task.id, "uri"),
                task.savedUri
            )
        }

        if (task.savedPath != null) {
            editor.putString(
                key(task.id, "path"),
                task.savedPath
            )
        }

        editor.apply()

        val intent = Intent(ACTION_PROGRESS).apply {
            setPackage(packageName)

            putExtra("id", task.id)
            putExtra("file_name", task.fileName)
            putExtra("downloaded", task.downloaded)
            putExtra("total", task.total)
            putExtra("status", task.status)
            putExtra("uri", task.savedUri)
            putExtra("path", task.savedPath)
        }

        sendBroadcast(intent)
    }

    private fun createNotificationChannel() {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            val channel = NotificationChannel(
                CHANNEL_ID,
                "AV Downloader",
                NotificationManager.IMPORTANCE_LOW
            )

            val manager = getSystemService(
                NotificationManager::class.java
            )

            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(
        message: String
    ): Notification {

        return NotificationCompat.Builder(
            this,
            CHANNEL_ID
        )
            .setSmallIcon(
                android.R.drawable.stat_sys_download
            )
            .setContentTitle("AV Downloader")
            .setContentText(message)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(message: String) {

        val manager = getSystemService(
            NotificationManager::class.java
        )

        manager.notify(
            NOTIFICATION_ID,
            createNotification(message)
        )
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
}
