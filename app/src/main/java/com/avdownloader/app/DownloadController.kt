package com.avdownloader.app

import android.content.Context
import android.content.Intent

object DownloadController {

    const val ACTION_START = "com.avdownloader.app.START_DOWNLOAD"
    const val ACTION_PAUSE = "com.avdownloader.app.PAUSE_DOWNLOAD"
    const val ACTION_RESUME = "com.avdownloader.app.RESUME_DOWNLOAD"
    const val ACTION_CANCEL = "com.avdownloader.app.CANCEL_DOWNLOAD"

    const val EXTRA_ID = "download_id"
    const val EXTRA_URL = "download_url"
    const val EXTRA_FILE_NAME = "file_name"
    const val EXTRA_USER_AGENT = "user_agent"
    const val EXTRA_COOKIE = "cookie"
    const val EXTRA_MIME_TYPE = "mime_type"

    fun start(
        context: Context,
        id: String,
        url: String,
        fileName: String,
        userAgent: String,
        cookie: String?,
        mimeType: String?
    ) {
        val intent = Intent(context, DownloadService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_ID, id)
            putExtra(EXTRA_URL, url)
            putExtra(EXTRA_FILE_NAME, fileName)
            putExtra(EXTRA_USER_AGENT, userAgent)
            putExtra(EXTRA_COOKIE, cookie)
            putExtra(EXTRA_MIME_TYPE, mimeType)
        }

        context.startForegroundService(intent)
    }

    fun pause(context: Context, id: String) {
        sendAction(context, ACTION_PAUSE, id)
    }

    fun resume(context: Context, id: String) {
        sendAction(context, ACTION_RESUME, id)
    }

    fun cancel(context: Context, id: String) {
        sendAction(context, ACTION_CANCEL, id)
    }

    private fun sendAction(
        context: Context,
        action: String,
        id: String
    ) {
        val intent = Intent(context, DownloadService::class.java).apply {
            this.action = action
            putExtra(EXTRA_ID, id)
        }

        context.startForegroundService(intent)
    }
}
