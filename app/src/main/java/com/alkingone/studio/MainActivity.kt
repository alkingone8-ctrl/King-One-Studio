package com.alkingone.studio

import android.app.Activity
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.webkit.WebViewClient
import com.alkingone.studio.ai.LocalAiBridge

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var studioBridge: LocalStudioBridge

    @Suppress("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = true
        web.settings.allowContentAccess = false
        web.settings.allowFileAccessFromFileURLs = false
        web.settings.allowUniversalAccessFromFileURLs = false
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                !request.url.toString().startsWith("file:///android_asset/")
        }
        web.webChromeClient = WebChromeClient()
        studioBridge = LocalStudioBridge(this, web)
        web.addJavascriptInterface(studioBridge, "Android")
        web.addJavascriptInterface(LocalAiBridge(this), "KingOneNative")
        setContentView(web)
        web.loadUrl("file:///android_asset/index.html")
    }

    override fun onDestroy() {
        studioBridge.shutdown()
        web.removeJavascriptInterface("Android")
        web.removeJavascriptInterface("KingOneNative")
        web.destroy()
        super.onDestroy()
    }
}
