
package com.avdownloader.app

import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.content.BroadcastReceiver
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.widget.*
import android.content.Intent
import android.app.DownloadManager
import android.app.AlertDialog
import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import android.net.Uri
import android.webkit.MimeTypeMap
import android.media.MediaScannerConnection
import java.io.File

class MainActivity : AppCompatActivity() {

    private var currentDownloadCategory: String? = null
    private var currentDownloadFilter = "All Downloads"
    private var receiverRegistered = false

    private val displayedStatuses = mutableMapOf<String, String>()
    private val downloadInfoViews = mutableMapOf<String, TextView>()
    private val downloadProgressBars = mutableMapOf<String, ProgressBar>()

    private val blue = Color.rgb(22, 139, 255)
    private val black = Color.rgb(10, 10, 14)
    private val white = Color.WHITE
    private val grey = Color.LTGRAY

    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var bottom: LinearLayout

    private var selectedTab = "Home"

    private fun matchesDownloadFilter(status: String): Boolean {
        return when (currentDownloadFilter) {
            "All Downloads" -> true
            "In Progress" -> status == "Running" ||
                    status == "Paused" ||
                    status == "Pending"
            "Completed" -> status == "Completed"
            "Failed" -> status == "Failed"
            else -> true
        }
    }

    // Download Service से आने वाला Live Progress
    private val downloadProgressReceiver = object : BroadcastReceiver() {

        override fun onReceive(context: Context?, intent: Intent?) {

            val category = currentDownloadCategory ?: return

            val id = intent?.getStringExtra("id") ?: return
            val status = intent.getStringExtra("status") ?: return
            val fileName = intent.getStringExtra("file_name") ?: return

            val downloaded = intent.getLongExtra("downloaded", 0L)
            val total = intent.getLongExtra("total", -1L)

            val oldStatus = displayedStatuses[id]

            if (oldStatus == null) {

                val fileCategory = getFileCategory(fileName)

                if (category == "All Downloads" ||
                    fileCategory == category
                ) {
                    showDownloadCategory(category)
                }

                return
            }

            if (oldStatus != status) {
                showDownloadCategory(category)
                return
            }

            val progress = if (total > 0) {
                (downloaded * 100 / total).toInt().coerceIn(0, 100)
            } else {
                0
            }

            val sizeText = formatDownloadSize(downloaded, total)

            val statusText = getStatusText(status)

            downloadInfoViews[id]?.text =
                "$fileName\n\n$statusText\n\n$progress%  •  $sizeText"

            downloadProgressBars[id]?.apply {
                this.progress = progress
                isIndeterminate = total <= 0
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = black
        window.navigationBarColor = black

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(black)
        }

        scroll = ScrollView(this)

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(20))
        }

        scroll.addView(content)

        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        createBottomNavigation()
        setContentView(root)

        val initialTab = intent.getStringExtra("open_tab") ?: "Home"
        showTab(initialTab)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)

        val tab = intent.getStringExtra("open_tab") ?: "Home"
        showTab(tab)
    }

    override fun onStart() {
        super.onStart()

        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                downloadProgressReceiver,
                IntentFilter(DownloadService.ACTION_PROGRESS),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )

            receiverRegistered = true
        }
    }

    override fun onStop() {
        if (receiverRegistered) {
            unregisterReceiver(downloadProgressReceiver)
            receiverRegistered = false
        }

        super.onStop()
    }

    private fun openBrowser() {
        val intent = Intent(
            this,
            BrowserActivity::class.java
        )

        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        startActivity(intent)
    }

    // Bottom Navigation
    private fun createBottomNavigation() {

        bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(6))
            setBackgroundColor(Color.rgb(20, 20, 26))
        }

        root.addView(
            bottom,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(65)
            )
        )

        updateNavigation()
    }

    private fun updateNavigation() {

        bottom.removeAllViews()

        val navItems = listOf(
            "⌂\nHome",
            "🌐\nBrowser",
            "⬇\nDownloads",
            "▣\nLibrary",
            "♡\nFavorites"
        )

        navItems.forEach { item ->

            val name = item.substringAfter("\n")

            val nav = TextView(this).apply {
                text = item
                textSize = 12f
                gravity = Gravity.CENTER

                setTextColor(
                    if (selectedTab == name) blue else grey
                )

                setOnClickListener {
                    if (name == "Browser") {
                        openBrowser()
                    } else {
                        showTab(name)
                    }
                }
            }

            bottom.addView(
                nav,
                LinearLayout.LayoutParams(
                    0,
                    dp(53),
                    1f
                )
            )
        }
    }

    private fun showTab(tab: String) {

        currentDownloadCategory = null

        selectedTab = tab
        content.removeAllViews()

        when (tab) {
            "Home" -> showHome()
            "Downloads" -> showDownloads()
            "Library" -> showLibrary()
            "Favorites" -> showFavorites()
            else -> showHome()
        }

        updateNavigation()
        scroll.scrollTo(0, 0)
    }

    // Home Screen
    private fun showHome() {

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val logo = TextView(this).apply {
            text = "AV"
            textSize = 27f
            setTypeface(null, Typeface.BOLD)
            setTextColor(blue)
        }

        val appName = TextView(this).apply {
            text = " Downloader"
            textSize = 23f
            setTypeface(null, Typeface.BOLD)
            setTextColor(white)
        }

        val settings = TextView(this).apply {
            text = "⚙"
            textSize = 27f
            setTextColor(white)
            gravity = Gravity.CENTER

            setOnClickListener {
                Toast.makeText(
                    this@MainActivity,
                    "Settings",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        header.addView(logo)
        header.addView(appName)

        header.addView(
            settings,
            LinearLayout.LayoutParams(
                0,
                dp(45),
                1f
            ).apply {
                gravity = Gravity.END
            }
        )

        content.addView(header)
        content.addView(space(20))

        val searchBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(12), 0)
            background = rounded(
                Color.rgb(35, 35, 43),
                14
            )
        }

        val search = EditText(this).apply {
            hint = "Search or paste video link"
            setHintTextColor(grey)
            setTextColor(white)
            textSize = 15f
            setSingleLine(true)
            background = null
            setPadding(dp(5), dp(13), dp(5), dp(13))
        }

        val searchButton = TextView(this).apply {
            text = "⌕"
            textSize = 30f
            setTextColor(blue)
            gravity = Gravity.CENTER
        }

        searchBox.addView(
            search,
            LinearLayout.LayoutParams(0, dp(52), 1f)
        )

        searchBox.addView(searchButton)
        content.addView(searchBox)

        content.addView(space(22))
        addHeading(content, "Quick Access")

        val websites = listOf(
            "🌐 Browser",
            "▶ YouTube",
            "🎵 Music",
            "📁 Files"
        )

        val websiteRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        websites.forEach { item ->

            val chip = TextView(this).apply {
                text = item
                textSize = 13f
                setTextColor(white)
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(13), dp(8), dp(13))
                background = rounded(
                    Color.rgb(35, 35, 45),
                    12
                )

                setOnClickListener {
                    if (item == "🌐 Browser") {
                        openBrowser()
                    } else {
                        Toast.makeText(
                            this@MainActivity,
                            item,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }

            websiteRow.addView(
                chip,
                LinearLayout.LayoutParams(
                    0,
                    dp(48),
                    1f
                ).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
            )
        }

        content.addView(websiteRow)

        content.addView(space(25))
        addHeading(content, "Explore Categories")

        val categories = listOf(
            "🎬 Video",
            "🎵 Music",
            "📥 Downloads"
        )

        val categoryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        categories.forEach { item ->

            val card = TextView(this).apply {
                text = item
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(white)
                gravity = Gravity.CENTER
                background = rounded(
                    Color.rgb(24, 45, 75),
                    12
                )
                setPadding(dp(8), dp(15), dp(8), dp(15))

                setOnClickListener {
                    if (item.contains("Downloads")) {
                        showTab("Downloads")
                    } else {
                        Toast.makeText(
                            this@MainActivity,
                            item,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }

            categoryRow.addView(
                card,
                LinearLayout.LayoutParams(
                    0,
                    dp(65),
                    1f
                ).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
            )
        }

        content.addView(categoryRow)

        content.addView(space(27))
        addHeading(content, "Trending Videos")

        val trending = TextView(this).apply {
            text = "▶\n\nTrending Videos\n\nयहाँ वीडियो के थंबनेल दिखाई देंगे"
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(white)
            background = rounded(
                Color.rgb(30, 30, 38),
                16
            )
            setPadding(dp(15), dp(35), dp(15), dp(35))
        }

        content.addView(
            trending,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(190)
            )
        )

        content.addView(space(25))
        addHeading(content, "Your Favorites")

        val favorites = TextView(this).apply {
            text = "♡  Your favorite videos and music will appear here"
            textSize = 14f
            setTextColor(grey)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(20), dp(10), dp(20))
            background = rounded(
                Color.rgb(30, 30, 38),
                12
            )

            setOnClickListener {
                showTab("Favorites")
            }
        }

        content.addView(favorites)
    }

    // Downloads Main Page
    private fun showDownloads() {

        addPageHeading("Downloads", "⬇")

        val categories = listOf(
            "⬇  All Downloads" to "All Downloads",
            "🎬  Video" to "Video",
            "🎵  Audio" to "Audio",
            "📁  Other Files" to "Other Files"
        )

        categories.forEach { (displayName, category) ->

            val card = TextView(this).apply {
                text = displayName
                textSize = 17f
                setTypeface(null, Typeface.BOLD)
                setTextColor(white)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(18), dp(18), dp(18), dp(18))
                background = rounded(
                    Color.rgb(30, 35, 48),
                    14
                )

                setOnClickListener {
                    showDownloadCategory(category)
                }
            }

            content.addView(
                card,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(75)
                ).apply {
                    setMargins(0, 0, 0, dp(14))
                }
            )
        }
    }

    // Download Category and Filters
    private fun showDownloadCategory(category: String) {

        currentDownloadCategory = category

        displayedStatuses.clear()
        downloadInfoViews.clear()
        downloadProgressBars.clear()

        content.removeAllViews()

        addPageHeading("Downloads  ‹  $category", "⬇")

        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val filters = listOf(
            "All Downloads",
            "In Progress",
            "Completed",
            "Failed"
        )

        filters.forEach { filter ->

            val filterButton = TextView(this).apply {
                text = filter
                textSize = 11f
                gravity = Gravity.CENTER

                setTextColor(
                    if (currentDownloadFilter == filter) blue else white
                )

                setPadding(dp(8), dp(12), dp(8), dp(12))

                background = rounded(
                    if (currentDownloadFilter == filter)
                        Color.rgb(30, 55, 85)
                    else
                        Color.rgb(35, 35, 43),
                    10
                )

                setOnClickListener {
                    currentDownloadFilter = filter
                    showDownloadCategory(category)
                }
            }

            filterRow.addView(
                filterButton,
                LinearLayout.LayoutParams(
                    0,
                    dp(45),
                    1f
                ).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
            )
        }

        content.addView(filterRow)
        content.addView(space(15))

        var foundFiles = 0

        // Custom Download Service Records
        val customPrefs = getSharedPreferences(
            "AV_DOWNLOADER_CUSTOM_DOWNLOADS",
            Context.MODE_PRIVATE
        )

        val customDownloads = customPrefs.all.keys
            .filter {
                it.startsWith("download_") &&
                        it.endsWith("_name")
            }

        customDownloads.forEach { key ->

            val id = key
                .removePrefix("download_")
                .removeSuffix("_name")

            val fileName = customPrefs.getString(key, null)
                ?: return@forEach

            val fileCategory = getFileCategory(fileName)

            if (category != "All Downloads" &&
                fileCategory != category
            ) {
                return@forEach
            }

            val downloaded = customPrefs.getLong(
                "download_${id}_downloaded", 0L
            )

            val total = customPrefs.getLong(
                "download_${id}_total", -1L
            )

            val status = customPrefs.getString(
                "download_${id}_status", "Pending"
            ) ?: "Pending"

            if (!matchesDownloadFilter(status)) {
                return@forEach
            }

            displayedStatuses[id] = status
            foundFiles++

            val progress = if (total > 0) {
                (downloaded * 100 / total).toInt().coerceIn(0, 100)
            } else {
                0
            }

            val sizeText = formatDownloadSize(downloaded, total)
            val statusText = getStatusText(status)

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(16))
                background = rounded(
                    Color.rgb(30, 35, 48),
                    14
                )
            }

            val info = TextView(this).apply {
                text = "$fileName\n\n$statusText\n\n$progress%  •  $sizeText"
                textSize = 15f
                setTextColor(white)
            }

            downloadInfoViews[id] = info
            card.addView(info)

            if (status == "Running" || status == "Paused") {

                val progressBar = ProgressBar(
                    this,
                    null,
                    android.R.attr.progressBarStyleHorizontal
                ).apply {
                    max = 100
                    this.progress = progress
                    isIndeterminate = total <= 0
                }

                card.addView(
                    progressBar,
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(8)
                    ).apply {
                        topMargin = dp(12)
                    }
                )

                downloadProgressBars[id] = progressBar
            }

            val buttonRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }

            if (status == "Running") {
                buttonRow.addView(makeActionButton("Pause") {
                    DownloadController.pause(this@MainActivity, id)
                    showToast("Pause अनुरोध भेज दिया गया")
                })
            }

            if (status == "Paused") {
                buttonRow.addView(makeActionButton("Resume") {
                    DownloadController.resume(this@MainActivity, id)
                    showToast("Resume अनुरोध भेज दिया गया")
                })
            }

            if (status == "Running" || status == "Paused") {
                buttonRow.addView(makeActionButton("Cancel") {
                    DownloadController.cancel(this@MainActivity, id)
                    showToast("Cancel अनुरोध भेज दिया गया")
                })
            }

            if (status == "Failed") {
                buttonRow.addView(makeActionButton("Retry") {
                    DownloadController.resume(this@MainActivity, id)
                    showToast("Retry अनुरोध भेज दिया गया")
                })
            }

            if (status == "Completed") {
                buttonRow.addView(makeActionButton("Open") {
                    openCustomDownload(id, fileName)
                })

                buttonRow.addView(makeActionButton("Share") {
                    shareCustomDownload(id, fileName)
                })
            }

            if (status == "Completed" ||
                status == "Failed" ||
                status == "Cancelled"
            ) {
                buttonRow.addView(makeActionButton("Delete") {
                    confirmDelete(fileName) {
                        deleteCustomDownload(id)
                    }
                })
            }

            if (buttonRow.childCount > 0) {
                card.addView(
                    buttonRow,
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = dp(8)
                    }
                )
            }

            content.addView(
                card,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, 0, 0, dp(12))
                }
            )
        }

        // पुराने Android DownloadManager Records
        val legacyPrefs = getSharedPreferences(
            "AV_DOWNLOADER_DOWNLOADS",
            Context.MODE_PRIVATE
        )

        val legacyDownloads = legacyPrefs.all
            .filterKeys { it.startsWith("download_") }

        val manager = getSystemService(
            Context.DOWNLOAD_SERVICE
        ) as DownloadManager

        legacyDownloads.forEach { (key, value) ->

            val id = key.removePrefix("download_").toLongOrNull()
                ?: return@forEach

            val fileName = value as? String
                ?: return@forEach

            val fileCategory = getFileCategory(fileName)

            if (category != "All Downloads" &&
                fileCategory != category
            ) {
                return@forEach
            }

            val cursor = manager.query(
                DownloadManager.Query().setFilterById(id)
            )

            if (cursor == null) {
                return@forEach
            }

            if (!cursor.moveToFirst()) {
                cursor.close()
                return@forEach
            }

            val statusIndex = cursor.getColumnIndex(
                DownloadManager.COLUMN_STATUS
            )

            val status = if (statusIndex >= 0) {
                cursor.getInt(statusIndex)
            } else {
                -1
            }

            val mappedStatus = when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> "Completed"
                DownloadManager.STATUS_RUNNING -> "Running"
                DownloadManager.STATUS_PENDING -> "Pending"
                DownloadManager.STATUS_PAUSED -> "Paused"
                DownloadManager.STATUS_FAILED -> "Failed"
                else -> "Unknown"
            }

            if (!matchesDownloadFilter(mappedStatus)) {
                cursor.close()
                return@forEach
            }

            val downloadedIndex = cursor.getColumnIndex(
                DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR
            )

            val totalIndex = cursor.getColumnIndex(
                DownloadManager.COLUMN_TOTAL_SIZE_BYTES
            )

            val downloadedBytes = if (downloadedIndex >= 0) {
                cursor.getLong(downloadedIndex)
            } else {
                0L
            }

            val totalBytes = if (totalIndex >= 0) {
                cursor.getLong(totalIndex)
            } else {
                -1L
            }

            cursor.close()

            foundFiles++

            val progressPercent = if (totalBytes > 0) {
                (downloadedBytes * 100 / totalBytes)
                    .toInt()
                    .coerceIn(0, 100)
            } else {
                0
            }

            val sizeText = formatDownloadSize(
                downloadedBytes,
                totalBytes
            )

            val statusText = when (status) {
                DownloadManager.STATUS_SUCCESSFUL ->
                    "डाउनलोड पूरा हुआ"
                DownloadManager.STATUS_RUNNING ->
                    "डाउनलोड जारी है"
                DownloadManager.STATUS_PENDING ->
                    "डाउनलोड प्रतीक्षा में है"
                DownloadManager.STATUS_PAUSED ->
                    "डाउनलोड रुका हुआ है"
                DownloadManager.STATUS_FAILED ->
                    "डाउनलोड असफल हुआ"
                else ->
                    "स्थिति उपलब्ध नहीं"
            }

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(18), dp(16), dp(18))
                background = rounded(
                    Color.rgb(30, 35, 48),
                    14
                )
            }

            val fileInfo = TextView(this).apply {
                text = "$fileName\n\n$statusText\n\n$progressPercent%  •  $sizeText"
                textSize = 15f
                setTextColor(white)
            }

            card.addView(
                fileInfo,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )

            if (status == DownloadManager.STATUS_RUNNING ||
                status == DownloadManager.STATUS_PENDING ||
                status == DownloadManager.STATUS_PAUSED
            ) {
                val progressBar = ProgressBar(
                    this,
                    null,
                    android.R.attr.progressBarStyleHorizontal
                ).apply {
                    max = 100
                    progress = progressPercent
                    isIndeterminate = totalBytes <= 0
                }

                card.addView(
                    progressBar,
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(8)
                    ).apply {
                        topMargin = dp(12)
                    }
                )
            }

            val legacyButtonRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }

            if (status == DownloadManager.STATUS_SUCCESSFUL) {

                legacyButtonRow.addView(
                    makeActionButton("Open") {
                        openLegacyDownload(manager, id, fileName)
                    }
                )

                legacyButtonRow.addView(
                    makeActionButton("Share") {
                        shareLegacyDownload(manager, id, fileName)
                    }
                )
            }

            legacyButtonRow.addView(
                makeActionButton("Delete") {
                    confirmDelete(fileName) {
                        deleteLegacyDownload(manager, id)
                    }
                }
            )

            card.addView(
                legacyButtonRow,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(8)
                }
            )

            content.addView(
                card,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, 0, 0, dp(12))
                }
            )
        }

        if (foundFiles == 0) {

            val message = TextView(this).apply {
                text = "अभी कोई फाइल नहीं है"
                textSize = 16f
                setTextColor(white)
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(40), dp(20), dp(40))
            }

            content.addView(message)
        }
    }

    // File Category
    private fun getFileCategory(fileName: String): String {

        val extension = fileName
            .substringAfterLast(".", "")
            .lowercase()

        return when (extension) {
            "mp4", "mkv", "webm", "3gp", "avi", "mov" ->
                "Video"

            "mp3", "m4a", "aac", "wav",
            "flac", "ogg", "opus" ->
                "Audio"

            else ->
                "Other Files"
        }
    }

    private fun getStatusText(status: String): String {
        return when (status) {
            "Running" -> "डाउनलोड जारी है"
            "Paused" -> "डाउनलोड रुका हुआ है"
            "Completed" -> "डाउनलोड पूरा हुआ"
            "Cancelled" -> "डाउनलोड रद्द किया गया"
            "Failed" -> "डाउनलोड असफल हुआ"
            else -> "प्रतीक्षा में है"
        }
    }

    private fun formatDownloadSize(
        downloaded: Long,
        total: Long
    ): String {

        return if (total > 0) {
            "%.1f MB / %.1f MB".format(
                downloaded / 1048576f,
                total / 1048576f
            )
        } else {
            "%.1f MB / आकार अज्ञात".format(
                downloaded / 1048576f
            )
        }
    }

    private fun makeActionButton(
        title: String,
        action: () -> Unit
    ): Button {

        return Button(this).apply {
            text = title
            setOnClickListener {
                action()
            }
        }
    }

    private fun showToast(message: String) {
        Toast.makeText(
            this,
            message,
            Toast.LENGTH_SHORT
        ).show()
    }

    // Delete Confirmation Dialog
    private fun confirmDelete(
        fileName: String,
        onConfirm: () -> Unit
    ) {

        AlertDialog.Builder(this)
            .setTitle("फाइल हटाएँ?")
            .setMessage(
                "क्या आप इस फाइल को हटाना चाहते हैं?\n\n$fileName"
            )
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                onConfirm()
            }
            .show()
    }

    // Custom Download MIME Type
    private fun getDownloadMimeType(fileName: String): String {

        val extension = fileName
            .substringAfterLast(".", "")
            .lowercase()

        return MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(extension) ?: "*/*"
    }

    // Custom Download URI
    private fun withCustomDownloadUri(
        id: String,
        fileName: String,
        action: (Uri) -> Unit
    ) {

        val prefs = getSharedPreferences(
            "AV_DOWNLOADER_CUSTOM_DOWNLOADS",
            Context.MODE_PRIVATE
        )

        val savedUri = prefs.getString(
            "download_${id}_uri",
            null
        )

        if (!savedUri.isNullOrBlank()) {
            action(Uri.parse(savedUri))
            return
        }

        val savedPath = prefs.getString(
            "download_${id}_path",
            null
        )

        if (!savedPath.isNullOrBlank() &&
            File(savedPath).exists()
        ) {
            MediaScannerConnection.scanFile(
                this,
                arrayOf(savedPath),
                arrayOf(getDownloadMimeType(fileName))
            ) { _, scannedUri ->

                runOnUiThread {
                    if (scannedUri != null) {
                        action(scannedUri)
                    } else {
                        showToast("फाइल नहीं मिल सकी")
                    }
                }
            }

            return
        }

        showToast("फाइल उपलब्ध नहीं है")
    }

    // Custom Download Open
    private fun openCustomDownload(
        id: String,
        fileName: String
    ) {

        withCustomDownloadUri(id, fileName) { uri ->

            try {
                val mimeType = contentResolver.getType(uri)
                    ?: getDownloadMimeType(fileName)

                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                startActivity(intent)

            } catch (e: Exception) {
                showToast("इस फाइल को खोलने वाला ऐप नहीं मिला")
            }
        }
    }

    // Custom Download Share
    private fun shareCustomDownload(
        id: String,
        fileName: String
    ) {

        withCustomDownloadUri(id, fileName) { uri ->

            try {
                val mimeType = contentResolver.getType(uri)
                    ?: getDownloadMimeType(fileName)

                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                startActivity(
                    Intent.createChooser(intent, "फाइल शेयर करें")
                )

            } catch (e: Exception) {
                showToast("फाइल शेयर नहीं हो सकी")
            }
        }
    }

    // Custom Download Delete
    private fun deleteCustomDownload(id: String) {

        val prefs = getSharedPreferences(
            "AV_DOWNLOADER_CUSTOM_DOWNLOADS",
            Context.MODE_PRIVATE
        )

        val uriString = prefs.getString(
            "download_${id}_uri",
            null
        )

        val path = prefs.getString(
            "download_${id}_path",
            null
        )

        try {

            if (!uriString.isNullOrBlank()) {
                contentResolver.delete(
                    Uri.parse(uriString),
                    null,
                    null
                )
            }

            if (!path.isNullOrBlank()) {
                File(path).delete()
            }

            // अधूरी डाउनलोड फाइल भी हटाएँ
            File(
                filesDir,
                "av_download_parts/$id.part"
            ).delete()

            val editor = prefs.edit()

            listOf(
                "name",
                "downloaded",
                "total",
                "status",
                "url",
                "user_agent",
                "mime_type",
                "uri",
                "path"
            ).forEach { suffix ->
                editor.remove("download_${id}_$suffix")
            }

            editor.apply()

            showDownloadCategory(
                currentDownloadCategory ?: "All Downloads"
            )

            showToast("डाउनलोड हटाया गया")

        } catch (e: Exception) {
            showToast("फाइल हटाने में समस्या हुई")
        }
    }

    // Legacy DownloadManager Open
    private fun openLegacyDownload(
        manager: DownloadManager,
        id: Long,
        fileName: String
    ) {

        try {
            val uri = manager.getUriForDownloadedFile(id)

            if (uri == null) {
                showToast("फाइल उपलब्ध नहीं है")
                return
            }

            val mimeType = getDownloadMimeType(fileName)

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            startActivity(intent)

        } catch (e: Exception) {
            showToast("इस फाइल को खोलने वाला ऐप नहीं मिला")
        }
    }

    // Legacy DownloadManager Share
    private fun shareLegacyDownload(
        manager: DownloadManager,
        id: Long,
        fileName: String
    ) {

        try {
            val uri = manager.getUriForDownloadedFile(id)

            if (uri == null) {
                showToast("फाइल उपलब्ध नहीं है")
                return
            }

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = getDownloadMimeType(fileName)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            startActivity(
                Intent.createChooser(intent, "फाइल शेयर करें")
            )

        } catch (e: Exception) {
            showToast("फाइल शेयर नहीं हो सकी")
        }
    }

    // Legacy DownloadManager Delete
    private fun deleteLegacyDownload(
        manager: DownloadManager,
        id: Long
    ) {

        try {
            manager.remove(id)

            getSharedPreferences(
                "AV_DOWNLOADER_DOWNLOADS",
                Context.MODE_PRIVATE
            ).edit()
                .remove("download_$id")
                .apply()

            showDownloadCategory(
                currentDownloadCategory ?: "All Downloads"
            )

            showToast("डाउनलोड हटाया गया")

        } catch (e: Exception) {
            showToast("डाउनलोड हटाने में समस्या हुई")
        }
    }

    // Library
    private fun showLibrary() {
        addPageHeading("Library", "▣")
        addPlaceholder(
            "आपकी Video, Music और Other Files यहाँ मिलेंगी।"
        )
    }

    // Favorites
    private fun showFavorites() {
        addPageHeading("Favorites", "♡")
        addPlaceholder(
            "आपके पसंदीदा वीडियो और ऑडियो यहाँ दिखाई देंगे।"
        )
    }

    private fun addPageHeading(
        title: String,
        symbol: String
    ) {

        val heading = TextView(this).apply {
            text = "$symbol  $title"
            textSize = 25f
            setTypeface(null, Typeface.BOLD)
            setTextColor(white)
        }

        content.addView(heading)
        content.addView(space(20))
    }

    private fun addPlaceholder(message: String) {

        val box = TextView(this).apply {
            text = message
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(grey)
            setPadding(dp(15), dp(35), dp(15), dp(35))
            background = rounded(
                Color.rgb(30, 30, 38),
                16
            )
        }

        content.addView(
            box,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(160)
            )
        )
    }

    private fun addHeading(
        parent: LinearLayout,
        text: String
    ) {

        val heading = TextView(this).apply {
            this.text = text
            textSize = 19f
            setTypeface(null, Typeface.BOLD)
            setTextColor(white)
        }

        parent.addView(heading)
        parent.addView(space(12))
    }

    private fun space(height: Int): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                1,
                dp(height)
            )
        }
    }

    private fun rounded(
        color: Int,
        radius: Int
    ): GradientDrawable {

        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }
    }

    private fun dp(value: Int): Int {
        return (
                value * resources.displayMetrics.density
                ).toInt()
    }
}
