package com.assistant.voicehelper

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.assistant.voicehelper.accessibility.AssistantAccessibilityService
import com.assistant.voicehelper.voice.VoiceAssistantManager
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var voiceManager: VoiceAssistantManager
    private lateinit var tvStatus: TextView
    private lateinit var tvTranscript: TextView
    private lateinit var tvScreenPreview: TextView
    private lateinit var btnVoiceCommand: Button
    private lateinit var btnEnableAccessibility: Button
    private lateinit var btnReadScreen: Button

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceManager.startListening()
        } else {
            tvStatus.text = "ভয়েস কমান্ডের জন্য মাইক্রোফোন অনুমতি প্রয়োজন।"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvTranscript = findViewById(R.id.tvTranscript)
        tvScreenPreview = findViewById(R.id.tvScreenPreview)
        btnVoiceCommand = findViewById(R.id.btnVoiceCommand)
        btnEnableAccessibility = findViewById(R.id.btnEnableAccessibility)
        btnReadScreen = findViewById(R.id.btnReadScreen)

        voiceManager = VoiceAssistantManager(
            context = this,
            onTranscriptReady = { spokenText ->
                runOnUiThread {
                    tvTranscript.text = "আপনি বলেছেন: $spokenText"
                    handleSpokenCommand(spokenText)
                }
            },
            onListeningStateChanged = { listening ->
                runOnUiThread {
                    btnVoiceCommand.text = if (listening) "শুনছি..." else "ভয়েস কমান্ড দিন"
                }
            },
            onErrorMessage = { error ->
                runOnUiThread {
                    tvStatus.text = error
                }
            }
        )

        btnVoiceCommand.setOnClickListener {
            ensureMicPermissionAndListen()
        }

        btnEnableAccessibility.setOnClickListener {
            showAccessibilityDisclosureDialog()
        }

        btnReadScreen.setOnClickListener {
            handleSpokenCommand("স্ক্রিন পড়ে শোনাও")
        }

        lifecycleScope.launch {
            AssistantAccessibilityService.isConnected.collect { connected ->
                tvStatus.text = if (connected) {
                    "AccessibilityService সক্রিয় আছে"
                } else {
                    "AccessibilityService বন্ধ রয়েছে — সেটিংস থেকে চালু করুন"
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val enabled = isAccessibilityServiceEnabled()
        btnEnableAccessibility.isEnabled = !enabled
        btnEnableAccessibility.text = if (enabled) "Accessibility চালু আছে" else "Accessibility চালু করুন"
    }

    private fun ensureMicPermissionAndListen() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            voiceManager.startListening()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun handleSpokenCommand(spokenText: String) {
        val service = AssistantAccessibilityService.instance
        if (service == null) {
            val msg = "দয়া করে প্রথমে Accessibility সার্ভিস চালু করুন।"
            tvStatus.text = msg
            voiceManager.speak(msg)
            return
        }

        val action = voiceManager.parseCommand(spokenText)
        service.executeActionWithConsent(
            action = action,
            onPromptVoice = { prompt -> voiceManager.speak(prompt) },
            onResult = { _, feedback ->
                runOnUiThread {
                    tvScreenPreview.text = feedback
                    voiceManager.speak(feedback)
                }
            }
        )
    }

    private fun showAccessibilityDisclosureDialog() {
        AlertDialog.Builder(this)
            .setTitle("Accessibility ব্যবহারের অনুমতি")
            .setMessage(
                "এই সহায়ক অ্যাপটি স্ক্রিনের লেখা পড়ে শোনাতে এবং আপনার স্পষ্ট সম্মতি সাপেক্ষে " +
                    "বাটনে ক্লিক বা নেভিগেশন করতে AccessibilityService ব্যবহার করে। কোনো ডেটা বাইরে পাঠানো হয় না।"
            )
            .setPositiveButton("সেটিংসে যান") { _, _ ->
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expectedComponent = ComponentName(this, AssistantAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentName = ComponentName.unflattenFromString(splitter.next())
            if (componentName == expectedComponent) return true
        }
        return false
    }

    override fun onDestroy() {
        voiceManager.release()
        super.onDestroy()
    }
}
