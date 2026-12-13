package com.assistant.voicehelper

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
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

    private var voiceManager: VoiceAssistantManager? = null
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
            voiceManager?.startListening()
        } else {
            tvStatus.text = "ভয়েস কমান্ডের জন্য মাইক্রোফোন অনুমতি প্রয়োজন।"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F5F7FA"))
        }

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(44, 56, 44, 56)
        }

        val headerText = TextView(this).apply {
            text = "Shohoj Voice Assistant"
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#111827"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 24)
        }

        tvStatus = TextView(this).apply {
            text = "স্ট্যাটাস লোড হচ্ছে..."
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#1F2937"))
            gravity = Gravity.CENTER
            setPadding(28, 24, 28, 24)
            background = GradientDrawable().apply {
                cornerRadius = 20f
                setColor(Color.parseColor("#E5E7EB"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        tvTranscript = TextView(this).apply {
            text = "কথা বললে এখানে লেখা দেখাবে।"
            textSize = 15f
            setTextColor(Color.parseColor("#111827"))
            setPadding(24, 20, 24, 20)
            background = GradientDrawable().apply {
                cornerRadius = 20f
                setColor(Color.WHITE)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 20
            }
        }

        tvScreenPreview = TextView(this).apply {
            text = "স্ক্রিন বা কমান্ডের ফলাফল এখানে দেখাবে।"
            textSize = 14f
            setTextColor(Color.parseColor("#374151"))
            setPadding(24, 20, 24, 20)
            background = GradientDrawable().apply {
                cornerRadius = 20f
                setColor(Color.WHITE)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 20
            }
        }

        btnEnableAccessibility = createStyledButton(
            label = "Accessibility চালু করুন",
            bgColor = "#2563EB",
            textColor = Color.WHITE,
            topMargin = 28
        )

        btnVoiceCommand = createStyledButton(
            label = "ভয়েস কমান্ড দিন",
            bgColor = "#059669",
            textColor = Color.WHITE,
            topMargin = 16
        )

        btnReadScreen = createStyledButton(
            label = "স্ক্রিন পড়ে শোনাও",
            bgColor = "#E5E7EB",
            textColor = Color.parseColor("#111827"),
            topMargin = 16
        )

        rootLayout.addView(headerText)
        rootLayout.addView(tvStatus)
        rootLayout.addView(tvTranscript)
        rootLayout.addView(tvScreenPreview)
        rootLayout.addView(btnEnableAccessibility)
        rootLayout.addView(btnVoiceCommand)
        rootLayout.addView(btnReadScreen)

        scrollView.addView(rootLayout)
        setContentView(scrollView)

        try {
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
        } catch (e: Exception) {
            tvStatus.text = "ভয়েস ম্যানেজার চালু করতে সমস্যা: ${e.message}"
        }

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

    private fun createStyledButton(
        label: String,
        bgColor: String,
        textColor: Int,
        topMargin: Int
    ): Button {
        return Button(this).apply {
            text = label
            textSize = 15f
            setTextColor(textColor)
            setPadding(32, 26, 32, 26)
            background = GradientDrawable().apply {
                cornerRadius = 22f
                setColor(Color.parseColor(bgColor))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                this.topMargin = topMargin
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
            voiceManager?.startListening()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun handleSpokenCommand(spokenText: String) {
        val service = AssistantAccessibilityService.instance
        if (service == null) {
            val msg = "দয়া করে প্রথমে Accessibility সার্ভিস চালু করুন।"
            tvStatus.text = msg
            voiceManager?.speak(msg)
            return
        }

        val action = voiceManager?.parseCommand(spokenText) ?: return
        service.executeActionWithConsent(
            action = action,
            onPromptVoice = { prompt -> voiceManager?.speak(prompt) },
            onResult = { _, feedback ->
                runOnUiThread {
                    tvScreenPreview.text = feedback
                    voiceManager?.speak(feedback)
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
        voiceManager?.release()
        super.onDestroy()
    }
}
