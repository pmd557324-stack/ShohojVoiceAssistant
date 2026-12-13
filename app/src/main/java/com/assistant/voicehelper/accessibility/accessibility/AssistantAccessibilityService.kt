package com.assistant.voicehelper.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.assistant.voicehelper.model.ScreenElement

class AssistantAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // স্ক্রিন ইভেন্ট আসলে প্রয়োজন অনুযায়ী হ্যান্ডেল করা যাবে
    }

    override fun onInterrupt() {
        // সার্ভিস ব্যাহত হলে প্রয়োজনীয় ক্লিনআপ
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance == this) {
            instance = null
        }
    }

    fun getCurrentScreenElements(): List<ScreenElement> {
        return ScreenNodeParser.parse(rootInActiveWindow)
    }

    companion object {
        @Volatile
        var instance: AssistantAccessibilityService? = null
            private set
    }
}
