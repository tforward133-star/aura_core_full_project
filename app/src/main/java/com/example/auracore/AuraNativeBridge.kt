package com.example.auracore

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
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
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class AuraNativeBridge(private val activity: Activity) {

    companion object {
        const val VOICE_PERMISSION_REQUEST = 5701
        private const val RELEASES_URL =
            "https://api.github.com/repos/tforward133-star/aura_core_full_project/releases/latest"
    }

    private var webView: WebView? = null
    private var textToSpeech: TextToSpeech? = null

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
        return when (action?.trim()?.lowercase()) {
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
            result.put("systemSnapshot", true)
            result.put("networkState", true)
            result.put("battery", true)
            result.put("memory", true)
            result.put("storage", true)
            result.put("bluetooth", false)
            result.put("wifiDirect", false)
            result.put("voiceInput", true)
            result.put("systemActions", true)
            result.put("updater", true)
            result.put("bridgeVersion", "1.2")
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
        } catch (error: Exception) {
            try {
                result.put("error", error.message ?: "unknown")
            } catch (_: Exception) {
            }
        }

        return result.toString()
    }
}
