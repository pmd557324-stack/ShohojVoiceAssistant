package com.assistant.voicehelper.accessibility

import android.accessibilityservice.AccessibilityService
import android.app.AlertDialog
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
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            val root = rootInActiveWindow ?: return
            val elements = ScreenNodeParser.extractVisibleElements(root)
            _lastScreenSummary.value = ScreenNodeParser.formatReadableSummary(elements)
        }
    }

    override fun onInterrupt() {
        // সার্ভিস বাধাগ্রস্ত হলে চলমান TTS বা অ্যাকশন থামাতে পারেন
    }

    override fun onDestroy() {
        instance = null
        _isConnected.value = false
        super.onDestroy()
    }

    /**
     * সক্রিয় স্ক্রিনের সকল পাঠযোগ্য লেখা ও বাটনের বিবরণ সংগ্রহ করে।
     */
    fun readCurrentScreenElements(): List<ScreenElement> {
        val root = rootInActiveWindow ?: return emptyList()
        return ScreenNodeParser.extractVisibleElements(root)
    }

    /**
     * ব্যবহারকারীর স্পষ্ট অনুমতি সাপেক্ষে লক্ষ্য বাটনে ক্লিক বা গ্লোবাল নেভিগেশন চালায়।
     */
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
            val dialog = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                .setTitle(title)
                .setMessage(message)
                .setCancelable(true)
                .setPositiveButton("অনুমতি দিন") { _, _ -> onConfirmed() }
                .setNegativeButton("বাতিল", null)
                .create()

            // TYPE_ACCESSIBILITY_OVERLAY ব্যবহার করায় আলাদা SYSTEM_ALERT_WINDOW পারমিশন ছাড়াই ওভারলে ডায়ালগ দেখানো যায়
            dialog.window?.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
            dialog.show()
        } catch (e: Exception) {
            // যদি কোনো ডিভাইসে ওভারলে ডায়ালগ ব্লক হয়, নিরাপদ থাকতে স্বয়ংক্রিয় ক্লিক বন্ধ রাখা হয়েছে
        }
    }
}
