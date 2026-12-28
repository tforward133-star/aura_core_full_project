package com.example.auracore

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.OpenableColumns
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class AuraNativeBridge(private val activity: Activity) {

    companion object {
        const val VOICE_PERMISSION_REQUEST = 5701
        const val NOTIFICATION_PERMISSION_REQUEST = 5702
        const val BACKUP_EXPORT_REQUEST = 5703
        const val BACKUP_IMPORT_REQUEST = 5704
        const val FILE_PICK_REQUEST = 5705
        private const val RELEASES_URL =
            "https://api.github.com/repos/tforward133-star/aura_core_full_project/releases/latest"
    }

    private var webView: WebView? = null
    private var textToSpeech: TextToSpeech? = null
    private val store = AuraStore(activity)
    private var pendingNotification: Pair<String, String>? = null
    private var lastCpuTotal = 0L
    private var lastCpuIdle = 0L

    @Volatile
    private var ttsReady = false

    @Volatile
    private var ttsFailed = false

    private var pendingSpeech: String? = null
    private var speechRecognizer: SpeechRecognizer? = null

    @Volatile
    private var voiceRecognitionStarting = false

    init {
        initializeTextToSpeech()
    }

    fun attachWebView(view: WebView) {
        webView = view
    }

    fun release() {
        pendingSpeech = null
        speechRecognizer?.let {
            it.cancel()
            it.destroy()
        }
        speechRecognizer = null
        voiceRecognitionStarting = false
        textToSpeech?.let {
            it.stop()
            it.shutdown()
        }
        textToSpeech = null
        ttsReady = false
        webView = null
    }

    fun onRequestPermissionsResult(
        requestCode: Int,
        grantResults: IntArray
    ) {
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST) {
            val granted = grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            val pending = pendingNotification
            pendingNotification = null

            if (granted && pending != null) {
                activity.runOnUiThread {
                    try {
                        postNotification(pending.first, pending.second)
                    } catch (error: Exception) {
                        notifyNotice(false, "Notification failed: ${error.message}")
                    }
                }
            } else {
                notifyNotice(false, "Notification permission was not granted.")
            }
            return
        }

        if (requestCode != VOICE_PERMISSION_REQUEST) return

        if (grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            beginVoiceRecognition()
        } else {
            notifyVoiceError("Microphone permission was not granted.")
        }
    }

    private fun notifyVoiceListening() {
        activity.runOnUiThread {
            webView?.evaluateJavascript(
                "window.AuraVoice&&window.AuraVoice.onListeningStarted()",
                null
            )
        }
    }

    private fun notifyVoiceResult(spokenText: String) {
        val safeText = JSONObject.quote(spokenText)
        activity.runOnUiThread {
            webView?.evaluateJavascript(
                "window.AuraVoice&&window.AuraVoice.onResult($safeText)",
                null
            )
        }
    }

    private fun notifyVoiceError(message: String) {
        val safeMessage = JSONObject.quote(message)
        activity.runOnUiThread {
            webView?.evaluateJavascript(
                "window.AuraVoice&&window.AuraVoice.onError($safeMessage)",
                null
            )
        }
    }

    private fun beginVoiceRecognition() {
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            activity.requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                VOICE_PERMISSION_REQUEST
            )
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(activity)) {
            notifyVoiceError("No Android speech recognition service is available.")
            return
        }

        if (voiceRecognitionStarting) return

        voiceRecognitionStarting = true

        try {
            speechRecognizer?.let {
                speechRecognizer = null
                it.cancel()
                it.destroy()
            }

            val activeRecognizer =
                SpeechRecognizer.createSpeechRecognizer(activity)

            speechRecognizer = activeRecognizer

            activeRecognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {
                    if (speechRecognizer != activeRecognizer) return
                    notifyVoiceListening()
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {}

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    if (speechRecognizer != activeRecognizer) return

                    voiceRecognitionStarting = false
                    speechRecognizer = null
                    activeRecognizer.destroy()

                    val message = when (error) {
                        SpeechRecognizer.ERROR_AUDIO ->
                            "Audio capture failed."

                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "Microphone permission is required."

                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Speech recognition network unavailable."

                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "I did not catch that. Please try again."

                        SpeechRecognizer.ERROR_SERVER_DISCONNECTED ->
                            "Android speech recognition service disconnected. Tap Listen to retry."

                        else ->
                            "Speech recognition error code $error. Please try again."
                    }

                    notifyVoiceError(message)
                }

                override fun onResults(results: android.os.Bundle?) {
                    if (speechRecognizer != activeRecognizer) return

                    val matches =
                        results?.getStringArrayList(
                            SpeechRecognizer.RESULTS_RECOGNITION
                        )

                    voiceRecognitionStarting = false
                    speechRecognizer = null
                    activeRecognizer.destroy()

                    if (!matches.isNullOrEmpty()) {
                        notifyVoiceResult(matches[0])
                    } else {
                        notifyVoiceError("No speech was recognized. Please try again.")
                    }
                }

                override fun onPartialResults(partialResults: android.os.Bundle?) {}

                override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                Locale.getDefault().toLanguageTag()
            )
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)

            activeRecognizer.startListening(intent)
        } catch (error: Exception) {
            voiceRecognitionStarting = false

            speechRecognizer?.let {
                speechRecognizer = null
                it.destroy()
            }

            notifyVoiceError(
                "Could not start speech recognition: ${error.message}"
            )
        }
    }

    private fun initializeTextToSpeech() {
        textToSpeech = TextToSpeech(activity) { status ->
            val tts = textToSpeech

            if (status == TextToSpeech.SUCCESS && tts != null) {
                val language = tts.setLanguage(Locale.getDefault())
                ttsReady = language >= TextToSpeech.LANG_AVAILABLE

                if (ttsReady) {
                    ttsFailed = false
                    tts.setSpeechRate(0.94f)
                    tts.setPitch(1.08f)

                    val pending = pendingSpeech
                    pendingSpeech = null

                    if (pending != null) {
                        speakNative(pending)
                    } else {
                        updateAstraVoiceState("ready")
                    }
                } else {
                    ttsReady = false
                    ttsFailed = true
                    pendingSpeech = null
                    updateAstraVoiceState("error")
                }
            } else {
                ttsReady = false
                ttsFailed = true
                pendingSpeech = null
                updateAstraVoiceState("error")
            }
        }

        textToSpeech?.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    updateAstraVoiceState("speaking")
                }

                override fun onDone(utteranceId: String?) {
                    updateAstraVoiceState("ready")
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    updateAstraVoiceState("error")
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    updateAstraVoiceState("error")
                }
            }
        )
    }

    private fun speakNative(message: String): Boolean {
        val tts = textToSpeech
        if (tts == null || !ttsReady || ttsFailed) return false

        val result = tts.speak(
            message,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "AURA-${System.currentTimeMillis()}"
        )

        return result != TextToSpeech.ERROR
    }

    private fun updateAstraVoiceState(state: String) {
        activity.runOnUiThread {
            webView?.evaluateJavascript(
                "window.Astra&&window.Astra.setState('$state')",
                null
            )
        }
    }

    private fun getNetworkInfo(): JSONObject {
        val result = JSONObject()

        try {
            val manager = activity.getSystemService(
                Context.CONNECTIVITY_SERVICE
            ) as ConnectivityManager

            val network = manager.activeNetwork

            if (network == null) {
                result.put("connected", false)
                result.put("transport", "NONE")
                return result
            }

            val caps = manager.getNetworkCapabilities(network)

            val wifi = caps != null &&
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            val cellular = caps != null &&
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            val ethernet = caps != null &&
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)

            val transport = when {
                wifi -> "WIFI"
                cellular -> "CELLULAR"
                ethernet -> "ETHERNET"
                else -> "OTHER"
            }

            result.put("connected", caps != null)
            result.put("transport", transport)
            result.put(
                "internetCapability",
                caps != null &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            )
            result.put(
                "validated",
                caps != null &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            )
        } catch (error: Exception) {
            try {
                result.put("connected", false)
                result.put("transport", "UNKNOWN")
                result.put("error", error.message ?: "unknown")
            } catch (_: Exception) {
            }
        }

        return result
    }

    private fun freeMemoryMb(): Long {
        val manager = activity.getSystemService(
            Context.ACTIVITY_SERVICE
        ) as ActivityManager

        val memory = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(memory)

        return memory.availMem / (1024 * 1024)
    }

    private fun item(name: String, ok: Boolean, detail: String): JSONObject =
        JSONObject()
            .put("name", name)
            .put("state", if (ok) "OK" else "WARN")
            .put("detail", detail)

    private fun countWarnings(items: JSONArray): Int {
        var count = 0
        for (i in 0 until items.length()) {
            if (items.optJSONObject(i)?.optString("state") == "WARN") count++
        }
        return count
    }

    private fun actionResult(
        action: String,
        summary: String,
        items: JSONArray
    ): String {
        val warnings = countWarnings(items)
        return JSONObject()
            .put("action", action)
            .put("ok", warnings == 0)
            .put("summary", summary)
            .put("items", items)
            .toString()
    }

    private fun scanSystem(): String {
        val items = JSONArray()

        try {
            val snap = JSONObject(getSystemSnapshot())

            val battery = snap.optInt("batteryPercent", -1)
            val charging = snap.optBoolean("charging", false)
            items.put(
                item(
                    "Battery",
                    charging || battery < 0 || battery >= 20,
                    when {
                        battery < 0 -> "Unknown"
                        charging -> "$battery%, charging"
                        else -> "$battery%"
                    }
                )
            )

            val total = snap.optLong("memoryTotalMb", 0)
            val avail = snap.optLong("memoryAvailableMb", 0)
            val lowMemory = total > 0 && avail * 10 < total
            items.put(
                item(
                    "Memory",
                    !lowMemory,
                    "$avail MB free of $total MB"
                )
            )

            val free = snap.optLong("storageFreeMb", 0)
            items.put(item("Storage", free > 500, "$free MB free"))

            val net = snap.optJSONObject("network")
            val connected = net?.optBoolean("connected", false) ?: false
            val transport = net?.optString("transport", "UNKNOWN") ?: "UNKNOWN"
            items.put(
                item(
                    "Network",
                    connected,
                    if (connected) transport else "Not connected"
                )
            )

            val mic = activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            items.put(
                item(
                    "Microphone",
                    mic,
                    if (mic) "Permission granted" else "Permission not granted"
                )
            )

            val voice = getVoiceStatus()
            items.put(item("Voice output", voice == "READY", voice))

            val uptime = SystemClock.elapsedRealtime() / 1000
            items.put(
                item(
                    "Uptime",
                    true,
                    "${uptime / 3600}h ${(uptime % 3600) / 60}m"
                )
            )

            val warnings = countWarnings(items)
            val summary = if (warnings == 0) {
                "Scan complete. All checks passed."
            } else {
                "Scan complete. $warnings check(s) need attention."
            }

            return actionResult("scan", summary, items)
        } catch (error: Exception) {
            return JSONObject()
                .put("action", "scan")
                .put("ok", false)
                .put("summary", "Scan failed: ${error.message}")
                .put("items", items)
                .toString()
        }
    }

    private fun boostSystem(): String {
        val items = JSONArray()

        try {
            val before = freeMemoryMb()
            val cleared = CountDownLatch(1)

            activity.runOnUiThread {
                try {
                    webView?.clearCache(true)
                } finally {
                    cleared.countDown()
                }
            }

            val cacheCleared = cleared.await(2, TimeUnit.SECONDS)

            System.gc()

            val after = freeMemoryMb()

            items.put(
                item(
                    "App cache",
                    cacheCleared,
                    if (cacheCleared) "Cleared" else "Could not clear in time"
                )
            )
            items.put(
                item(
                    "Memory",
                    true,
                    "$after MB free now, was $before MB"
                )
            )

            return actionResult(
                "boost",
                "Boost applied. App cache cleared and unused memory released where the system allows.",
                items
            )
        } catch (error: Exception) {
            return JSONObject()
                .put("action", "boost")
                .put("ok", false)
                .put("summary", "Boost failed: ${error.message}")
                .put("items", items)
                .toString()
        }
    }

    private fun secureCheck(): String {
        val items = JSONArray()

        try {
            val keyguard = activity.getSystemService(
                Context.KEYGUARD_SERVICE
            ) as KeyguardManager

            val locked = keyguard.isDeviceSecure
            items.put(
                item(
                    "Screen lock",
                    locked,
                    if (locked) "Screen lock is set" else "No screen lock is set"
                )
            )

            val adbEnabled = Settings.Global.getInt(
                activity.contentResolver,
                Settings.Global.ADB_ENABLED,
                0
            ) == 1
            items.put(
                item(
                    "USB debugging",
                    !adbEnabled,
                    if (adbEnabled) "USB debugging is on" else "USB debugging is off"
                )
            )

            val unknownSources = if (Build.VERSION.SDK_INT >= 26) {
                activity.packageManager.canRequestPackageInstalls()
            } else {
                false
            }
            items.put(
                item(
                    "Unknown app installs",
                    !unknownSources,
                    if (unknownSources) {
                        "This app can install unknown apps"
                    } else {
                        "Not allowed"
                    }
                )
            )

            val view = webView
            val viewSettings = view?.settings
            val webHardened = viewSettings != null &&
                !viewSettings.allowFileAccess &&
                !viewSettings.allowContentAccess &&
                !viewSettings.javaScriptCanOpenWindowsAutomatically
            items.put(
                item(
                    "WebView hardening",
                    webHardened,
                    if (webHardened) {
                        "File access and popups are off"
                    } else {
                        "WebView settings need review"
                    }
                )
            )

            val net = getNetworkInfo()
            val connected = net.optBoolean("connected", false)
            items.put(
                item(
                    "Network",
                    connected,
                    if (connected) net.optString("transport", "CONNECTED") else "Not connected"
                )
            )

            val warnings = countWarnings(items)
            val summary = if (warnings == 0) {
                "Security check passed. No issues found."
            } else {
                "Security check found $warnings issue(s)."
            }

            return actionResult("secure", summary, items)
        } catch (error: Exception) {
            return JSONObject()
                .put("action", "secure")
                .put("ok", false)
                .put("summary", "Security check failed: ${error.message}")
                .put("items", items)
                .toString()
        }
    }

    private fun compareVersions(a: String, b: String): Int {
        val pa = a.split(".").map { it.toIntOrNull() ?: 0 }
        val pb = b.split(".").map { it.toIntOrNull() ?: 0 }
        val size = maxOf(pa.size, pb.size)

        for (i in 0 until size) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }

        return 0
    }

    @JavascriptInterface
    fun runAction(action: String?): String {
        val result = when (action?.trim()?.lowercase()) {
            "scan" -> scanSystem()
            "boost" -> boostSystem()
            "secure" -> secureCheck()
            else -> JSONObject()
                .put("action", action ?: "")
                .put("ok", false)
                .put("summary", "Unknown action: $action")
                .put("items", JSONArray())
                .toString()
        }

        try {
            val parsed = JSONObject(result)
            logEvent(
                "action_" + (action ?: ""),
                parsed.optBoolean("ok", false),
                parsed.optString("summary", "")
            )
        } catch (_: Exception) {
        }

        return result
    }

    @JavascriptInterface
    fun checkForUpdate() {
        Thread {
            val result = JSONObject()

            try {
                val info = activity.packageManager.getPackageInfo(
                    activity.packageName,
                    0
                )
                val current = info.versionName ?: "0"
                result.put("currentVersion", current)

                val connection = URL(RELEASES_URL)
                    .openConnection() as HttpURLConnection

                connection.connectTimeout = 5000
                connection.readTimeout = 5000
                connection.setRequestProperty(
                    "Accept",
                    "application/vnd.github+json"
                )
                connection.setRequestProperty("User-Agent", "AuraOS")

                val code = connection.responseCode

                if (code == 200) {
                    val body = connection.inputStream
                        .bufferedReader()
                        .use { it.readText() }

                    val json = JSONObject(body)
                    val tag = json.optString("tag_name", "")
                        .trim()
                        .removePrefix("v")
                        .removePrefix("V")
                    val pageUrl = json.optString("html_url", "")
                    val newer = compareVersions(tag, current) > 0

                    result.put("latestVersion", tag)
                    result.put("downloadPage", pageUrl)
                    result.put("updateAvailable", newer)
                    result.put("signerSha256", signerSha256())

                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val assetName = asset.optString("name", "")
                            if (assetName.endsWith(".apk", true)) {
                                result.put("apkAssetName", assetName)
                                result.put(
                                    "apkAssetUrl",
                                    asset.optString("browser_download_url", "")
                                )
                                result.put(
                                    "apkAssetSha256",
                                    asset.optString("digest", "")
                                        .removePrefix("sha256:")
                                )
                                break
                            }
                        }
                    }
                    result.put("state", "OK")
                    result.put(
                        "detail",
                        if (newer) {
                            "Version $tag is available."
                        } else {
                            "You have the latest version ($current)."
                        }
                    )
                } else if (code == 404) {
                    result.put("updateAvailable", false)
                    result.put("state", "NO_RELEASES")
                    result.put(
                        "detail",
                        "No published release found, or the repository is private."
                    )
                } else {
                    result.put("updateAvailable", false)
                    result.put("state", "ERROR")
                    result.put("detail", "Release server answered with code $code.")
                }

                connection.disconnect()
            } catch (error: Exception) {
                try {
                    result.put("updateAvailable", false)
                    result.put("state", "ERROR")
                    result.put(
                        "detail",
                        "Update check failed: ${error.message ?: "network error"}"
                    )
                } catch (_: Exception) {
                }
            }

            logEvent(
                "update_check",
                result.optString("state", "") == "OK",
                result.optString("detail", "")
            )

            val quoted = JSONObject.quote(result.toString())

            activity.runOnUiThread {
                webView?.evaluateJavascript(
                    "window.AuraUpdate&&window.AuraUpdate.onResult(JSON.parse($quoted))",
                    null
                )
            }
        }.start()
    }

    @JavascriptInterface
    fun speakText(message: String?): Boolean {
        if (message == null || message.trim().isEmpty()) return false

        val safeMessage = message.trim()

        if (ttsFailed) return false

        activity.runOnUiThread {
            when {
                ttsFailed -> pendingSpeech = null
                ttsReady -> {
                    if (!speakNative(safeMessage)) {
                        updateAstraVoiceState("error")
                    }
                }
                else -> pendingSpeech = safeMessage
            }
        }

        return true
    }

    @JavascriptInterface
    fun stopSpeech() {
        activity.runOnUiThread {
            pendingSpeech = null
            textToSpeech?.stop()
            if (ttsReady && !ttsFailed) {
                updateAstraVoiceState("ready")
            }
        }
    }

    @JavascriptInterface
    fun startVoiceRecognition() {
        activity.runOnUiThread { beginVoiceRecognition() }
    }

    @JavascriptInterface
    fun stopVoiceRecognition() {
        activity.runOnUiThread {
            voiceRecognitionStarting = false
            speechRecognizer?.let {
                speechRecognizer = null
                it.cancel()
                it.destroy()
            }
            notifyVoiceError("Listening stopped.")
        }
    }

    @JavascriptInterface
    fun getVoiceStatus(): String = when {
        ttsReady -> "READY"
        ttsFailed -> "FAILED"
        textToSpeech == null -> "UNAVAILABLE"
        else -> "INITIALIZING"
    }

    @JavascriptInterface
    fun getBridgeStatus(): String = "AURA_NATIVE_BRIDGE_ONLINE"

    @JavascriptInterface
    fun getCapabilities(): String {
        val result = JSONObject()

        try {
            val pm = activity.packageManager
            result.put("systemSnapshot", true)
            result.put("networkState", true)
            result.put("battery", true)
            result.put("memory", true)
            result.put("storage", true)
            result.put("cpuTelemetry", true)
            result.put("bluetooth", pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH))
            result.put("wifiDirect", pm.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT))
            result.put("voiceInput", true)
            result.put("systemActions", true)
            result.put("updater", true)
            result.put("persistentMemory", true)
            result.put("encryptedStorage", true)
            result.put("aiProviders", JSONArray().put("groq").put("openai"))
            result.put("securityCenter", true)
            result.put("notifications", true)
            result.put("settingsShortcuts", true)
            result.put("appManagement", true)
            result.put("fileManager", true)
            result.put("backupRestore", true)
            result.put("bridgeVersion", "1.3")
        } catch (_: Exception) {
        }

        return result.toString()
    }

    @JavascriptInterface
    fun getUpdaterStatus(): String {
        val result = JSONObject()

        try {
            val info = activity.packageManager.getPackageInfo(
                activity.packageName,
                0
            )

            result.put("versionName", info.versionName ?: "Unknown")

            val code = if (Build.VERSION.SDK_INT >= 28) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }

            result.put("versionCode", code)
            result.put("signerSha256", signerSha256())
            result.put("releaseSourceConfigured", true)
            result.put("remoteCheckAvailable", true)
            result.put("state", "IDLE")
            result.put(
                "detail",
                "Tap Check update to look for a new release."
            )
        } catch (_: Exception) {
            try {
                result.put("state", "ERROR")
                result.put(
                    "detail",
                    "Unable to read installed application version."
                )
            } catch (_: Exception) {
            }
        }

        return result.toString()
    }

    private fun notifyNotice(ok: Boolean, detail: String) {
        val payload = JSONObject().put("ok", ok).put("detail", detail)
        val quoted = JSONObject.quote(payload.toString())
        activity.runOnUiThread {
            webView?.evaluateJavascript(
                "window.AuraNotice&&window.AuraNotice.onResult(JSON.parse($quoted))",
                null
            )
        }
    }

    private fun notifyConnect(action: String, ok: Boolean, detail: String) {
        val payload = JSONObject()
            .put("action", action)
            .put("ok", ok)
            .put("detail", detail)
        val quoted = JSONObject.quote(payload.toString())
        activity.runOnUiThread {
            webView?.evaluateJavascript(
                "window.AuraConnect&&window.AuraConnect.onResult(JSON.parse($quoted))",
                null
            )
        }
    }

    private fun appVersionName(): String {
        return try {
            activity.packageManager
                .getPackageInfo(activity.packageName, 0)
                .versionName ?: "unknown"
        } catch (_: Exception) {
            "unknown"
        }
    }

    private fun signerSha256(): String {
        return try {
            val pm = activity.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= 28) {
                val info = pm.getPackageInfo(
                    activity.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                val signing = info.signingInfo
                if (signing == null) {
                    null
                } else if (signing.hasMultipleSigners()) {
                    signing.apkContentsSigners
                } else {
                    signing.signingCertificateHistory
                }
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(
                    activity.packageName,
                    PackageManager.GET_SIGNATURES
                )
                @Suppress("DEPRECATION")
                info.signatures
            }

            val signature = signatures?.firstOrNull() ?: return ""
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
            digest.joinToString(":") { String.format(Locale.US, "%02X", it) }
        } catch (_: Exception) {
            ""
        }
    }

    private fun cpuSample(): Pair<Long, Long>? {
        return try {
            val line = File("/proc/stat").useLines { lines ->
                lines.firstOrNull { it.startsWith("cpu ") }
            } ?: return null
            val parts = line.trim().split(Regex("\\s+"))
            var total = 0L
            for (i in 1 until parts.size) {
                total += parts[i].toLongOrNull() ?: 0
            }
            val idle = (parts.getOrNull(4)?.toLongOrNull() ?: 0) +
                (parts.getOrNull(5)?.toLongOrNull() ?: 0)
            Pair(total, idle)
        } catch (_: Exception) {
            null
        }
    }

    private fun cpuUsagePercent(): Int {
        val sample = cpuSample() ?: return -1
        val prevTotal = lastCpuTotal
        val prevIdle = lastCpuIdle
        lastCpuTotal = sample.first
        lastCpuIdle = sample.second

        if (prevTotal <= 0 || sample.first <= prevTotal) return -1

        val deltaTotal = sample.first - prevTotal
        val deltaIdle = sample.second - prevIdle
        return (100 - (deltaIdle * 100 / deltaTotal)).toInt().coerceIn(0, 100)
    }

    private fun loadAvg1(): Double {
        return try {
            File("/proc/loadavg").readText()
                .trim()
                .split(" ")
                .firstOrNull()
                ?.toDoubleOrNull() ?: -1.0
        } catch (_: Exception) {
            -1.0
        }
    }

    private fun wifiEnabled(): Boolean {
        return try {
            val manager = activity.applicationContext.getSystemService(
                Context.WIFI_SERVICE
            ) as WifiManager
            @Suppress("DEPRECATION")
            manager.isWifiEnabled
        } catch (_: Exception) {
            false
        }
    }

    private fun bluetoothEnabled(): Boolean {
        return try {
            @Suppress("DEPRECATION")
            val adapter = BluetoothAdapter.getDefaultAdapter()
            @Suppress("DEPRECATION")
            adapter?.isEnabled == true
        } catch (_: Exception) {
            false
        }
    }

    private fun loadLog(): JSONArray {
        val raw = store.get("security_log", "[]")
        return try {
            JSONArray(raw)
        } catch (_: Exception) {
            JSONArray()
        }
    }

    private fun logEvent(type: String, ok: Boolean, detail: String) {
        try {
            val array = loadLog()
            array.put(
                JSONObject()
                    .put("time", System.currentTimeMillis())
                    .put("type", type)
                    .put("ok", ok)
                    .put("detail", detail.take(180))
            )
            while (array.length() > 30) array.remove(0)
            store.put("security_log", array.toString())
        } catch (_: Exception) {
        }
    }

    @JavascriptInterface
    fun clearSecurityLog() {
        store.put("security_log", "[]")
    }

    @JavascriptInterface
    fun getSecurityCenter(): String {
        val result = JSONObject()

        try {
            val checks = JSONArray()
            val sec = JSONObject(secureCheck()).optJSONArray("items")
            if (sec != null) {
                for (i in 0 until sec.length()) checks.put(sec.get(i))
            }

            val permissions = JSONArray()
            permissions.put(
                JSONObject()
                    .put("name", "Microphone")
                    .put(
                        "granted",
                        activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                    )
            )
            if (Build.VERSION.SDK_INT >= 33) {
                permissions.put(
                    JSONObject()
                        .put("name", "Notifications")
                        .put(
                            "granted",
                            activity.checkSelfPermission(
                                "android.permission.POST_NOTIFICATIONS"
                            ) == PackageManager.PERMISSION_GRANTED
                        )
                )
            }
            permissions.put(JSONObject().put("name", "Internet").put("granted", true))

            result.put("checks", checks)
            result.put("permissions", permissions)
            result.put(
                "storage",
                JSONObject()
                    .put("encrypted", true)
                    .put("method", "AES-256-GCM with Android Keystore")
                    .put("entries", store.count())
            )
            result.put("log", loadLog())
        } catch (error: Exception) {
            try {
                result.put("error", error.message ?: "unknown")
            } catch (_: Exception) {
            }
        }

        return result.toString()
    }

    private fun memoryList(): List<String> {
        val raw = store.get("astra_memory", "[]")
        return try {
            val array = JSONArray(raw)
            val items = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val item = array.optString(i, "")
                if (item.isNotEmpty()) items.add(item)
            }
            items
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadMemoryList(): List<String> = memoryList()

    fun saveMemoryList(items: List<String>) {
        val array = JSONArray()
        for (item in items.takeLast(100)) array.put(item)
        store.put("astra_memory", array.toString())
    }

    @JavascriptInterface
    fun loadMemory(): String = JSONArray(memoryList()).toString()

    @JavascriptInterface
    fun saveMemory(json: String?): String {
        return try {
            val array = JSONArray(json ?: "[]")
            val items = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val item = array.optString(i, "")
                if (item.isNotEmpty()) items.add(item)
            }
            saveMemoryList(items)
            JSONObject()
                .put("ok", true)
                .put("detail", "Saved ${items.size} memory items.")
                .toString()
        } catch (error: Exception) {
            JSONObject()
                .put("ok", false)
                .put("detail", "Memory save failed: ${error.message}")
                .toString()
        }
    }

    @JavascriptInterface
    fun getAISettings(): String {
        return try {
            JSONObject()
                .put("provider", store.get("ai_provider", "groq"))
                .put("model", store.get("ai_model", ""))
                .put("hasKey", store.get("ai_key", "").isNotEmpty())
                .put("encrypted", true)
                .toString()
        } catch (_: Exception) {
            JSONObject()
                .put("provider", "groq")
                .put("model", "")
                .put("hasKey", false)
                .toString()
        }
    }

    @JavascriptInterface
    fun saveAISettings(provider: String?, apiKey: String?, model: String?): String {
        return try {
            val cleanProvider = if (provider?.trim() == "openai") "openai" else "groq"
            val cleanModel = model?.trim().orEmpty()
            val cleanKey = apiKey?.trim().orEmpty()

            val providerSaved = store.put("ai_provider", cleanProvider)
            val modelSaved = store.put("ai_model", cleanModel)
            val keySaved = if (cleanKey.isNotEmpty()) store.put("ai_key", cleanKey) else true
            val hasKey = store.get("ai_key", "").isNotEmpty()

            val ok = providerSaved && modelSaved && keySaved
            logEvent("ai_settings", ok, "AI provider: $cleanProvider | key saved: $hasKey")

            JSONObject()
                .put("ok", ok)
                .put("provider", cleanProvider)
                .put("hasKey", hasKey)
                .put(
                    "detail",
                    when {
                        !ok -> "Could not save settings to encrypted storage."
                        cleanKey.isNotEmpty() ->
                            "Saved. Provider: $cleanProvider. Key stored encrypted."
                        else -> "Saved. Provider: $cleanProvider."
                    }
                )
                .toString()
        } catch (error: Exception) {
            JSONObject()
                .put("ok", false)
                .put("detail", "Save failed: ${error.message}")
                .toString()
        }
    }

    @JavascriptInterface
    fun clearAIKey(): String {
        return try {
            store.remove("ai_key")
            logEvent("ai_settings", true, "AI key removed")
            JSONObject()
                .put("ok", true)
                .put("hasKey", false)
                .put("detail", "AI key removed.")
                .toString()
        } catch (error: Exception) {
            JSONObject()
                .put("ok", false)
                .put("detail", "Could not remove key: ${error.message}")
                .toString()
        }
    }

    @JavascriptInterface
    fun askAI(prompt: String?) {
        val text = prompt?.trim().orEmpty()
        if (text.isEmpty()) return

        Thread {
            val result = JSONObject()

            try {
                val provider = store.get("ai_provider", "groq")
                val key = store.get("ai_key", "")
                val isOpenAI = provider == "openai"
                val defaultModel = if (isOpenAI) "gpt-4o-mini" else "llama-3.1-8b-instant"
                val model = store.get("ai_model", "").ifBlank { defaultModel }

                if (key.isBlank()) {
                    result.put("ok", false).put(
                        "detail",
                        "No AI provider key is saved. Open AI settings and add a key."
                    )
                } else {
                    val url = if (isOpenAI) {
                        "https://api.openai.com/v1/chat/completions"
                    } else {
                        "https://api.groq.com/openai/v1/chat/completions"
                    }

                    val messages = JSONArray()
                        .put(
                            JSONObject()
                                .put("role", "system")
                                .put(
                                    "content",
                                    "You are Astra, the AuraOS assistant. Give short, clear answers."
                                )
                        )
                        .put(JSONObject().put("role", "user").put("content", text))

                    val payload = JSONObject()
                        .put("model", model)
                        .put("messages", messages)
                        .put("temperature", 0.6)

                    val connection = URL(url).openConnection() as HttpURLConnection
                    connection.connectTimeout = 15000
                    connection.readTimeout = 30000
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.setRequestProperty("Authorization", "Bearer $key")
                    connection.outputStream.use {
                        it.write(payload.toString().toByteArray(Charsets.UTF_8))
                    }

                    val code = connection.responseCode
                    val stream =
                        if (code in 200..299) connection.inputStream else connection.errorStream
                    val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
                    connection.disconnect()

                    if (code in 200..299) {
                        val reply = JSONObject(body)
                            .optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("message")
                            ?.optString("content", "")
                            .orEmpty()
                            .trim()

                        if (reply.isNotEmpty()) {
                            result.put("ok", true)
                                .put("text", reply)
                                .put("detail", if (isOpenAI) "OpenAI" else "Groq")
                        } else {
                            result.put("ok", false)
                                .put("detail", "The provider sent an empty reply.")
                        }
                    } else {
                        val message = try {
                            JSONObject(body)
                                .optJSONObject("error")
                                ?.optString("message", "") ?: ""
                        } catch (_: Exception) {
                            ""
                        }
                        result.put("ok", false).put(
                            "detail",
                            "Provider error ($code)" +
                                if (message.isNotBlank()) ": $message" else ""
                        )
                    }
                }
            } catch (error: Exception) {
                try {
                    result.put("ok", false).put(
                        "detail",
                        "AI request failed: ${error.message ?: "network error"}"
                    )
                } catch (_: Exception) {
                }
            }

            logEvent(
                "astra_ai",
                result.optBoolean("ok", false),
                result.optString("detail", "")
            )

            val quoted = JSONObject.quote(result.toString())
            activity.runOnUiThread {
                webView?.evaluateJavascript(
                    "window.Astra&&window.Astra.onReply(JSON.parse($quoted))",
                    null
                )
            }
        }.start()
    }

    @JavascriptInterface
    fun openSetting(name: String?): String {
        val key = name?.trim()?.lowercase().orEmpty()
        return try {
            val action = when (key) {
                "wifi" -> Settings.ACTION_WIFI_SETTINGS
                "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                "display" -> Settings.ACTION_DISPLAY_SETTINGS
                "sound" -> Settings.ACTION_SOUND_SETTINGS
                "privacy" -> Settings.ACTION_PRIVACY_SETTINGS
                "apps" -> Settings.ACTION_APPLICATION_SETTINGS
                "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
                "storage" -> if (Build.VERSION.SDK_INT >= 29) {
                    Settings.ACTION_INTERNAL_STORAGE_SETTINGS
                } else {
                    Settings.ACTION_SETTINGS
                }
                "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
                "data" -> if (Build.VERSION.SDK_INT >= 28) {
                    Settings.ACTION_DATA_USAGE_SETTINGS
                } else {
                    Settings.ACTION_SETTINGS
                }
                "appinfo" -> Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                else -> Settings.ACTION_SETTINGS
            }

            val intent = Intent(action)
            if (key == "appinfo") {
                intent.data = Uri.parse("package:${activity.packageName}")
            }
            activity.startActivity(intent)
            logEvent("settings", true, "Opened system settings: $key")
            JSONObject()
                .put("ok", true)
                .put("detail", "Opened system settings: $key")
                .toString()
        } catch (error: Exception) {
            JSONObject()
                .put("ok", false)
                .put("detail", "Could not open settings: ${error.message}")
                .toString()
        }
    }

    private fun postNotification(title: String, text: String) {
        val manager = activity.getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager

        val builder = if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(
                    "aura_alerts",
                    "AuraOS alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
            Notification.Builder(activity, "aura_alerts")
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(activity)
        }

        builder
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_info)

        manager.notify(5702, builder.build())
        logEvent("notification", true, "Notification sent: $title")
        notifyNotice(true, "Notification sent.")
    }

    @JavascriptInterface
    fun sendNotification(title: String?, text: String?) {
        val safeTitle = title?.trim().orEmpty().ifBlank { "AuraOS" }
        val safeText = text?.trim().orEmpty().ifBlank { "AuraOS is running." }

        activity.runOnUiThread {
            try {
                if (Build.VERSION.SDK_INT >= 33 &&
                    activity.checkSelfPermission("android.permission.POST_NOTIFICATIONS") !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    pendingNotification = Pair(safeTitle, safeText)
                    activity.requestPermissions(
                        arrayOf("android.permission.POST_NOTIFICATIONS"),
                        NOTIFICATION_PERMISSION_REQUEST
                    )
                } else {
                    postNotification(safeTitle, safeText)
                }
            } catch (error: Exception) {
                notifyNotice(false, "Notification failed: ${error.message}")
            }
        }
    }

    @JavascriptInterface
    fun getInstalledApps(): String {
        val result = JSONArray()

        try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolved = activity.packageManager.queryIntentActivities(intent, 0)
            val seen = HashSet<String>()
            val entries = mutableListOf<Pair<String, String>>()

            for (info in resolved) {
                val pkg = info.activityInfo.packageName
                if (!seen.add(pkg)) continue
                val label = try {
                    info.loadLabel(activity.packageManager).toString()
                } catch (_: Exception) {
                    pkg
                }
                entries.add(Pair(label, pkg))
            }

            entries.sortBy { it.first.lowercase(Locale.US) }
            for ((label, pkg) in entries.take(100)) {
                result.put(JSONObject().put("label", label).put("package", pkg))
            }
        } catch (_: Exception) {
        }

        return result.toString()
    }

    @JavascriptInterface
    fun openApp(packageName: String?): String {
        return try {
            val target = packageName?.trim().orEmpty()
            val intent = activity.packageManager.getLaunchIntentForPackage(target)
            if (intent == null) {
                JSONObject()
                    .put("ok", false)
                    .put("detail", "App not found or has no launch screen.")
                    .toString()
            } else {
                activity.startActivity(intent)
                logEvent("app_open", true, "Opened app: $target")
                JSONObject().put("ok", true).put("detail", "Opened app: $target").toString()
            }
        } catch (error: Exception) {
            JSONObject()
                .put("ok", false)
                .put("detail", "Could not open app: ${error.message}")
                .toString()
        }
    }

    @JavascriptInterface
    fun getConnectStatus(): String {
        val result = JSONObject()

        try {
            result.put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
            result.put(
                "wifiDirectSupported",
                activity.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)
            )
            result.put("bluetoothEnabled", bluetoothEnabled())
            result.put("backupExport", true)
            result.put("backupImport", true)
            result.put("filePicker", true)
            result.put("transferEngine", false)
            result.put("state", "PARTIAL")
            result.put(
                "detail",
                "Local backup and restore work. Device-to-device discovery, pairing and transfer are not built."
            )
        } catch (error: Exception) {
            try {
                result.put("detail", "Connect status failed: ${error.message}")
            } catch (_: Exception) {
            }
        }

        return result.toString()
    }

    @JavascriptInterface
    fun exportBackup() {
        activity.runOnUiThread {
            try {
                val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/json"
                    putExtra(Intent.EXTRA_TITLE, "aura-backup.json")
                }
                activity.startActivityForResult(intent, BACKUP_EXPORT_REQUEST)
            } catch (error: Exception) {
                notifyConnect(
                    "exportBackup",
                    false,
                    "Could not open the file chooser: ${error.message}"
                )
            }
        }
    }

    @JavascriptInterface
    fun importBackup() {
        activity.runOnUiThread {
            try {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                activity.startActivityForResult(intent, BACKUP_IMPORT_REQUEST)
            } catch (error: Exception) {
                notifyConnect(
                    "importBackup",
                    false,
                    "Could not open the file chooser: ${error.message}"
                )
            }
        }
    }

    @JavascriptInterface
    fun pickFile() {
        activity.runOnUiThread {
            try {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                activity.startActivityForResult(intent, FILE_PICK_REQUEST)
            } catch (error: Exception) {
                notifyConnect(
                    "pickFile",
                    false,
                    "Could not open the file chooser: ${error.message}"
                )
            }
        }
    }

    private fun backupJson(): String {
        val root = JSONObject()
        root.put("app", "AuraOS")
        root.put("version", appVersionName())
        root.put("createdAt", System.currentTimeMillis())
        root.put("memory", JSONArray(memoryList()))
        root.put("aiProvider", store.get("ai_provider", "groq"))
        root.put("aiModel", store.get("ai_model", ""))
        return root.toString()
    }

    fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        if (requestCode != BACKUP_EXPORT_REQUEST &&
            requestCode != BACKUP_IMPORT_REQUEST &&
            requestCode != FILE_PICK_REQUEST
        ) {
            return
        }

        val action = when (requestCode) {
            BACKUP_EXPORT_REQUEST -> "exportBackup"
            BACKUP_IMPORT_REQUEST -> "importBackup"
            else -> "pickFile"
        }

        val uri = data?.data
        if (resultCode != Activity.RESULT_OK || uri == null) {
            notifyConnect(action, false, "File choice cancelled.")
            return
        }

        Thread {
            try {
                when (requestCode) {
                    BACKUP_EXPORT_REQUEST -> {
                        val stream = activity.contentResolver.openOutputStream(uri)
                            ?: throw IllegalStateException("Cannot open the output file.")
                        stream.use {
                            it.write(backupJson().toByteArray(Charsets.UTF_8))
                        }
                        logEvent("backup", true, "Backup exported")
                        notifyConnect(
                            "exportBackup",
                            true,
                            "Backup exported with ${memoryList().size} Astra memory items."
                        )
                    }

                    BACKUP_IMPORT_REQUEST -> {
                        val text = activity.contentResolver
                            .openInputStream(uri)
                            ?.bufferedReader()
                            ?.use { it.readText() }
                            ?: throw IllegalStateException("Cannot read the backup file.")

                        val root = JSONObject(text)
                        if (root.optString("app", "") != "AuraOS") {
                            throw IllegalStateException("This file is not an AuraOS backup.")
                        }

                        val memory = root.optJSONArray("memory")
                        val items = mutableListOf<String>()
                        if (memory != null) {
                            for (i in 0 until memory.length()) {
                                val item = memory.optString(i, "")
                                if (item.isNotEmpty()) items.add(item)
                            }
                        }
                        saveMemoryList(items)
                        store.put(
                            "ai_provider",
                            if (root.optString("aiProvider", "groq") == "openai") {
                                "openai"
                            } else {
                                "groq"
                            }
                        )
                        store.put("ai_model", root.optString("aiModel", ""))
                        logEvent(
                            "restore",
                            true,
                            "Backup imported (${items.size} memory items)"
                        )
                        notifyConnect(
                            "importBackup",
                            true,
                            "Backup imported: ${items.size} Astra memory items. The API key is not part of backups."
                        )
                    }

                    FILE_PICK_REQUEST -> {
                        var name = "file"
                        var size = -1L
                        activity.contentResolver
                            .query(uri, null, null, null, null)
                            ?.use { cursor ->
                                if (cursor.moveToFirst()) {
                                    val nameIndex =
                                        cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                    val sizeIndex =
                                        cursor.getColumnIndex(OpenableColumns.SIZE)
                                    if (nameIndex >= 0) {
                                        name = cursor.getString(nameIndex) ?: "file"
                                    }
                                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                                        size = cursor.getLong(sizeIndex)
                                    }
                                }
                            }
                        val type = activity.contentResolver.getType(uri) ?: "unknown"
                        val sizeText = if (size >= 0) "$size bytes" else "unknown size"
                        val detail = "File: $name | type: $type | $sizeText"
                        logEvent("file", true, detail)
                        notifyConnect("pickFile", true, detail)
                    }
                }
            } catch (error: Exception) {
                notifyConnect(action, false, "Failed: ${error.message}")
            }
        }.start()
    }

    @Suppress("DEPRECATION")
    @JavascriptInterface
    fun getSystemSnapshot(): String {
        val result = JSONObject()

        try {
            result.put(
                "device",
                "${Build.MANUFACTURER} ${Build.MODEL}"
            )
            result.put("androidVersion", Build.VERSION.RELEASE)
            result.put("sdk", Build.VERSION.SDK_INT)

            val battery = activity.getSystemService(
                Context.BATTERY_SERVICE
            ) as BatteryManager

            result.put(
                "batteryPercent",
                battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            )

            val batteryIntent = activity.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )

            if (batteryIntent != null) {
                val status = batteryIntent.getIntExtra(
                    BatteryManager.EXTRA_STATUS,
                    -1
                )

                result.put(
                    "charging",
                    status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL
                )
            }

            val manager = activity.getSystemService(
                Context.ACTIVITY_SERVICE
            ) as ActivityManager

            val memory = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(memory)

            result.put("memoryTotalMb", memory.totalMem / (1024 * 1024))
            result.put("memoryAvailableMb", memory.availMem / (1024 * 1024))

            val stat = StatFs(Environment.getDataDirectory().path)

            result.put("storageTotalMb", stat.totalBytes / (1024 * 1024))
            result.put("storageFreeMb", stat.availableBytes / (1024 * 1024))

            result.put("network", getNetworkInfo())

            result.put("cpuCores", Runtime.getRuntime().availableProcessors())
            result.put("cpuUsagePercent", cpuUsagePercent())
            result.put("loadAvg1", loadAvg1())
            result.put(
                "uptimeSeconds",
                SystemClock.elapsedRealtime() / 1000
            )
            @Suppress("DEPRECATION")
            result.put("wifiEnabled", wifiEnabled())
            result.put(
                "bluetoothSupported",
                activity.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
            )
            result.put(
                "wifiDirectSupported",
                activity.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)
            )
        } catch (error: Exception) {
            try {
                result.put("error", error.message ?: "unknown")
            } catch (_: Exception) {
            }
        }

        return result.toString()
    }
}
