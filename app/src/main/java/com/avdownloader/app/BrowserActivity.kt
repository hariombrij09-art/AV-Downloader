package com.avdownloader.app

import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import android.app.DownloadManager
import android.content.Context
import android.os.Environment
import android.webkit.URLUtil
import android.widget.Toast

class BrowserActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var addressBar: EditText

    private val blue = Color.rgb(22, 139, 255)
    private val black = Color.rgb(10, 10, 14)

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

        // WebView
        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(
                    view: WebView?,
                    url: String?,
                    favicon: android.graphics.Bitmap?
                ) {
                    super.onPageStarted(view, url, favicon)
                    addressBar.setText(url ?: "")
                }

                override fun onPageFinished(
                    view: WebView?,
                    url: String?
                ) {
                    super.onPageFinished(view, url)
                    addressBar.setText(url ?: "")
                }
            }

            webChromeClient = WebChromeClient()
            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->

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
                    android.net.Uri.parse(url)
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
        }

        root.addView(
            webView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        // Navigation Bar
        val navigation = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
            setBackgroundColor(Color.rgb(22, 22, 29))
        }

        val buttons = listOf(
            "←" to { if (webView.canGoBack()) webView.goBack() },
            "→" to { if (webView.canGoForward()) webView.goForward() },
            "↻" to { webView.reload() },
            "⌂" to { webView.loadUrl("https://www.google.com") }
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
                LinearLayout.LayoutParams(0, dp(48), 1f)
            )
        }

        root.addView(navigation)

        setContentView(root)

        webView.loadUrl("https://www.google.com")
    }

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
            webView.loadUrl(address)
        }
    }

    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}
