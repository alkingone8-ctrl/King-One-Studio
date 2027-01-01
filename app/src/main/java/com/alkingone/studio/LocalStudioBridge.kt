package com.alkingone.studio

import android.app.Activity
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class LocalStudioBridge(
    private val activity: Activity,
    private val webView: WebView
) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false
    private val speechFiles = ConcurrentHashMap<String, File>()
    private val authPreferences = activity.getSharedPreferences("studio_auth", Activity.MODE_PRIVATE)
    private val authLock = Any()

    init {
        tts = TextToSpeech(activity, this)
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == null) return
                    val file = speechFiles.remove(utteranceId) ?: return
                    try {
                        if (!file.isFile || file.length() == 0L) {
                            deliverSpeech("ERROR: Android speech synthesis produced no audio.")
                        } else {
                            deliverSpeech(Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
                        }
                    } catch (error: Exception) {
                        deliverSpeech("ERROR: ${error.message ?: "Could not read synthesized speech."}")
                    } finally {
                        file.delete()
                    }
                }

                @JavascriptInterface
                fun authStatus(): String = synchronized(authLock) {
                    authResult(ok = true, configured = isPasswordConfigured())
                }

                @JavascriptInterface
                fun createPassword(password: String): String = synchronized(authLock) {
                    if (isPasswordConfigured()) return authResult(false, error = "A local password is already configured.")
                    if (password.length < MIN_PASSWORD_LENGTH || password.length > MAX_PASSWORD_LENGTH) {
                        return authResult(false, error = "Use a password between 6 and 64 characters.")
                    }

                    val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
                    val derived = derivePassword(password, salt)
                    val saved = authPreferences.edit()
                        .putString(PASSWORD_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                        .putString(PASSWORD_HASH, Base64.encodeToString(derived, Base64.NO_WRAP))
                        .commit()
                    derived.fill(0)
                    if (saved) authResult(ok = true, configured = true)
                    else authResult(false, error = "Could not save the local password.")
                }

                @JavascriptInterface
                fun login(password: String): String = synchronized(authLock) {
                    val saltValue = authPreferences.getString(PASSWORD_SALT, null)
                        ?: return authResult(false, error = "Create a local password first.")
                    val hashValue = authPreferences.getString(PASSWORD_HASH, null)
                        ?: return authResult(false, error = "Create a local password first.")
                    if (password.length !in MIN_PASSWORD_LENGTH..MAX_PASSWORD_LENGTH) {
                        return authResult(false, error = "Incorrect password.")
                    }

                    val salt = Base64.decode(saltValue, Base64.NO_WRAP)
                    val expected = Base64.decode(hashValue, Base64.NO_WRAP)
                    val actual = derivePassword(password, salt)
                    val matches = MessageDigest.isEqual(expected, actual)
                    actual.fill(0)
                    authResult(matches, error = if (matches) null else "Incorrect password.")
                }

                override fun onError(utteranceId: String?) {
                    finishSpeechWithError(utteranceId, "Android speech synthesis failed.")
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    finishSpeechWithError(utteranceId, "Android speech synthesis failed (code $errorCode).")
                }
            })
        }
    }

    @JavascriptInterface
    fun tts(text: String, language: String, rate: Float): String {
        val engine = tts
        if (!ttsReady || engine == null) return "ERROR: Android Text-to-Speech is not ready."
        if (text.isBlank() || text.length > 20000) return "ERROR: Narration must contain 1–20,000 characters."
        val locale = when (language) {
            "ar" -> Locale.forLanguageTag("ar")
            "en" -> Locale.US
            else -> return "ERROR: Unsupported narration language."
        }
        if (engine.isLanguageAvailable(locale) < TextToSpeech.LANG_AVAILABLE) {
            return "ERROR: Install an Android $language speech voice in system Text-to-Speech settings."
        }

        val utteranceId = UUID.randomUUID().toString()
        val output = File(activity.cacheDir, "speech-$utteranceId.wav")
        speechFiles[utteranceId] = output
        engine.language = locale
        engine.setSpeechRate(rate.coerceIn(0.5f, 1.5f))
        val result = engine.synthesizeToFile(text, Bundle(), output, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            speechFiles.remove(utteranceId)?.delete()
            return "ERROR: Android could not start speech synthesis."
        }
        return "QUEUED"
    }

    @JavascriptInterface
    fun save(name: String, mimeType: String, encoded: String): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return saveResult(false, error = "Saving to Movies requires Android 10 or later.")
        }
        if (mimeType != "video/webm" && mimeType != "video/mp4") {
            return saveResult(false, error = "Only WebM and MP4 video files can be saved.")
        }

        var uri: Uri? = null
        return try {
            if (encoded.length > MAX_VIDEO_BYTES * 4L / 3L) {
                return saveResult(false, error = "Video exceeds the 60 MB save limit.")
            }
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            if (bytes.isEmpty() || bytes.size > MAX_VIDEO_BYTES) {
                return saveResult(false, error = "Video is empty or exceeds the 60 MB save limit.")
            }
            val extension = if (mimeType == "video/mp4") ".mp4" else ".webm"
            val safeName = name.substringAfterLast('/').substringAfterLast('\\')
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .removeSuffix(".mp4").removeSuffix(".webm")
                .take(80).ifBlank { "king-one-${System.currentTimeMillis()}" } + extension
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/KingOneStudio")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val outputUri = activity.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return saveResult(false, error = "Android could not create the video file.")
            uri = outputUri
            activity.contentResolver.openOutputStream(outputUri, "w")?.use { it.write(bytes) }
                ?: throw IllegalStateException("Android could not open the video file.")
            val published = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            if (activity.contentResolver.update(outputUri, published, null, null) != 1) {
                throw IllegalStateException("Android could not publish the saved video.")
            }
            saveResult(true, uri = outputUri.toString())
        } catch (error: Exception) {
            uri?.let { activity.contentResolver.delete(it, null, null) }
            saveResult(false, error = error.message ?: "Android could not save the video.")
        }
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        speechFiles.values.forEach(File::delete)
        speechFiles.clear()
    }

    private fun finishSpeechWithError(utteranceId: String?, message: String) {
        if (utteranceId != null) speechFiles.remove(utteranceId)?.delete()
        deliverSpeech("ERROR: $message")
    }

    private fun deliverSpeech(value: String) {
        val encoded = JSONObject.quote(value)
        activity.runOnUiThread { webView.evaluateJavascript("window.ttsDone($encoded)", null) }
    }

    private fun saveResult(ok: Boolean, uri: String? = null, error: String? = null): String =
        JSONObject().apply {
            put("ok", ok)
            uri?.let { put("uri", it) }
            error?.let { put("error", it) }
        }.toString()

    private fun isPasswordConfigured(): Boolean =
        authPreferences.contains(PASSWORD_SALT) && authPreferences.contains(PASSWORD_HASH)

    private fun derivePassword(password: String, salt: ByteArray): ByteArray {
        val characters = password.toCharArray()
        val spec = PBEKeySpec(characters, salt, PBKDF2_ITERATIONS, PASSWORD_HASH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            characters.fill('\u0000')
        }
    }

    private fun authResult(
        ok: Boolean,
        configured: Boolean? = null,
        error: String? = null
    ): String = JSONObject().apply {
        put("ok", ok)
        configured?.let { put("configured", it) }
        error?.let { put("error", it) }
    }.toString()

    companion object {
        private const val MAX_VIDEO_BYTES = 60 * 1024 * 1024
        private const val MIN_PASSWORD_LENGTH = 6
        private const val MAX_PASSWORD_LENGTH = 64
        private const val SALT_BYTES = 16
        private const val PBKDF2_ITERATIONS = 250_000
        private const val PASSWORD_HASH_BITS = 256
        private const val PASSWORD_SALT = "password_salt"
        private const val PASSWORD_HASH = "password_hash"
    }
}
