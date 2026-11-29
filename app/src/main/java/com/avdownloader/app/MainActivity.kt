package com.avdownloader.app

import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val blue = Color.rgb(22, 139, 255)
    private val black = Color.rgb(10, 10, 14)
    private val white = Color.WHITE
    private val grey = Color.LTGRAY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = black
        window.navigationBarColor = black

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(black)
        }

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(20))
        }

        // Header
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
        }

        header.addView(logo)
        header.addView(appName)
        header.addView(
            settings,
            LinearLayout.LayoutParams(
                0, dp(45), 1f
            ).apply {
                gravity = Gravity.END
            }
        )

        content.addView(header)
        content.addView(space(20))

        // Search Bar
        val searchBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(12), 0)
            background = rounded(Color.rgb(35, 35, 43), 14)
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

        // Quick Websites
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
                setPadding(dp(12), dp(13), dp(12), dp(13))
                background = rounded(
                    Color.rgb(35, 35, 45), 12
                )
                setOnClickListener {
                    if (item == "🌐 Browser") {
                        startActivity(
                            android.content.Intent(
                                this@MainActivity,
                                BrowserActivity::class.java
                            )
                        )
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
                    0, dp(48), 1f
                ).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
            )
        }

        content.addView(websiteRow)

        // Categories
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
                    Color.rgb(24, 45, 75), 12
                )
                setPadding(dp(8), dp(15), dp(8), dp(15))
            }

            categoryRow.addView(
                card,
                LinearLayout.LayoutParams(
                    0, dp(65), 1f
                ).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
            )
        }

        content.addView(categoryRow)

        // Trending Section
        content.addView(space(27))
        addHeading(content, "Trending Videos")

        val trending = TextView(this).apply {
            text = "▶\n\nTrending Videos\n\nयहाँ वीडियो के थंबनेल दिखाई देंगे"
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(white)
            background = rounded(
                Color.rgb(30, 30, 38), 16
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

        // Favorites
        content.addView(space(25))
        addHeading(content, "Your Favorites")

        val favorites = TextView(this).apply {
            text = "♡  Your favorite videos and music will appear here"
            textSize = 14f
            setTextColor(grey)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(20), dp(10), dp(20))
            background = rounded(
                Color.rgb(30, 30, 38), 12
            )
        }

        content.addView(favorites)

        scroll.addView(content)

        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0, 1f
            )
        )

        // Bottom Navigation
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
            setBackgroundColor(Color.rgb(20, 20, 26))
        }

        val navItems = listOf(
            "⌂\nHome",
            "🌐\nBrowser",
            "⬇\nDownloads",
            "▣\nLibrary"
        )

        navItems.forEachIndexed { index, item ->
            val nav = TextView(this).apply {
                text = item
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(if (index == 0) blue else grey)
                setOnClickListener {
                    when (item.substringAfter("\n")) {
                        "Browser" -> {
                            startActivity(
                                android.content.Intent(
                                    this@MainActivity,
                                    BrowserActivity::class.java
                                )
                            )
                        }

                        else -> {
                            Toast.makeText(
                                this@MainActivity,
                                item.substringAfter("\n"),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }

            bottom.addView(
                nav,
                LinearLayout.LayoutParams(
                    0, dp(55), 1f
                )
            )
        }

        root.addView(bottom)
        setContentView(root)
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
                1, dp(height)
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
        return (value * resources.displayMetrics.density).toInt()
    }
}
