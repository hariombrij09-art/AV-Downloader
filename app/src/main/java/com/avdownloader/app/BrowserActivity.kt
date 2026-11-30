
package com.avdownloader.app

import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.os.Environment
import android.webkit.URLUtil
import android.widget.FrameLayout

class BrowserActivity : AppCompatActivity() {

    private lateinit var addressBar: EditText
    private lateinit var webContainer: FrameLayout
    private lateinit var tabCounter: TextView

    private val blue = Color.rgb(22, 139, 255)
    private val black = Color.rgb(10, 10, 14)

    private class BrowserTab(
        val webView: WebView,
        var title: String = "New Tab",
        var url: String = "https://www.google.com"
    )

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabIndex = 0

    private val activeTab: BrowserTab?
        get() = tabs.getOrNull(activeTabIndex)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = black
        window.navigationBarColor = black

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(black)
        }

        // Address Bar
        val addressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

        addressBar = EditText(this).apply {
            hint = "Search or enter website URL"
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(12), 0, dp(12), 0)
            setBackgroundColor(Color.rgb(38, 38, 48))
            imeOptions = EditorInfo.IME_ACTION_GO

            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    loadAddress()
                    true
                } else {
                    false
                }
            }
        }

        val go = TextView(this).apply {
            text = "GO"
            textSize = 15f
            setTextColor(blue)
            gravity = Gravity.CENTER
            setPadding(dp(12), 0, dp(8), 0)
            setOnClickListener { loadAddress() }
        }

        addressRow.addView(
            addressBar,
            LinearLayout.LayoutParams(0, dp(48), 1f)
        )
        addressRow.addView(go)
        root.addView(addressRow)

        // Tabs Bar
        val tabsBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setBackgroundColor(Color.rgb(25, 25, 33))
        }

        val newTabButton = TextView(this).apply {
            text = "＋"
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(blue)
            setOnClickListener {
                createNewTab()
            }
        }

        tabsBar.addView(
            newTabButton,
            LinearLayout.LayoutParams(dp(55), dp(42))
        )

        tabCounter = TextView(this).apply {
            text = "1"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(
                Color.rgb(48, 48, 58),
                10
            )
            setOnClickListener {
                showTabsList()
            }
        }

        tabsBar.addView(
            tabCounter,
            LinearLayout.LayoutParams(dp(42), dp(36))
        )

        val tabsLabel = TextView(this).apply {
            text = "  Open Tabs"
            textSize = 13f
            setTextColor(Color.LTGRAY)
        }

        tabsBar.addView(tabsLabel)
        root.addView(tabsBar)

        // WebView Container
        webContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.WHITE)
        }

        root.addView(
            webContainer,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        // Browser Controls
        val navigation = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(5), 0, dp(5))
            setBackgroundColor(Color.rgb(22, 22, 29))
        }

        val buttons = listOf(
            "←" to {
                activeTab?.webView?.let {
                    if (it.canGoBack()) it.goBack()
                }
            },
            "→" to {
                activeTab?.webView?.let {
                    if (it.canGoForward()) it.goForward()
                }
            },
            "↻" to {
                activeTab?.webView?.reload()
            },
            "⌂" to {
                activeTab?.webView?.loadUrl(
                    "https://www.google.com"
                )
            }
        )

        buttons.forEach { (label, action) ->

            val button = TextView(this).apply {
                text = label
                textSize = 25f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setOnClickListener { action() }
            }

            navigation.addView(
                button,
                LinearLayout.LayoutParams(0, dp(45), 1f)
            )
        }

        root.addView(navigation)

        // App Bottom Navigation
        val appNavigation = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(4))
            setBackgroundColor(Color.rgb(20, 20, 26))
        }

        val navItems = listOf(
            "⌂\nHome",
            "🌐\nBrowser",
            "⬇\nDownloads",
            "▣\nLibrary",
            "♡\nFavorites"
        )

        navItems.forEach { item ->

            val name = item.substringAfter("\n")

            val tab = TextView(this).apply {
                text = item
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(
                    if (name == "Browser") blue else Color.LTGRAY
                )

                setOnClickListener {
                    if (name != "Browser") {
                        openMainTab(name)
                    }
                }
            }

            appNavigation.addView(
                tab,
                LinearLayout.LayoutParams(
                    0,
                    dp(52),
                    1f
                )
            )
        }

        root.addView(appNavigation)

        setContentView(root)

        // पहला टैब
        createNewTab()
    }

    // नया टैब बनाना
    private fun createNewTab() {

        val webView = WebView(this)

        val tab = BrowserTab(webView)

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.loadsImagesAutomatically = true

        webView.webViewClient = object : WebViewClient() {

            override fun onPageStarted(
                view: WebView?,
                url: String?,
                favicon: android.graphics.Bitmap?
            ) {
                super.onPageStarted(view, url, favicon)

                if (tabs.getOrNull(activeTabIndex) === tab) {
                    addressBar.setText(url ?: "")
                }

                if (url != null) {
                    tab.url = url
                }
            }

            override fun onPageFinished(
                view: WebView?,
                url: String?
            ) {
                super.onPageFinished(view, url)

                if (url != null) {
                    tab.url = url

                    if (tabs.getOrNull(activeTabIndex) === tab) {
                        addressBar.setText(url)
                    }
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {

            override fun onReceivedTitle(
                view: WebView?,
                title: String?
            ) {
                super.onReceivedTitle(view, title)

                if (!title.isNullOrBlank()) {
                    tab.title = title
                }
            }
        }

        // Download Listener
        webView.setDownloadListener {
            url, userAgent, contentDisposition, mimeType, _ ->

            if (!url.startsWith("https://") &&
                !url.startsWith("http://")) {

                Toast.makeText(
                    this@BrowserActivity,
                    "यह Download Link समर्थित नहीं है",
                    Toast.LENGTH_SHORT
                ).show()

                return@setDownloadListener
            }

            val fileName = URLUtil.guessFileName(
                url,
                contentDisposition,
                mimeType
            )

            val request = DownloadManager.Request(
                Uri.parse(url)
            )

            request.setTitle(fileName)
            request.setDescription("AV Downloader")
            request.setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )

            request.setDestinationInExternalPublicDir(
                Environment.DIRECTORY_DOWNLOADS,
                "AV Downloader/$fileName"
            )

            if (userAgent != null) {
                request.addRequestHeader("User-Agent", userAgent)
            }

            val manager = getSystemService(
                Context.DOWNLOAD_SERVICE
            ) as DownloadManager

            manager.enqueue(request)

            Toast.makeText(
                this@BrowserActivity,
                "Download शुरू हो गया",
                Toast.LENGTH_SHORT
            ).show()
        }

        tabs.add(tab)
        activeTabIndex = tabs.lastIndex

        showActiveTab()

        webView.loadUrl("https://www.google.com")
    }

    // सक्रिय टैब दिखाना
    private fun showActiveTab() {

        val tab = activeTab ?: return

        (tab.webView.parent as? ViewGroup)?.removeView(tab.webView)

        webContainer.removeAllViews()

        webContainer.addView(
            tab.webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        addressBar.setText(tab.url)

        updateTabCounter()
    }

    // टैब की संख्या अपडेट करना
    private fun updateTabCounter() {
        tabCounter.text = tabs.size.toString()
    }

    
// सभी टैब की Preview सूची
private fun showTabsList() {

    if (tabs.isEmpty()) return

    val dialog = AlertDialog.Builder(this)
        .setTitle("Open Tabs (${tabs.size})")
        .create()

    val list = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
    }

    val scroll = ScrollView(this)
    scroll.addView(list)

    tabs.toList().forEach { tab ->

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = rounded(
                if (tab === activeTab) {
                    Color.rgb(42, 65, 90)
                } else {
                    Color.rgb(35, 35, 43)
                },
                10
            )
        }

        // Webpage Preview
        val preview = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.rgb(55, 55, 65))
        }

        try {
            val webView = tab.webView

            if (webView.width > 0 && webView.height > 0) {

                val bitmap = android.graphics.Bitmap.createBitmap(
                    240,
                    150,
                    android.graphics.Bitmap.Config.ARGB_8888
                )

                val canvas = android.graphics.Canvas(bitmap)

                canvas.scale(
                    240f / webView.width,
                    150f / webView.height
                )

                webView.draw(canvas)

                preview.setImageBitmap(bitmap)
            }
        } catch (_: Exception) {
        }

        row.addView(
            preview,
            LinearLayout.LayoutParams(
                dp(105),
                dp(70)
            )
        )

        // Tab का नाम और URL
        val details = TextView(this).apply {
            text = "${tab.title}\n${tab.url}"
            textSize = 11f
            setTextColor(Color.WHITE)
            maxLines = 3
            setPadding(dp(10), 0, dp(4), 0)
        }

        row.addView(
            details,
            LinearLayout.LayoutParams(
                0,
                dp(70),
                1f
            )
        )

        // Tab बंद करने का बटन
        val close = TextView(this).apply {
            text = "×"
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(Color.RED)

            setOnClickListener {
                val index = tabs.indexOf(tab)
                closeTab(index)
                dialog.dismiss()
            }
        }

        row.addView(
            close,
            LinearLayout.LayoutParams(
                dp(40),
                dp(50)
            )
        )

        // टैब पर क्लिक करके उसे खोलें
        row.setOnClickListener {

            val index = tabs.indexOf(tab)

            if (index >= 0) {
                activeTabIndex = index
                showActiveTab()
            }

            dialog.dismiss()
        }

        list.addView(
            row,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(86)
            )
        )

        val divider = View(this).apply {
            setBackgroundColor(Color.DKGRAY)
        }

        list.addView(
            divider,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(1)
            )
        )
    }

    dialog.setView(scroll)
    dialog.show()
}

    // टैब बंद करना
    private fun closeTab(index: Int) {

        if (index !in tabs.indices) return

        val closingTab = tabs[index]

        webContainer.removeView(closingTab.webView)

        closingTab.webView.stopLoading()
        closingTab.webView.removeAllViews()
        closingTab.webView.destroy()

        tabs.removeAt(index)

        if (tabs.isEmpty()) {
            createNewTab()
            return
        }

        if (index < activeTabIndex) {
            activeTabIndex--
        } else if (index == activeTabIndex) {
            activeTabIndex = minOf(index, tabs.lastIndex)
        }

        showActiveTab()
    }

    // Browser से MainActivity पर जाना
    private fun openMainTab(tab: String) {

        val intent = Intent(
            this,
            MainActivity::class.java
        )

        intent.putExtra("open_tab", tab)
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)

        startActivity(intent)
    }

    // Address Bar से वेबसाइट खोलना
    private fun loadAddress() {

        var address = addressBar.text.toString().trim()

        if (address.isEmpty()) return

        if (!address.contains("://")) {
            address = if (
                address.contains(".") &&
                !address.contains(" ")
            ) {
                "https://$address"
            } else {
                "https://www.google.com/search?q=" +
                    Uri.encode(address)
            }
        }

        if (address.startsWith("https://") ||
            address.startsWith("http://")) {

            activeTab?.let {
                it.url = address
                it.webView.loadUrl(address)
            }
        }
    }

    override fun onBackPressed() {

        val currentWebView = activeTab?.webView

        if (currentWebView != null &&
            currentWebView.canGoBack()) {

            currentWebView.goBack()

        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        super.onDestroy()

        if (isFinishing) {
            tabs.forEach {
                it.webView.stopLoading()
                it.webView.removeAllViews()
                it.webView.destroy()
            }

            tabs.clear()
        }
    }

    private fun rounded(
        color: Int,
        radius: Int
    ): android.graphics.drawable.GradientDrawable {

        return android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}
