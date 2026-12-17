package com.example.tvlauncher

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import android.view.KeyEvent
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

class MainActivity : Activity() {
    private lateinit var web: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFocusable = true
            isFocusableInTouchMode = true
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            addJavascriptInterface(Bridge(), "Android")
            webViewClient = WebViewClient()
        }
        setContentView(web)
        web.loadUrl("file:///android_asset/index.html")
        web.requestFocus()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        // When HOME is pressed while launcher is already on screen, close overlays.
        web.evaluateJavascript("window.tvHome&&window.tvHome()", null)
        web.requestFocus()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        web.evaluateJavascript("window.tvBack&&window.tvBack()", null)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_MENU -> {
                    web.evaluateJavascript("window.tvMenu&&window.tvMenu()", null)
                    return true
                }
                KeyEvent.KEYCODE_BACK -> {
                    // Let onBackPressed handle it for consistent behavior.
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() { super.onResume(); web.onResume(); web.requestFocus() }
    override fun onPause() { web.onPause(); super.onPause() }

    inner class Bridge {
        private fun launchables() = packageManager.let { pm ->
            val seen = HashSet<String>()
            val out = ArrayList<android.content.pm.ResolveInfo>()
            for (cat in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
                val i = Intent(Intent.ACTION_MAIN).addCategory(cat)
                for (r in pm.queryIntentActivities(i, 0)) {
                    val p = r.activityInfo.packageName
                    if (p != packageName && seen.add(p)) out.add(r)
                }
            }
            out.sortedBy { it.loadLabel(pm).toString().lowercase() }
        }

        @JavascriptInterface
        fun getApps(): String {
            val pm = packageManager
            val arr = JSONArray()
            for (r in launchables()) {
                val o = JSONObject()
                o.put("l", r.loadLabel(pm).toString())
                o.put("p", r.activityInfo.packageName)
                val d = r.loadIcon(pm)
                val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                d.setBounds(0, 0, 96, 96)
                d.draw(c)
                val bos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 90, bos)
                o.put("i", Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP))
                arr.put(o)
            }
            return arr.toString()
        }

        @JavascriptInterface
        fun launch(pkg: String): Boolean {
            val pm = packageManager
            val i = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg) ?: return false
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(i)
            return true
        }

        @JavascriptInterface
        fun launchByName(name: String): Boolean {
            val pm = packageManager
            val r = launchables().firstOrNull { it.loadLabel(pm).toString().contains(name, true) } ?: return false
            return launch(r.activityInfo.packageName)
        }

        @JavascriptInterface
        fun openSetting(kind: String) {
            val a = when (kind) {
                "sound" -> Settings.ACTION_SOUND_SETTINGS
                "display" -> Settings.ACTION_DISPLAY_SETTINGS
                "wifi" -> Settings.ACTION_WIFI_SETTINGS
                "bt" -> Settings.ACTION_BLUETOOTH_SETTINGS
                else -> Settings.ACTION_SETTINGS
            }
            try { startActivity(Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) {}
        }
    }
}
