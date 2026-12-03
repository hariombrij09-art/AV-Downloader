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
    }

    private val tasks = ConcurrentHashMap<String, DownloadTask>()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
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

                val task = DownloadTask(
                    id = id,
                    url = intent.getStringExtra(
                        DownloadController.EXTRA_URL
                    ) ?: return START_NOT_STICKY,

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
                updateNotification("नई डाउनलोड ID: $id")
                startDownload(task)
            }

            DownloadController.ACTION_PAUSE -> {

                updateNotification(
                    "Pause अनुरोध मिला: $id"
                )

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

        task.thread = Thread {
            downloadFile(task)
        }.also {
            it.start()
        }
    }

    private fun pauseDownload(id: String) {

        val task = tasks[id] ?: return

        if (task.status != "Running") return

        task.paused = true

        try {
            task.connection?.disconnect()
        } catch (e: Exception) {
            // Connection बंद करने में त्रुटि सुरक्षित रूप से संभालें
        }

        updateNotification(
            "डाउनलोड रोका जा रहा है: ${task.fileName}"
        )
    }
    
    private fun resumeDownload(id: String) {

        val task = tasks[id] ?: return

        if (task.status != "Paused") return

        startDownload(task)
    }

    private fun cancelDownload(id: String) {

    val task = tasks[id] ?: return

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

            input.use { input ->

                FileOutputStream(file, append).use { output ->

                    val buffer = ByteArray(16 * 1024)

                    while (true) {

                        if (task.paused || task.cancelled) {
                            break
                        }

                        val count = input.read(buffer)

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
                    saveToDownloads(task, file)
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
    ) {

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

            contentResolver.update(
                uri,
                completedValues,
                null,
                null
            )

        } else {

            val directory = File(
                Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS
                ),
                folder
            )

            directory.mkdirs()

            sourceFile.copyTo(
                File(directory, task.fileName),
                overwrite = true
            )
        }

        sourceFile.delete()
    }

    private fun sendProgress(task: DownloadTask) {

    // डाउनलोड की जानकारी सुरक्षित रखना
    val prefs = getSharedPreferences(
        "AV_DOWNLOADER_CUSTOM_DOWNLOADS",
        MODE_PRIVATE
    )

    prefs.edit()
        .putString("download_${task.id}_name", task.fileName)
        .putLong("download_${task.id}_downloaded", task.downloaded)
        .putLong("download_${task.id}_total", task.total)
        .putString("download_${task.id}_status", task.status)
        .apply()

    // MainActivity को अपडेट की सूचना देना
    val intent = Intent(ACTION_PROGRESS).apply {
        setPackage(packageName)

        putExtra("id", task.id)
        putExtra("file_name", task.fileName)
        putExtra("downloaded", task.downloaded)
        putExtra("total", task.total)
        putExtra("status", task.status)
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
