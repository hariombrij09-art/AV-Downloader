package com.avdownloader.app

data class DownloadItem(
    val id: Long,
    val fileName: String,
    val filePath: String,
    val fileType: String,
    val fileSize: Long = 0L,
    val progress: Int = 0,
    val status: String = "Completed"
)
