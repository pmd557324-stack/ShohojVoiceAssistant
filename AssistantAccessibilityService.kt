package com.assistant.voicehelper.accessibility

import android.accessibilityservice.AccessibilityService
import android.app.AlertDialog
import android.view.ContextThemeWrapper
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.assistant.voicehelper.model.AssistantAction
import com.assistant.voicehelper.model.ScreenElement
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AssistantAccessibilityService : AccessibilityService() {

    companion object {
        private const val REQUIRE_EXPLICIT_CONSENT = true

        @Volatile
        var instance: AssistantAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _lastScreenSummary = MutableStateFlow("")
        val lastScreenSummary: StateFlow<String> = _lastScreenSummary.asStateFlow()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        try {
            instance = this
            _isConnected.value = true
        } catch (_: Exception) {
            _isConnected.value = false
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        try {
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                val root = rootInActiveWindow ?: return
                val elements = ScreenNodeParser.extractVisibleElements(root)
                _lastScreenSummary.value = ScreenNodeParser.formatReadableSummary(elements)
            }
        } catch (_: Exception) {
            // স্ক্রিন নোড পড়ার সময় কোনো ত্রুটি এলে সার্ভিস যেন ক্র্যাশ না করে
        }
    }

    override fun onInterrupt() {
        // সার্ভিস বাধাগ্রস্ত হলে চলমান কাজ থামানো যায়
    }

    override fun onDestroy() {
        instance = null
        _isConnected.value = false
        super.onDestroy()
    }

    fun readCurrentScreenElements(): List<ScreenElement> {
        return try {
            val root = rootInActiveWindow ?: return emptyList()
            ScreenNodeParser.extractVisibleElements(root)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun executeActionWithConsent(
        action: AssistantAction,
        onPromptVoice: (String) -> Unit,
        onResult: (Boolean, String) -> Unit
    ) {
        when (action) {
            is AssistantAction.ReadScreen -> {
                val elements = readCurrentScreenElements()
                val text = ScreenNodeParser.formatReadableSummary(elements)
                onResult(true, text.ifBlank { "স্ক্রিনে পড়ার মতো কোনো লেখা পাওয়া যায়নি।" })
            }

            is AssistantAction.NavigateBack -> {
                confirmAndRun(
                    title = "নেভিগেশন অনুমতি",
                    message = "আপনি কি আগের স্ক্রিনে (Back) ফিরে যেতে চান?",
                    onPromptVoice = onPromptVoice
                ) {
                    val ok = performGlobalAction(GLOBAL_ACTION_BACK)
                    onResult(ok, if (ok) "আগের স্ক্রিনে ফিরে যাওয়া হয়েছে।" else "পেছনে যাওয়া সম্ভব হয়নি।")
                }
            }

            is AssistantAction.NavigateHome -> {
                confirmAndRun(
                    title = "হোম স্ক্রিন অনুমতি",
                    message = "আপনি কি হোম স্ক্রিনে যেতে চান?",
                    onPromptVoice = onPromptVoice
                ) {
                    val ok = performGlobalAction(GLOBAL_ACTION_HOME)
                    onResult(ok, if (ok) "হোম স্ক্রিনে নেভিগেট করা হয়েছে।" else "হোম স্ক্রিনে যাওয়া যায়নি।")
                }
            }

            is AssistantAction.OpenRecents -> {
                confirmAndRun(
                    title = "রিসেন্ট অ্যাপস অনুমতি",
                    message = "আপনি কি রিসেন্ট অ্যাপ তালিকা খুলতে চান?",
                    onPromptVoice = onPromptVoice
                ) {
                    val ok = performGlobalAction(GLOBAL_ACTION_RECENTS)
                    onResult(ok, if (ok) "রিসেন্ট অ্যাপস খোলা হয়েছে।" else "রিসেন্ট অ্যাপস খোলা যায়নি।")
                }
            }

            is AssistantAction.ClickTarget -> {
                val root = rootInActiveWindow
                if (root == null) {
                    onResult(false, "সক্রিয় উইন্ডো পাওয়া যায়নি।")
                    return
                }

                val targetNode = ScreenNodeParser.findClickableNodeByQuery(root, action.targetQuery)
                if (targetNode == null) {
                    onResult(false, "'${action.targetQuery}' নামের কোনো ক্লিকযোগ্য বাটন পাওয়া যায়নি।")
                    return
                }

                val label = targetNode.text?.toString()
                    ?: targetNode.contentDescription?.toString()
                    ?: action.targetQuery

                confirmAndRun(
                    title = "বাটন ক্লিক করার অনুমতি",
                    message = "'${label}' বাটনে ক্লিক করার জন্য আপনার অনুমতি প্রয়োজন। এগোবেন?",
                    onPromptVoice = onPromptVoice
                ) {
                    val clicked = targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    onResult(
                        clicked,
                        if (clicked) "'${label}' বাটনে ক্লিক করা হয়েছে।" else "'${label}' বাটনে ক্লিক করা যায়নি।"
                    )
                }
            }

            is AssistantAction.Unknown -> {
                onResult(false, "কমান্ডটি বোঝা যায়নি: ${action.rawText}")
            }
        }
    }

    private fun confirmAndRun(
        title: String,
        message: String,
        onPromptVoice: (String) -> Unit,
        onConfirmed: () -> Unit
    ) {
        if (!REQUIRE_EXPLICIT_CONSENT) {
            onConfirmed()
            return
        }

        onPromptVoice(message)

        try {
            val themedContext = ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
            val dialog = AlertDialog.Builder(themedContext)
                .setTitle(title)
                .setMessage(message)
                .setCancelable(true)
                .setPositiveButton("অনুমতি দিন") { _, _ -> onConfirmed() }
                .setNegativeButton("বাতিল", null)
                .create()

            dialog.window?.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
            dialog.show()
        } catch (_: Exception) {
            onResultFallback(onPromptVoice)
        }
    }

    private fun onResultFallback(onPromptVoice: (String) -> Unit) {
        onPromptVoice("ডায়ালগ দেখানো যায়নি।")
    }
}
