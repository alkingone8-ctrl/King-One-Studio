package com.alkingone.studio.ai

import android.content.Context
import android.webkit.JavascriptInterface
import org.json.JSONObject

class LocalAiBridge(private val context: Context) {
    @JavascriptInterface
    fun deviceProfile(): String {
        val p = DeviceMemoryProfile.read(context)
        return JSONObject().apply {
            put("totalRamBytes", p.totalRamBytes)
            put("availableRamBytes", p.availableRamBytes)
            put("appMemoryClassMb", p.appMemoryClassMb)
            put("largeAppMemoryClassMb", p.largeAppMemoryClassMb)
            put("suggestedContextTokens", p.suggestedModelContextTokens)
            put("suggestedThreads", p.suggestedThreads)
            put("inferenceMode", "unavailable")
            put("modelReady", false)
        }.toString()
    }

    @JavascriptInterface
    fun generate(prompt: String): String {
        if (prompt.isBlank()) return "ERROR: prompt is empty"
        return "ENGINE_NOT_READY: local model inference is not implemented in this build."
    }
}
