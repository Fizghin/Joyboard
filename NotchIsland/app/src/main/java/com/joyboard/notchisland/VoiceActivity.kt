package com.joyboard.notchisland

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.RecognitionListener
import android.content.pm.PackageManager
import android.os.Build
import android.Manifest
import android.widget.*
import android.text.InputType
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject
import org.json.JSONArray
import kotlinx.coroutines.*

class VoiceActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var keyField: EditText
    private lateinit var input: EditText
    private lateinit var output: EditText
    private lateinit var mode: Spinner
    private lateinit var runButton: Button
    private lateinit var status: TextView
    private var job: Job? = null
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var prefix = ""
    private lateinit var wave: ProgressBar
    private lateinit var speakButton: Button
    private fun endListening() {
        listening = false
        wave.progress = 0
        speakButton.text = "Speak"
        recognizer?.destroy()
        recognizer = null
    }
    private fun startVoice() {
        if (listening) { recognizer?.stopListening(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 43)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this) &&
            !(Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this))) {
            status.text = "No recognition provider available"; return
        }
        try {
            prefix = input.text.toString().trim()
            if (prefix.isNotEmpty()) prefix += " "
            val local = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
            val r = if (local) SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
                else SpeechRecognizer.createSpeechRecognizer(this)
            recognizer = r
            r.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { status.text = if (local) "Listening on device…" else "Listening via Android provider…" }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) { wave.progress = ((rmsdB + 2f) * 8f).toInt().coerceIn(0, 100) }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { status.text = "Transcribing…" }
                override fun onError(error: Int) { endListening(); status.text = "Speech recognition ended ($error). Text retained." }
                override fun onResults(results: Bundle?) {
                    results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { input.setText(prefix + it) }
                    endListening(); status.text = "Transcript ready"
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { input.setText(prefix + it) }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            listening = true
            speakButton.text = "Stop"
            r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, local))
        } catch (e: Exception) { endListening(); status.text = "Speech recognition unavailable" }
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 43 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startVoice()
    }
    private val prefs get() = getSharedPreferences("voice_nim", MODE_PRIVATE)
    private fun secret(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("notch_voice_nim", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("notch_voice_nim",
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun saveKey(value: String) {
        if (value.isBlank()) { prefs.edit().clear().apply(); return }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret())
        prefs.edit().putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("key", Base64.encodeToString(cipher.doFinal(value.toByteArray()), Base64.NO_WRAP)).apply()
    }
    private fun loadKey(): String = runCatching {
        val data = prefs.getString("key", null) ?: return ""
        val iv = Base64.decode(prefs.getString("iv", ""), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(Base64.decode(data, Base64.NO_WRAP)), Charsets.UTF_8)
    }.getOrDefault("")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }
        fun label(value: String) = TextView(this).apply { text = value; textSize = 16f; body.addView(this) }
        fun button(value: String, action: () -> Unit): Button = Button(this).apply {
            text = value; setOnClickListener { action() }; body.addView(this)
        }
        label("Notch Voice • NVIDIA NIM")
        label("Speech uses your Android recognition provider. Processing sends the text below to NVIDIA only when you tap Process. Avoid sensitive text.")
        keyField = EditText(this).apply {
            hint = "NVIDIA API key"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(loadKey()); body.addView(this)
        }
        button("Save / clear API key") {
            status.text = runCatching { saveKey(keyField.text.toString().trim()); "Key preference saved" }.getOrDefault("Could not save key")
        }
        mode = Spinner(this).apply {
            adapter = ArrayAdapter(this@VoiceActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Raw dictation", "Polished dictation", "Professional email", "Notes", "Ask AI", "Rewrite text"))
            body.addView(this)
        }
        input = EditText(this).apply { hint = "Transcript or instruction"; minLines = 3; body.addView(this) }
        wave = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; body.addView(this) }
        speakButton = button("Speak") { startVoice() }
        runButton = button("Process") { process() }
        button("Cancel") { job?.cancel(); runButton.isEnabled = true; status.text = "Cancelled" }
        status = TextView(this).also { body.addView(it) }
        output = EditText(this).apply { hint = "Result"; minLines = 3; body.addView(this) }
        button("Copy result") {
            if (output.text.isNotBlank()) {
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Notch Voice", output.text.toString()))
                status.text = "Copied"
            }
        }
        button("Share result") {
            if (output.text.isNotBlank()) startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND)
                .setType("text/plain").putExtra(Intent.EXTRA_TEXT, output.text.toString()), "Share text"))
        }
        if (intent.action == Intent.ACTION_PROCESS_TEXT) {
            input.setText(intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty())
            mode.setSelection(5)
            if (!intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)) {
                button("Replace selected text") {
                    if (output.text.isNotBlank()) {
                        setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, output.text.toString()))
                        finish()
                    }
                }
            }
        }
        setContentView(ScrollView(this).apply { addView(body) })
        // An exported text-processing activity must never start recording from arbitrary intents.
        if (intent.getBooleanExtra("start_voice", false)) status.text = "Tap Speak to begin dictation"
    }
    @Deprecated("Activity result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 42 && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
            input.append(if (input.text.isEmpty()) spoken else " " + spoken)
        }
    }
    private fun process() {
        val source = input.text.toString().trim()
        if (source.isEmpty()) return
        val selected = mode.selectedItemPosition
        if (selected == 0) { output.setText(source); status.text = "Raw transcript"; return }
        val key = keyField.text.toString().trim()
        if (key.isBlank()) { status.text = "Enter an NVIDIA API key"; return }
        val instruction = when (selected) {
            1 -> "Clean up dictation, remove filler words and correct punctuation. Preserve meaning and language. Return only the text."
            2 -> "Draft a professional email from the provided text. Do not invent facts. Return only the email."
            3 -> "Organize the provided text into concise notes without inventing facts."
            4 -> "Answer the user's question clearly."
            else -> "Rewrite the supplied text for clarity, preserving meaning and language."
        }
        runButton.isEnabled = false
        status.text = "Processing with NVIDIA…"
        job = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { complete(key, instruction, source) }
                output.setText(result); status.text = "Ready"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { status.text = "Processing failed. Check key, network and model availability. Transcript retained." }
            finally { runButton.isEnabled = true }
        }
    }
    private fun complete(key: String, instruction: String, source: String): String {
        val connection = URL("https://integrate.api.nvidia.com/v1/chat/completions").openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15000
            connection.readTimeout = 45000
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer " + key)
            connection.setRequestProperty("Content-Type", "application/json")
            val messages = JSONArray().put(JSONObject().put("role", "system").put("content", instruction))
                .put(JSONObject().put("role", "user").put("content", source))
            val payload = JSONObject().put("model", "meta/llama-3.3-70b-instruct")
                .put("messages", messages).put("temperature", 0.2).put("max_tokens", 2048).put("stream", false)
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode !in 200..299) error("HTTP " + connection.responseCode)
            val response = connection.inputStream.bufferedReader().use { it.readText() }
            return JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        } finally { connection.disconnect() }
    }
    override fun onStop() { if (listening) endListening(); super.onStop() }
    override fun onDestroy() { recognizer?.destroy(); scope.cancel(); super.onDestroy() }
}
