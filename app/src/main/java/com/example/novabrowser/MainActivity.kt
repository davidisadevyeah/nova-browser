package com.example.novabrowser

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private data class BrowserTab(val webView: WebView, var title: String = "New tab", var url: String = HOME_URL)

    private lateinit var root: LinearLayout
    private lateinit var address: EditText
    private lateinit var progress: ProgressBar
    private lateinit var webContainer: LinearLayout
    private lateinit var tabCount: TextView
    private val tabs = mutableListOf<BrowserTab>()
    private var activeIndex = 0
    private var darkMode = true

    private val prefs by lazy { getSharedPreferences("nova_browser", Context.MODE_PRIVATE) }
    private val bookmarks = mutableListOf<Pair<String, String>>()
    private val history = mutableListOf<Pair<String, String>>()

    companion object {
        private const val HOME_URL = "https://www.google.com"
        private const val PREF_BOOKMARKS = "bookmarks"
        private const val PREF_HISTORY = "history"
        private const val MAX_HISTORY = 300
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        darkMode = prefs.getBoolean("dark_mode", true)
        loadSavedLists()
        buildInterface()
        addTab(HOME_URL)
    }

    private fun buildInterface() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor())
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(6))
            setBackgroundColor(panelColor())
        }

        address = EditText(this).apply {
            singleLine = true
            textSize = 14f
            hint = "Search or enter address"
            setTextColor(textColor())
            setHintTextColor(mutedColor())
            setPadding(dp(14), 0, dp(14), 0)
            setBackgroundColor(inputColor())
            imeOptions = EditorInfo.IME_ACTION_GO
            setSelectAllOnFocus(false)
            setOnEditorActionListener { _, action, event ->
                if (action == EditorInfo.IME_ACTION_GO ||
                    (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)) {
                    navigateFromAddress()
                    true
                } else false
            }
        }
        top.addView(address, LinearLayout.LayoutParams(0, dp(46), 1f))
        top.addView(makeButton("＋", "New tab") { addTab(HOME_URL) }, buttonParams())
        top.addView(makeButton("☆", "Bookmark") { saveBookmark() }, buttonParams())
        root.addView(top)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.GONE
        }
        root.addView(progress, LinearLayout.LayoutParams(-1, dp(3)))

        webContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(webContainer, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(5), dp(4), dp(5))
            setBackgroundColor(panelColor())
        }
        bottom.addView(makeButton("‹", "Back") { currentWeb()?.let { if (it.canGoBack()) it.goBack() } }, bottomParams())
        bottom.addView(makeButton("›", "Forward") { currentWeb()?.let { if (it.canGoForward()) it.goForward() } }, bottomParams())
        bottom.addView(makeButton("↻", "Reload") { currentWeb()?.reload() }, bottomParams())
        bottom.addView(makeButton("⌂", "Home") { currentWeb()?.loadUrl(HOME_URL) }, bottomParams())
        bottom.addView(makeButton("▤", "Tabs") { showTabsDialog() }, bottomParams().also { tabCount = TextView(this) })
        bottom.addView(makeButton("⋮", "Menu") { showMenu() }, bottomParams())
        root.addView(bottom)
        setContentView(root)
    }

    private fun addTab(url: String) {
        val web = WebView(this)
        configureWebView(web)
        val tab = BrowserTab(web)
        tabs.add(tab)
        activeIndex = tabs.lastIndex
        webContainer.addView(web, LinearLayout.LayoutParams(-1, -1))
        showActiveTab()
        web.loadUrl(url)
    }

    private fun configureWebView(web: WebView) {
        web.setBackgroundColor(if (darkMode) Color.rgb(18, 20, 28) else Color.WHITE)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.loadsImagesAutomatically = true
        web.settings.javaScriptCanOpenWindowsAutomatically = false
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        web.settings.setSupportMultipleWindows(false)
        web.settings.userAgentString = web.settings.userAgentString
        CookieManager.getInstance().setAcceptCookie(true)

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                return when (uri.scheme?.lowercase()) {
                    "http", "https" -> false
                    "mailto", "tel" -> {
                        try { startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) {
                            toast("No app can open this link")
                        }
                        true
                    }
                    else -> true
                }
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                progress.visibility = View.VISIBLE
                progress.progress = 5
                address.setText(url)
                updateCurrentTab(url = url)
            }

            override fun onPageFinished(view: WebView, url: String) {
                progress.visibility = View.GONE
                address.setText(url)
                val title = view.title?.takeIf { it.isNotBlank() } ?: url
                updateCurrentTab(url = url, title = title)
                addHistory(title, url)
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                if (!title.isNullOrBlank()) updateCurrentTab(title = title)
            }
        }

        web.setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            try {
                val request = DownloadManager.Request(Uri.parse(url))
                    .setMimeType(mimeType)
                    .addRequestHeader("User-Agent", userAgent)
                    .setTitle(android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType))
                    .setDescription("Downloading with NOVA Browser")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
                        android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType))
                val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
                manager.enqueue(request)
                toast("Download started")
            } catch (e: Exception) {
                toast("Could not start download")
            }
        })
    }

    private fun showActiveTab() {
        tabs.forEachIndexed { index, tab ->
            tab.webView.visibility = if (index == activeIndex) View.VISIBLE else View.GONE
        }
        address.setText(tabs.getOrNull(activeIndex)?.url ?: "")
        tabCount.text = tabs.size.toString()
    }

    private fun currentWeb(): WebView? = tabs.getOrNull(activeIndex)?.webView

    private fun navigateFromAddress() {
        val raw = address.text.toString().trim()
        if (raw.isEmpty()) return
        val url = when {
            raw.matches(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")) -> raw
            raw.contains(" ") || !raw.contains(".") -> "https://www.google.com/search?q=${Uri.encode(raw)}"
            else -> "https://$raw"
        }
        val keyboard = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        keyboard.hideSoftInputFromWindow(address.windowToken, 0)
        currentWeb()?.loadUrl(url)
        address.clearFocus()
    }

    private fun saveBookmark() {
        val tab = tabs.getOrNull(activeIndex) ?: return
        if (tab.url == HOME_URL || tab.url.isBlank()) {
            toast("Open a page first")
            return
        }
        if (bookmarks.none { it.second == tab.url }) {
            bookmarks.add(tab.title to tab.url)
            persistList(PREF_BOOKMARKS, bookmarks)
            toast("Bookmark saved")
        } else toast("Already bookmarked")
    }

    private fun addHistory(title: String, url: String) {
        if (url.isBlank() || url == "about:blank") return
        history.removeAll { it.second == url }
        history.add(0, title to url)
        while (history.size > MAX_HISTORY) history.removeAt(history.lastIndex)
        persistList(PREF_HISTORY, history)
    }

    private fun showBookmarks() = showSavedPages("Bookmarks", bookmarks)
    private fun showHistory() = showSavedPages("History", history)

    private fun showSavedPages(title: String, items: List<Pair<String, String>>) {
        if (items.isEmpty()) {
            toast("No ${title.lowercase()} yet")
            return
        }
        val labels = items.map { "${it.first}\n${it.second}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(labels) { _, which -> currentWeb()?.loadUrl(items[which].second) }
            .setNeutralButton("Clear") { _, _ ->
                if (title == "History") {
                    history.clear()
                    persistList(PREF_HISTORY, history)
                } else {
                    bookmarks.clear()
                    persistList(PREF_BOOKMARKS, bookmarks)
                }
                toast("$title cleared")
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showTabsDialog() {
        val labels = tabs.mapIndexed { i, tab ->
            "${if (i == activeIndex) "● " else ""}${tab.title}"
        }.toMutableList()
        labels.add("＋ New tab")
        AlertDialog.Builder(this)
            .setTitle("${tabs.size} tabs")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == tabs.size) addTab(HOME_URL)
                else {
                    activeIndex = which
                    showActiveTab()
                }
            }
            .setNegativeButton("Close", null)
            .setNeutralButton("Close current") { _, _ -> closeCurrentTab() }
            .show()
    }

    private fun closeCurrentTab() {
        if (tabs.isEmpty()) return
        val removed = tabs.removeAt(activeIndex)
        webContainer.removeView(removed.webView)
        removed.webView.stopLoading()
        removed.webView.destroy()
        if (tabs.isEmpty()) addTab(HOME_URL)
        else {
            activeIndex = activeIndex.coerceAtMost(tabs.lastIndex)
            showActiveTab()
        }
    }

    private fun showMenu() {
        val options = arrayOf("Bookmarks", "History", "New tab", "Close current tab", "Toggle dark mode", "Clear browsing data", "About NOVA")
        AlertDialog.Builder(this)
            .setTitle("NOVA Browser")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showBookmarks()
                    1 -> showHistory()
                    2 -> addTab(HOME_URL)
                    3 -> closeCurrentTab()
                    4 -> toggleDarkMode()
                    5 -> confirmClearData()
                    6 -> AlertDialog.Builder(this).setTitle("NOVA Browser")
                        .setMessage("Version 1.0.0\\nA lightweight Kotlin browser powered by Android WebView.")
                        .setPositiveButton("OK", null).show()
                }
            }.show()
    }

    private fun toggleDarkMode() {
        darkMode = !darkMode
        prefs.edit().putBoolean("dark_mode", darkMode).apply()
        recreate()
    }

    private fun confirmClearData() {
        AlertDialog.Builder(this)
            .setTitle("Clear browsing data?")
            .setMessage("This clears saved history, cookies and cached website data. Bookmarks are kept.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Clear") { _, _ ->
                history.clear()
                persistList(PREF_HISTORY, history)
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                tabs.forEach { it.webView.clearCache(true); it.webView.clearHistory() }
                toast("Browsing data cleared")
            }.show()
    }

    private fun updateCurrentTab(url: String? = null, title: String? = null) {
        val tab = tabs.getOrNull(activeIndex) ?: return
        if (url != null) tab.url = url
        if (title != null) tab.title = title
        tabCount.text = tabs.size.toString()
    }

    private fun loadSavedLists() {
        readList(PREF_BOOKMARKS, bookmarks)
        readList(PREF_HISTORY, history)
    }

    private fun readList(key: String, target: MutableList<Pair<String, String>>) {
        try {
            val array = JSONArray(prefs.getString(key, "[]"))
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                target.add(item.optString("title") to item.optString("url"))
            }
        } catch (_: Exception) { target.clear() }
    }

    private fun persistList(key: String, items: List<Pair<String, String>>) {
        val array = JSONArray()
        items.forEach { (title, url) ->
            array.put(JSONObject().put("title", title).put("url", url))
        }
        prefs.edit().putString(key, array.toString()).apply()
    }

    private fun makeButton(label: String, description: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 20f
            contentDescription = description
            isAllCaps = false
            setTextColor(textColor())
            setBackgroundColor(Color.TRANSPARENT)
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(5), 0, dp(5), 0)
            setOnClickListener { action() }
        }

    private fun buttonParams() = LinearLayout.LayoutParams(dp(42), dp(46))
    private fun bottomParams() = LinearLayout.LayoutParams(0, dp(48), 1f)
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun bgColor() = if (darkMode) Color.rgb(16, 18, 26) else Color.rgb(248, 249, 252)
    private fun panelColor() = if (darkMode) Color.rgb(27, 30, 42) else Color.WHITE
    private fun inputColor() = if (darkMode) Color.rgb(39, 43, 58) else Color.rgb(238, 240, 246)
    private fun textColor() = if (darkMode) Color.WHITE else Color.rgb(28, 30, 40)
    private fun mutedColor() = if (darkMode) Color.LTGRAY else Color.GRAY

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        val web = currentWeb()
        if (web?.canGoBack() == true) web.goBack()
        else if (tabs.size > 1) closeCurrentTab()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        tabs.forEach { it.webView.stopLoading(); it.webView.destroy() }
        tabs.clear()
        super.onDestroy()
    }
}
